package com.seismoguard.app
import org.junit.Test
import org.junit.Assert.assertEquals
class ArchiveDigestTest {
    @Test fun knownVector(){assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad","".let{"abc"}.toByteArray().let{ArchiveDigest.sha256(it)})}
}
