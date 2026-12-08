package com.seismoguard.app
import kotlin.math.*
/** Energy onset candidates, not identified P/S phases. No velocity or magnitude inference. */
object PhaseCandidates {
 data class Pick(val nanos:Long,val ratio:Double)
 fun detect(s:List<MotionSample>):List<Pick>{
  if(s.size<3 || s.any{it.nanos<0||!it.x.isFinite()||!it.y.isFinite()||!it.z.isFinite()} || s.zipWithNext().any{(a,b)->b.nanos<=a.nanos||b.nanos-a.nanos>500_000_000L})return emptyList()
  val energy=DoubleArray(s.size); for(i in 1 until s.size){val a=s[i];val b=s[i-1];val dt=(a.nanos-b.nanos)/1e9;energy[i]=((a.x.toDouble()-b.x).pow(2)+(a.y.toDouble()-b.y).pow(2)+(a.z.toDouble()-b.z).pow(2))/dt.pow(2)}
  val prefix=DoubleArray(s.size+1);for(i in energy.indices){prefix[i+1]=prefix[i]+energy[i];if(!prefix[i+1].isFinite())return emptyList()}
  var short=1;var long=1;var armed=true;val out=mutableListOf<Pick>()
  for(i in 1 until s.size){val t=s[i].nanos;while(short<i&&t-s[short].nanos>500_000_000L)short++;while(long<short&&t-s[long].nanos>5_000_000_000L)long++
   if(t-s.first().nanos<5_000_000_000L||short-long<10||i-short<3)continue
   val baseline=(prefix[short]-prefix[long])/(short-long);val recent=(prefix[i+1]-prefix[short])/(i-short+1);if(baseline<=1e-12)continue
   val ratio=recent/baseline;if(ratio<1.5)armed=true;if(armed&&ratio>=4&&ratio.isFinite()){out.add(Pick(t,ratio));armed=false}}
  return out
 }
}
