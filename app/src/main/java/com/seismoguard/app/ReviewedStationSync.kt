package com.seismoguard.app

import android.content.Context

/** Transport only: never converts a sensor trigger into a reviewed phase arrival. */
object ReviewedStationSync {
    data class Report(val queued: Map<String,String>, val failed: List<String>, val pending: Map<String,String>, val delivered: Map<String,String>)

    fun enqueue(context: Context, pick: StationExchange.Pick, approvedDestinations: Set<String>): Report {
        require(approvedDestinations.isNotEmpty())
        require(approvedDestinations.all { DynamicDestination.validId(it) })
        require(pick.phase == "P_REVIEWED")
        require(pick.station == StationIdentity.id())
        require(pick.station !in approvedDestinations) { "Cannot synchronize to the originating station" }
        val remembered = StationCredentials.destinations(context).toSet()
        require(remembered.containsAll(approvedDestinations))
        val signed = StationIdentity.export(context,pick)
        val queued = linkedMapOf<String,String>()
        val failed = mutableListOf<String>()
        val pending = linkedMapOf<String,String>()
        val delivered = linkedMapOf<String,String>()
        for (id in approvedDestinations.sorted()) {
            try {
                val secret = requireNotNull(StationCredentials.read(context,id))
                val result = StationOutbox.submit(context,DynamicDestination.encode(id),secret,signed)
                when(result.state) {
                    StationOutbox.DeliveryState.NEW -> queued[id]=result.id
                    StationOutbox.DeliveryState.PENDING -> pending[id]=result.id
                    StationOutbox.DeliveryState.DELIVERED -> delivered[id]=result.id
                }
            } catch (e: Exception) {
                failed.add(id)
            }
        }
        return Report(queued,failed,pending,delivered)
    }
}
