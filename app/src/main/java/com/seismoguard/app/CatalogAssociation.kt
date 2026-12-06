package com.seismoguard.app
import kotlin.math.abs
object CatalogAssociation {
    // Conservative candidate grouping, never an authoritative identity mapping.
    fun groups(events: List<CatalogEvent>): List<List<CatalogEvent>> {
        val groups = mutableListOf<MutableList<CatalogEvent>>()
        for (e in events.distinctBy { it.source to it.id }.sortedByDescending { it.utcMillis }) {
            val matches = groups.filter { g -> g.all { compatible(it,e) } }
            if (matches.size == 1) matches.single().add(e) else groups.add(mutableListOf(e))
        }
        return groups
    }
    fun compatible(a: CatalogEvent,b: CatalogEvent): Boolean {
        if(a.source==b.source || abs(a.utcMillis.toDouble()-b.utcMillis)>20000) return false
        val x=a.latitude ?: return false; val y=a.longitude ?: return false
        val u=b.latitude ?: return false; val v=b.longitude ?: return false
        if(x !in -90.0..90.0 || u !in -90.0..90.0 || y !in -180.0..180.0 || v !in -180.0..180.0) return false
        if(a.depthKm!=null && b.depthKm!=null && abs(a.depthKm-b.depthKm)>40) return false
        return Correlation.distanceKm(x,y,u,v)<=30
    }
}
