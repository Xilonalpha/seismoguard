package com.seismoguard.app

import android.content.Intent

/** In-memory configuration supplied explicitly by a research controller. */
data class ResearchServiceConfig(
    val endpoint:String,val token:String,val latitude:Double,val longitude:Double,
    val clockUncertaintyMs:Double,val calibrationExpiresUtcMs:Long,
    val bounds:CollectiveGeometry.Bounds,val model:ExperimentalWarning.Model
) {
    init {
        val uri=java.net.URI(endpoint)
        require(uri.scheme=="https" && !uri.host.isNullOrBlank() && uri.userInfo==null && uri.fragment==null && uri.query==null)
        require(token.length in 32..4096 && token.all { it.code in 33..126 })
        require(bounds.south in -90.0..90.0 && bounds.north in bounds.south..90.0)
        require(bounds.west in -180.0..180.0 && bounds.east in bounds.west..180.0)
        require(latitude in bounds.south..bounds.north && longitude in bounds.west..bounds.east)
        require(model.pKmS.isFinite() && model.sKmS.isFinite() && model.pKmS>model.sKmS && model.sKmS>0)
        require(model.depthKm.isFinite() && model.depthKm>=0)
        require(model.radiusKm in 0.001..100.0 && model.stepKm in 0.001..model.radiusKm && model.radiusKm/model.stepKm<=100)
        require(model.maxRmsSeconds.isFinite() && model.maxRmsSeconds>0 && model.onsetSigmaSeconds in 0.001..60.0)
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
        require(clockUncertaintyMs.isFinite() && clockUncertaintyMs in 0.001..1000.0)
        require(calibrationExpiresUtcMs>System.currentTimeMillis())
    }
    companion object {
        fun read(intent:Intent?):ResearchServiceConfig? {
            if(intent?.getBooleanExtra("research_opt_in",false)!=true)return null
            return runCatching {
                fun d(k:String)=intent.getDoubleExtra(k,Double.NaN)
                ResearchServiceConfig(requireNotNull(intent.getStringExtra("research_endpoint")),
                    requireNotNull(intent.getStringExtra("research_token")),d("research_lat"),d("research_lon"),
                    d("research_clock_uncertainty_ms"),intent.getLongExtra("research_calibration_expires",0),
                    CollectiveGeometry.Bounds(d("research_south"),d("research_north"),d("research_west"),d("research_east")),
                    ExperimentalWarning.Model(d("research_p_speed"),d("research_s_speed"),d("research_depth"),
                        d("research_radius"),d("research_step"),d("research_rms"),d("research_onset_sigma")))
            }.getOrNull()
        }
    }
}
