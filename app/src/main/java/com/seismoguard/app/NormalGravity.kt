package com.seismoguard.app
import kotlin.math.*
object NormalGravity {
    /** WGS84 Somigliana normal gravity with first-order free-air height correction. */
    fun estimate(latitude:Double,height:Double):Double?{
        if(!latitude.isFinite() || latitude !in -90.0..90.0 || !height.isFinite() || height !in -500.0..5000.0)return null
        val q=sin(latitude*PI/180).pow(2)
        return 9.7803253359*(1+0.00193185265241*q)/sqrt(1-0.00669437999013*q)-3.086e-6*height
    }
}
