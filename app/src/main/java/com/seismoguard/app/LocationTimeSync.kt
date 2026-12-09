package com.seismoguard.app
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
class LocationTimeSync(private val context: Context) {
    fun getCurrentLocation(maxAgeNs:Long=300_000_000_000L, requireAltitude:Boolean=false): Location? {
        require(maxAgeNs in 1..300_000_000_000L)
        val lm=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).mapNotNull { provider ->
            try { lm.getLastKnownLocation(provider) } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
        }.filter { val age=SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos; age in 0..maxAgeNs && it.hasAccuracy() && it.accuracy.isFinite() && it.accuracy > 0 && it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 && !it.isFromMockProvider && (!requireAltitude || (it.hasAltitude() && it.altitude.isFinite())) }.minByOrNull { it.accuracy }
    }
    fun gnssTiming(): StationTiming? {
        val lm=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc=try { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
        loc ?: return null
        if(loc.isFromMockProvider || loc.time<=0 || SystemClock.elapsedRealtimeNanos()-loc.elapsedRealtimeNanos !in 0..30_000_000_000L) return null
        val uncertainty=if(android.os.Build.VERSION.SDK_INT>=29 && loc.hasElapsedRealtimeUncertaintyNanos()) loc.elapsedRealtimeUncertaintyNanos else null
        return runCatching { StationTiming(loc.elapsedRealtimeNanos,loc.time,uncertainty) }.getOrNull()
    }
    fun anchor(): ClockAnchor {
        val before=SystemClock.elapsedRealtimeNanos(); val utc=System.currentTimeMillis(); val after=SystemClock.elapsedRealtimeNanos()
        return ClockAnchor(before+(after-before)/2,utc,after-before)
    }
    fun approximateUtcMillis(sensorNanos: Long): Long? = anchor().estimate(sensorNanos)
}
