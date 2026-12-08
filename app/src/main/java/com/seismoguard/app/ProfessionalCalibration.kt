package com.seismoguard.app
/** Bind raw records to exact response epochs before experimental reconstruction. */
object ProfessionalCalibration {
    data class Result(val raw:MiniSeed3.Record,val calibrated:CalibratedWaveform.Result)
    fun reconstruct(record:MiniSeed3.Record,metadata:List<StationXml.Channel>,band:List<Double>,relativeFloor:Double):Result{
        val channel=requireNotNull(InstrumentResponse.matchingChannel(record,metadata)){"No unique matching response epoch"}
        val transfer=ResponseInverse.build(channel)
        return Result(record,CalibratedWaveform.reconstruct(record.samples,transfer,band,relativeFloor))
    }
    data class Provenance(val waveform:ByteArray,val stationXml:ByteArray,val waveformUrl:String,val stationUrl:String)
    data class Batch(val rows:List<Result>,val provenance:Provenance?)
    fun fetchIngv(net:String,sta:String,loc:String,cha:String,start:java.time.Instant,end:java.time.Instant,band:List<Double>?,relativeFloor:Double):List<Result> = fetchBatch(net,sta,loc,cha,start,end,band,relativeFloor).rows
    fun fetchBatch(net:String,sta:String,loc:String,cha:String,start:java.time.Instant,end:java.time.Instant,band:List<Double>?,relativeFloor:Double):Batch{
        val waveform=FdsnDataSelect.fetch(FdsnDataSelect.Source.INGV,net,sta,loc,cha,start,end) ?: return Batch(emptyList(),null)
        val decoded=ProfessionalWaveform.load(waveform)
        val expected="FDSN:"+net+"_"+sta+"_"+(if(loc=="--")"" else loc)+"_"+cha.toList().joinToString("_")
        require(decoded.keys.all{it==expected})
        val raw=decoded.values.flatten()
        if(raw.isEmpty())return Batch(emptyList(),null)
        val xml=requireNotNull(FdsnStationClient.fetchStationXml(FdsnStationClient.Source.INGV,net,sta,start,end,loc.ifEmpty{"--"},cha)){"Response unavailable"}
        val metadata=StationXml.parse(xml)
        val rows=ContinuousRecords.assemble(raw.map{it.record},metadata).map{reconstruct(it,metadata,band ?: CalibrationBand.suggest(it.hz,it.samples.size),relativeFloor)}
        return Batch(rows,Provenance(waveform,xml,FdsnDataSelect.queryUrl(FdsnDataSelect.Source.INGV,net,sta,loc,cha,start,end).toString(),FdsnStationClient.queryUrl(FdsnStationClient.Source.INGV,net,sta,start,end,"response","xml",loc.ifEmpty{"--"},cha).toString()))
    }
}
