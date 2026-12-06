package com.seismoguard.app
import kotlin.math.*
/** Conservative research grouping; greedy complete-link groups are not earthquake confirmations. */
object StationGrouping {
 fun distance(a:StationExchange.Pick,b:StationExchange.Pick):Double {
  val p=Math.toRadians(a.lat);val q=Math.toRadians(b.lat)
  val h=sin((q-p)/2).pow(2)+cos(p)*cos(q)*sin(Math.toRadians(b.lon-a.lon)/2).pow(2)
  return 6371.0088*2*asin(sqrt(h.coerceIn(0.0,1.0)))
 }
 /** Necessary (not sufficient) condition for a common source in a homogeneous model. */
 fun compatible(a:StationExchange.Pick,b:StationExchange.Pick,velocity:Double,margin:Double):Boolean {
  require(velocity.isFinite()&&velocity>0&&margin.isFinite()&&margin>=0)
  require(listOf(a,b).all{it.lat in -90.0..90.0&&it.lon in -180.0..180.0&&it.utcMs.isFinite()&&it.utcMs>0&&it.sigmaSeconds in 0.001..60.0&&it.phase=="P_REVIEWED"})
  return a.station!=b.station && abs(a.utcMs-b.utcMs)/1000 <= distance(a,b)/velocity + margin*hypot(a.sigmaSeconds,b.sigmaSeconds)
 }
 fun groups(picks:List<StationExchange.Pick>,radiusKm:Double,seconds:Double,velocity:Double?=null,margin:Double=3.0):List<List<StationExchange.Pick>> {
  require(velocity==null || (velocity.isFinite()&&velocity>0&&margin.isFinite()&&margin>=0))
  require(radiusKm.isFinite()&&radiusKm>0&&seconds.isFinite()&&seconds>0)
  require(picks.all{it.lat in -90.0..90.0&&it.lon in -180.0..180.0&&it.utcMs.isFinite()&&it.utcMs>0&&it.sigmaSeconds in 0.001..60.0&&it.phase=="P_REVIEWED"})
  val remaining=picks.distinct().sortedWith(compareBy({it.utcMs},{it.station})).toMutableList()
  val result=mutableListOf<List<StationExchange.Pick>>()
  while(remaining.isNotEmpty()) {
   val group=mutableListOf(remaining.removeAt(0))
   val iter=remaining.iterator()
   while(iter.hasNext()) { val p=iter.next(); if(group.none{it.station==p.station} && group.all{abs(p.utcMs-it.utcMs)/1000<=seconds&&distance(p,it)<=radiusKm&&(velocity==null||compatible(p,it,velocity,margin))}) {group.add(p);iter.remove()} }
   if(group.size>=4)result.add(group)
  }
  return result
 }
}
