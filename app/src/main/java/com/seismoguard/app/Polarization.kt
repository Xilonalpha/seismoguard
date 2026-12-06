package com.seismoguard.app
import kotlin.math.*
/** Covariance of demeaned raw acceleration; orientation is device-relative, not geographic. */
object Polarization {
 data class Result(val rectilinearity:Double,val axisX:Double,val axisY:Double,val axisZ:Double,val variance:Double)
 fun assess(s:List<MotionSample>):Result? {
  if(s.size<20 || s.any{!it.x.isFinite()||!it.y.isFinite()||!it.z.isFinite()} || s.zipWithNext().any{(a,b)->b.nanos<=a.nanos||b.nanos-a.nanos>500_000_000L}) return null
  val m=doubleArrayOf(s.map{it.x.toDouble()}.average(),s.map{it.y.toDouble()}.average(),s.map{it.z.toDouble()}.average())
  val c=Array(3){DoubleArray(3)}
  for(p in s){val v=doubleArrayOf(p.x-m[0],p.y-m[1],p.z-m[2]); for(i in 0..2)for(j in 0..2)c[i][j]+=v[i]*v[j]/s.size}
  val trace=(0..2).sumOf{c[it][it]}; if(!trace.isFinite()||trace<=1e-12)return null
  var best=0.0; var axis=DoubleArray(3)
  for(k in 0..2){var v=DoubleArray(3){if(it==k)1.0 else 0.0}; repeat(60){val w=DoubleArray(3){i->(0..2).sumOf{j->c[i][j]*v[j]}}; val n=sqrt(w.sumOf{it*it}); if(n>0)v=DoubleArray(3){w[it]/n}}
   val e=(0..2).sumOf{i->v[i]*(0..2).sumOf{j->c[i][j]*v[j]}}; if(e>best){best=e;axis=v}}
  return Result(((3*best/trace-1)/2).coerceIn(0.0,1.0),axis[0],axis[1],axis[2],trace)
 }
}
