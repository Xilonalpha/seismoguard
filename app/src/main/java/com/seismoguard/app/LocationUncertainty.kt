package com.seismoguard.app
import kotlin.math.*
/** Linearized conditional covariance, assuming independent timing errors and fixed velocity/depth. */
object LocationUncertainty {
 data class Ellipse(val major95Km:Double,val minor95Km:Double,val angleFromEastDeg:Double)
 fun estimate(picks:List<ArrivalLocator.Pick>,s:ArrivalLocator.Solution,v:Double,depth:Double):Ellipse? {
  if(s.boundary || picks.size<4 || !v.isFinite() || v<=0 || !depth.isFinite() || depth<0)return null
  val rows=picks.map { p ->
   val dx=s.xKm-p.xKm;val dy=s.yKm-p.yKm;val r=hypot(hypot(dx,dy),depth)
   if(r<=0 || !r.isFinite() || p.sigmaSeconds !in 0.001..60.0)return null
   doubleArrayOf(dx/r/v,dy/r/v,1/(p.sigmaSeconds*p.sigmaSeconds))
  }
  val w=rows.sumOf{it[2]};val mx=rows.sumOf{it[0]*it[2]}/w;val my=rows.sumOf{it[1]*it[2]}/w
  val a=rows.sumOf{it[2]*(it[0]-mx).pow(2)};val b=rows.sumOf{it[2]*(it[0]-mx)*(it[1]-my)};val c=rows.sumOf{it[2]*(it[1]-my).pow(2)}
  val hi=(a+c+hypot(a-c,2*b))/2;val lo=(a*c-b*b)/hi
  if(!hi.isFinite() || !lo.isFinite() || lo<=0 || lo/hi<1e-8)return null
  val major=sqrt(5.991464547/lo);val minor=sqrt(5.991464547/hi)
  return Ellipse(major,minor,Math.toDegrees(atan2(2*b,a-c)/2)+90)
 }
}
