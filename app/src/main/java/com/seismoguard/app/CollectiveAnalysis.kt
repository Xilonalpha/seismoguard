package com.seismoguard.app

/** Batch research localization, with explicit model and quality criteria. Never issues alerts. */
object CollectiveAnalysis {
 data class Config(val distance:Double,val interval:Double,val model:ResearchImport.Model,val rms:Double,val major:Double) {
  init { require(listOf(distance,interval,rms,major).all{it.isFinite() && it>0}) }
  fun run(picks:List<StationExchange.Pick>)=analyze(picks,distance,interval,model,rms,major)
  companion object { fun parse(v:List<Double>):Config { require(v.size==8); return Config(v[0],v[1],ResearchImport.Model(v[2],v[3],v[4],v[5]),v[6],v[7]) } }
 }
 data class Candidate(val picks:List<StationExchange.Pick>,val location:StationExchange.Result)
 data class Report(val groups:Int,val candidates:List<Candidate>,val rejected:Int)
 fun analyze(picks:List<StationExchange.Pick>,distanceKm:Double,intervalSeconds:Double,model:ResearchImport.Model,maxRmsSeconds:Double,maxMajorKm:Double):Report {
  require(maxRmsSeconds.isFinite() && maxRmsSeconds>0 && maxMajorKm.isFinite() && maxMajorKm>0)
  val groups=StationGrouping.groups(picks,distanceKm,intervalSeconds,model.velocity)
  val candidates=groups.mapNotNull { group ->
   val result=ResearchImport.solve(group,model) ?: return@mapNotNull null
   val ellipse=result.uncertainty ?: return@mapNotNull null
   if(!result.solution.rmsSeconds.isFinite() || result.solution.rmsSeconds>maxRmsSeconds || !ellipse.major95Km.isFinite() || ellipse.major95Km>maxMajorKm) null else Candidate(group,result)
  }
  return Report(groups.size,candidates,groups.size-candidates.size)
 }
}
