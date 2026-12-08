package com.seismoguard.app

/** Evaluate independent single-arrival or labeled negative records.
 * Times are elapsed nanoseconds in the same record clock. */
object OnsetEvaluation {
    data class Record(val id: String, val startNs: Long, val endNs: Long,
        val referenceNs: Long?, val detectionsNs: List<Long>)
    data class Report(val positives: Int, val matched: Int, val missed: Int,
        val unmatched: Int, val negativeDetections: Int, val negativeHours: Double,
        val delaysSeconds: List<Double>) {
        val recall: Double? get() = if (positives == 0) null else matched.toDouble()/positives
        val falseDetectionsPerHour: Double? get() =
            if (negativeHours > 0) negativeDetections/negativeHours else null
    }
    fun evaluate(records: List<Record>, toleranceNs: Long): Report {
        require(toleranceNs >= 0)
        require(records.map { it.id }.distinct().size == records.size)
        var positives=0; var matched=0; var unmatched=0; var negatives=0
        var negativeHours=0.0
        val delays=mutableListOf<Double>()
        for (r in records) {
            require(r.id.isNotBlank() && r.startNs >= 0 && r.endNs > r.startNs)
            require(r.detectionsNs.all { it in r.startNs..r.endNs })
            require(r.detectionsNs.zipWithNext().all { (a,b) -> a < b })
            val ref=r.referenceNs
            if (ref == null) {
                negativeHours+=(r.endNs-r.startNs)/3.6e12
                negatives+=r.detectionsNs.size
                unmatched+=r.detectionsNs.size
            } else {
                require(ref in r.startNs..r.endNs)
                positives++
                val hit=r.detectionsNs.firstOrNull { kotlin.math.abs(it-ref)<=toleranceNs }
                if(hit != null) {
                    matched++; delays.add((hit-ref)/1e9)
                }
                unmatched+=r.detectionsNs.size-(if(hit==null) 0 else 1)
            }
        }
        return Report(positives,matched,positives-matched,unmatched,negatives,negativeHours,delays.toList())
    }
}
