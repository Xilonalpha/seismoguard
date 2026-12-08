package com.seismoguard.app
import java.time.Instant
object StationChannelSelection {
    fun choose(rows:List<FdsnChannelText.Channel>,lat:Double,lon:Double,start:Instant,end:Instant):FdsnChannelText.Channel?{
        require(lat in -90.0..90.0 && lon in -180.0..180.0 && start<end)
        return rows.filter{it.channel.matches(Regex("[A-Za-z0-9]{2}Z")) &&
            it.location.matches(Regex("([A-Za-z0-9]{2})?")) &&
            it.dip!=null && it.dip<=-85 && it.sampleRate!=null && it.sampleRate>=20 &&
            it.start<=start && (it.end==null || it.end>=end)}
            .minWithOrNull(compareBy<FdsnChannelText.Channel>{StationDistance.degrees(lat,lon,it.latitude,it.longitude)}
                .thenByDescending{it.sampleRate}.thenBy{it.network}.thenBy{it.station}.thenBy{it.location}.thenBy{it.channel})
    }
}
