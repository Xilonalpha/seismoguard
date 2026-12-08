package com.seismoguard.app

import java.io.*
import java.security.PublicKey
import java.security.Signature

/** Distinct from reviewed P picks. Coordinates and clock accuracy require independent verification. */
object SignedResearchOnset {
    data class Observation(val station: CollectiveGeometry.Station,val ratio:Double)
    fun encode(o:Observation):ByteArray {
        val key=StationIdentity.key()
        require(o.station.id==SignedStationBatch.fingerprint(key.public))
        val s=o.station
        require(s.utcMs>0 && s.lat in -90.0..90.0 && s.lon in -180.0..180.0)
        require(s.clockUncertaintyMs.isFinite() && s.clockUncertaintyMs>=0 && o.ratio.isFinite() && o.ratio>=4)
        val raw=ByteArrayOutputStream()
        DataOutputStream(raw).use {
            it.writeUTF("SG_UNREVIEWED_ONSET_V1");it.writeUTF(s.id)
            it.writeLong(s.utcMs);it.writeDouble(s.lat);it.writeDouble(s.lon)
            it.writeDouble(s.clockUncertaintyMs);it.writeDouble(o.ratio)
        }
        val body=raw.toByteArray()
        val signature=Signature.getInstance("SHA256withECDSA").apply{initSign(key.private);update(body)}.sign()
        return ByteArrayOutputStream().also { out ->
            DataOutputStream(out).use { it.writeInt(body.size);it.write(body);it.write(signature) }
        }.toByteArray()
    }
    fun verify(wire:ByteArray, trustedKey:(String)->PublicKey?):Observation? = runCatching {
        require(wire.size in 1..1024)
        val input=DataInputStream(ByteArrayInputStream(wire))
        val n=input.readInt();require(n in 1..512 && n<input.available())
        val body=ByteArray(n);input.readFully(body)
        val sig=ByteArray(input.available());input.readFully(sig)
        val b=DataInputStream(ByteArrayInputStream(body))
        require(b.readUTF()=="SG_UNREVIEWED_ONSET_V1")
        val id=b.readUTF();val key=requireNotNull(trustedKey(id))
        require(SignedStationBatch.fingerprint(key)==id)
        require(Signature.getInstance("SHA256withECDSA").apply{initVerify(key);update(body)}.verify(sig))
        val utc=b.readLong();val lat=b.readDouble();val lon=b.readDouble()
        val uncertainty=b.readDouble();val ratio=b.readDouble()
        require(b.available()==0 && utc>0 && lat in -90.0..90.0 && lon in -180.0..180.0)
        require(uncertainty.isFinite() && uncertainty>=0 && ratio.isFinite() && ratio>=4)
        Observation(CollectiveGeometry.Station(id,lat,lon,utc,uncertainty),ratio)
    }.getOrNull()
}
