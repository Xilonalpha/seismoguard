package com.seismoguard.app

object StationExport {
 fun csv(p:StationExchange.Pick,now:Long):String {
  require(now>0 && p.utcMs<=now && now-p.utcMs<=86400000.0)
  val csv="station,latitude,longitude,utc_ms,sigma_s,phase\n${p.station},${p.lat},${p.lon},${p.utcMs},${p.sigmaSeconds},${p.phase}"
  require(StationExchange.parse(csv).single()==p)
  return csv
 }
 /** Select only a user-selected time window; proximity is not proof of common origin. */
 fun window(picks:List<StationExchange.Pick>,start:Double,end:Double):List<StationExchange.Pick> {
  require(start.isFinite() && end.isFinite() && start>0 && end>=start && end-start<=300000)
  return picks.filter{it.utcMs in start..end}.also{require(it.map{p->p.station}.distinct().size==it.size)}
 }
}
