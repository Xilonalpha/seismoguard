package com.seismoguard.app

import android.content.Context

/** Transport only: never converts a sensor trigger into a reviewed phase arrival. */
object ReviewedStationSync {
    data class Report(val queued: Map<String,String>, val failed: List<String>)

    fun enqueue(context: Context, pick: StationExchange.Pick, approvedDestinations: Set<String>): Report {
        require(approvedDestinations.isNotEmpty())
        require(approvedDestinations.all { DynamicDestination.validId(it) })
        require(pick.phase == "P_REVIEWED")
        require(pick.station == StationIdentity.id())
        val remembered = StationCredentials.destinations(context).toSet()
        require(remembered.containsAll(approvedDestinations))
        val signed = StationIdentity.export(context,pick)
        val queued = linkedMapOf<String,String>()
        val failed = mutableListOf<String>()
        for (id in approvedDestinations.sorted()) {
            try {
                require(id != pick.station)
                val secret = requireNotNull(StationCredentials.read(context,id))
                queued[id] = StationOutbox.enqueue(context,DynamicDestination.encode(id),secret,signed)
            } catch (e: Exception) {
                failed.add(id)
            }
        }
        return Report(queued,failed)
    }
}
