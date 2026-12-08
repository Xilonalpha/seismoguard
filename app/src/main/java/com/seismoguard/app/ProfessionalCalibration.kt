package com.seismoguard.app
/** Bind raw records to exact response epochs before experimental reconstruction. */
object ProfessionalCalibration {
    data class Result(val raw:MiniSeed3.Record,val calibrated:CalibratedWaveform.Result)
    fun reconstruct(record:MiniSeed3.Record,metadata:List<StationXml.Channel>,band:List<Double>,relativeFloor:Double):Result{
        val channel=requireNotNull(InstrumentResponse.matchingChannel(record,metadata)){"No unique matching response epoch"}
        val transfer=ResponseInverse.build(channel)
        return Result(record,CalibratedWaveform.reconstruct(record.samples,transfer,band,relativeFloor))
    }
    fun fetchIngv(net:String,sta:String,loc:String,cha:String,start:java.time.Instant,end:java.time.Instant,band:List<Double>?,relativeFloor:Double):List<Result>{
        val raw=ProfessionalWaveform.fetch(FdsnDataSelect.Source.INGV,net,sta,loc,cha,start,end).values.flatten()
        if(raw.isEmpty())return emptyList()
        val xml=requireNotNull(FdsnStationClient.fetchStationXml(FdsnStationClient.Source.INGV,net,sta,start,end,loc.ifEmpty{"--"},cha)){"Response unavailable"}
        val metadata=StationXml.parse(xml)
        return ContinuousRecords.assemble(raw.map{it.record},metadata).map{reconstruct(it,metadata,band ?: CalibrationBand.suggest(it.hz,it.samples.size),relativeFloor)}
    }
}
