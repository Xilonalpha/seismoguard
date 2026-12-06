package com.seismoguard.app

import kotlin.math.*
/** Explicitly imported research picks; never treat an energy onset as a verified P arrival. */
object StationExchange {
 data class Pick(val station:String,val lat:Double,val lon:Double,val utcMs:Double,val sigmaSeconds:Double,val phase:String)
 fun parse(text:String):List<Pick> {
  require(text.length<=65536)
  val lines=text.lineSequence().filter{it.isNotBlank()}.toList()
  require(lines.firstOrNull()=="station,latitude,longitude,utc_ms,sigma_s,phase" && lines.size in 2..101)
  return lines.drop(1).map { line ->
   val f=line.split(','); require(f.size==6)
   Pick(f[0],f[1].toDouble(),f[2].toDouble(),f[3].toDouble(),f[4].toDouble(),f[5]).also{p->
    require(p.station.matches(Regex("[A-Za-z0-9_-]{1,80}")) && p.lat in -90.0..90.0 && p.lon in -180.0..180.0 && p.utcMs.isFinite() && p.utcMs>0 && p.sigmaSeconds in 0.001..60.0 && p.phase=="P_REVIEWED")
   }
  }.also{require(it.map{p->p.station}.distinct().size==it.size)}
 }
 data class Result(val latitude:Double,val longitude:Double,val solution:ArrivalLocator.Solution,val uncertainty:LocationUncertainty.Ellipse?=null)
 fun locate(picks:List<Pick>,velocity:Double,depth:Double,radius:Double,step:Double):Result? {
  if(picks.size !in 4..100 || picks.map{it.station}.distinct().size!=picks.size || picks.any{it.phase!="P_REVIEWED" || it.lat !in -85.0..85.0 || it.lon !in -180.0..180.0 || !it.utcMs.isFinite() || it.utcMs<=0})return null
  val lat=picks.map{it.lat}.average(); val lon=Math.toDegrees(atan2(picks.sumOf{sin(Math.toRadians(it.lon))},picks.sumOf{cos(Math.toRadians(it.lon))})); val scale=111.195; val c=cos(Math.toRadians(lat))
  fun wrap(x:Double)=((x+540)%360)-180
  val local=picks.map{ArrivalLocator.Pick(it.station,wrap(it.lon-lon)*scale*c,(it.lat-lat)*scale,it.utcMs/1000,it.sigmaSeconds)}
  if(local.any{hypot(it.xKm,it.yKm)>100} || radius>100)return null
  val s=ArrivalLocator.solve(local,velocity,depth,radius,step)?:return null
  if(s.boundary)return null
  val resultLat=lat+s.yKm/scale; if(resultLat !in -90.0..90.0)return null
  return Result(resultLat,wrap(lon+s.xKm/(scale*c)),s,LocationUncertainty.estimate(local,s,velocity,depth))
 }
}
