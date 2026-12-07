package com.seismoguard.app

/** Descriptive report statistics only; no cross-provider event deduplication or magnitude conversion. */
object CatalogStatistics {
    data class Range(val count: Int,val min: Double,val max: Double)
    data class Summary(val total: Int,val sources: Map<String,Int>,val magnitudeCount: Int,val magnitudeTypes: Map<String,Range>,val depthCount: Int,val minDepth: Double?,val maxDepth: Double?,val hours: Map<String,Int>)
    fun compute(reports: List<CatalogEvent>): Summary {
        val magnitudes=reports.filter { it.magnitude?.isFinite()==true }
        val typed=magnitudes.filter { !it.magnitudeType.isNullOrBlank() }.groupBy { it.magnitudeType!! }.toSortedMap().mapValues { (_,events) ->
            val values=events.map { it.magnitude!! }
            Range(values.size,values.minOrNull()!!,values.maxOrNull()!!)
        }
        val depths=reports.mapNotNull { it.depthKm?.takeIf { d -> d.isFinite() } }
        val hours=reports.groupingBy { java.time.Instant.ofEpochMilli(it.utcMillis).truncatedTo(java.time.temporal.ChronoUnit.HOURS).toString() }.eachCount().toSortedMap()
        return Summary(reports.size,reports.groupingBy { it.source }.eachCount().toSortedMap(),magnitudes.size,typed,depths.size,depths.minOrNull(),depths.maxOrNull(),hours)
    }
}
