package com.seismoguard.app
import java.util.Locale
object ComparisonReport {
    fun format(r:ComparisonPipeline.Report):String{
        val z=r.result.zeroLag;val b=r.result.bestLag
        return String.format(Locale.ROOT,"%s\nUTC: %s\nBand: %.3f–%.3f Hz\nPearson r (0 s): %.6f\nN: %d; grid: %.3f Hz\nPearson r (best): %.6f\nShift B: %+.6f s\nN: %d; tested: %d\nUTC uncertainty: %s\nEXPERIMENTAL",r.source,z.start,r.lowHz,r.highHz,z.correlation,z.samples,z.gridHz,b.correlation,b.lagSeconds,b.samples,b.tested,z.clockUncertaintySeconds?.toString()?.plus(" s") ?: "UNKNOWN")
    }
}
