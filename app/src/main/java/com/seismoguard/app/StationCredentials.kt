package com.seismoguard.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Local transport credentials, not a substitute for signed station authorization. */
object StationCredentials {
    private const val ALIAS = "seismoguard-lan-credentials-v1"
    private fun file(context: Context, id: String): AtomicFile {
        require(DynamicDestination.validId(id))
        val directory = File(context.noBackupFilesDir, "station-credentials")
        check(directory.isDirectory || directory.mkdirs())
        return AtomicFile(File(directory, id))
    }
    private fun key(create: Boolean): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null) as? SecretKey
        if (existing != null || !create) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    @Synchronized fun save(context: Context, id: String, secret: String) {
        val decoded = LanTransport.key(secret)
        decoded.fill(0)
        val target = file(context, id)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, requireNotNull(key(true)))
        cipher.updateAAD(id.toByteArray(Charsets.US_ASCII))
        val plain = secret.toByteArray(Charsets.US_ASCII)
        val encrypted = try { cipher.iv + cipher.doFinal(plain) } finally { plain.fill(0) }
        val stream = target.startWrite()
        try { stream.write(encrypted); target.finishWrite(stream) }
        catch (e: Exception) { target.failWrite(stream); throw e }
    }
    @Synchronized fun read(context: Context, id: String): String? {
        val target = file(context, id)
        val data = try { target.openRead().use { it.readBytes() } }
            catch (e: java.io.FileNotFoundException) { return null }
        require(data.size in 29..128)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, requireNotNull(key(false)), GCMParameterSpec(128, data.copyOfRange(0,12)))
        cipher.updateAAD(id.toByteArray(Charsets.US_ASCII))
        val plain = cipher.doFinal(data.copyOfRange(12,data.size))
        return try { plain.toString(Charsets.US_ASCII).also { LanTransport.key(it).fill(0) } }
            finally { plain.fill(0) }
    }
    /** Only explicitly saved dynamic destinations; discovery alone never authorizes delivery. */
    @Synchronized fun destinations(context: Context): List<String> =
        File(context.noBackupFilesDir, "station-credentials").listFiles()
            ?.map { it.name.removeSuffix(".bak") }
            ?.filter { DynamicDestination.validId(it) }
            ?.distinct()?.sorted() ?: emptyList()

    @Synchronized fun remove(context: Context, id: String) {
        file(context,id).delete()
    }
}
