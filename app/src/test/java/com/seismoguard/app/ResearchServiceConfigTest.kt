package com.seismoguard.app

import org.junit.Test
import org.junit.Assert.*

/** Synthetic configuration fixtures only; not a calibrated regional model. */
class ResearchServiceConfigTest {
    private fun valid()=ResearchServiceConfig(
        "https://example.invalid/research","x".repeat(32),45.0,10.0,5.0,
        System.currentTimeMillis()+3600000,
        CollectiveGeometry.Bounds(44.0,46.0,9.0,11.0),
        ExperimentalWarning.Model(6.0,3.5,10.0,20.0,1.0,2.0,0.5))
    private fun rejects(block:()->Unit) {
        try { block(); fail("Expected invalid configuration") }
        catch (_:IllegalArgumentException) {}
    }
    @Test fun validConfigurationAndRedaction() {
        val c=valid()
        assertFalse(c.toString().contains(c.token))
        assertFalse(c.toString().contains(c.endpoint))
    }
    @Test fun rejectsUnsafeEndpoints() {
        for(url in listOf("http://example.invalid/research","https://example.invalid/",
            "https://user:secret@example.invalid/research","https://example.invalid/research?q=secret",
            "https://example.invalid/research#secret","https://example.invalid:65536/research",
            "https://bad host/research")) rejects { valid().copy(endpoint=url) }
    }
    @Test fun rejectsInvalidTokens() {
        for(token in listOf("", "x".repeat(31), "x".repeat(4097), "x".repeat(32)+"\n"))
            rejects { valid().copy(token=token) }
    }
    @Test fun rejectsInvalidLocationAndTiming() {
        rejects { valid().copy(latitude=Double.NaN) }
        rejects { valid().copy(longitude=12.0) }
        rejects { valid().copy(clockUncertaintyMs=Double.POSITIVE_INFINITY) }
        rejects { valid().copy(clockUncertaintyMs=0.0) }
        rejects { valid().copy(calibrationExpiresUtcMs=0L) }
    }
    @Test fun rejectsInvalidModel() {
        val c=valid()
        rejects { c.copy(model=c.model.copy(pKmS=2.0)) }
        rejects { c.copy(model=c.model.copy(depthKm=-1.0)) }
        rejects { c.copy(model=c.model.copy(stepKm=0.001)) }
        rejects { c.copy(model=c.model.copy(maxRmsSeconds=Double.NaN)) }
        rejects { c.copy(model=c.model.copy(onsetSigmaSeconds=0.0)) }
    }
}
