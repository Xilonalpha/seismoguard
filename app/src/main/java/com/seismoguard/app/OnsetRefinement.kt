package com.seismoguard.app
import kotlin.math.*
/** Experimental variance change-point refinement, not a P/S classifier. */
object OnsetRefinement {
 data class Result(val nanos:Long,val varianceRatio:Double,val improvement:Double)
 fun refine(samples:List<MotionSample>, candidate:Long, windowNs:Long=1_000_000_000L):Result? {
  require(windowNs>0)
  if(candidate<0 || samples.any{it.nanos<0 || !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite()} || samples.zipWithNext().any{(a,b)->b.nanos<=a.nanos})return null
  val s=samples.filter{abs(it.nanos-candidate)<=windowNs}
  if(s.size<20 || s.zipWithNext().any{(a,b)->b.nanos-a.nanos>100_000_000L})return null
  if(s.first().nanos>=candidate || s.last().nanos<=candidate)return null
  val n=s.size; val sum=Array(3){DoubleArray(n+1)};val sq=Array(3){DoubleArray(n+1)}
  for(i in s.indices){val v=doubleArrayOf(s[i].x.toDouble()-s[0].x,s[i].y.toDouble()-s[0].y,s[i].z.toDouble()-s[0].z);for(j in 0..2){sum[j][i+1]=sum[j][i]+v[j];sq[j][i+1]=sq[j][i]+v[j]*v[j]}}
  fun variance(a:Int,b:Int):Double=(0..2).sumOf{j->val m=(sum[j][b]-sum[j][a])/(b-a);((sq[j][b]-sq[j][a])/(b-a)-m*m).coerceAtLeast(0.0)}
  val total=variance(0,n);if(total<=0 || !total.isFinite())return null
  val floor=total*1e-12;val base=n*ln(total);var best:Result?=null
  for(k in 8..n-8){val left=variance(0,k);val right=variance(k,n);if(left<=floor || right<=left)continue
   val gain=base-k*ln(left)-(n-k)*ln(right);if(gain>0 && gain.isFinite() && (best==null || gain>best.improvement))best=Result(s[k].nanos,right/left,gain)
  };return best
 }
}
