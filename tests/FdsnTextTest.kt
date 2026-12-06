import com.seismoguard.app.*
fun main(){
 val row="test|2020-01-01T00:00:00.123|37|12|10|agency|catalog|contributor|id|ML|2.3|author|test region|earthquake"
 val e=FdsnText.parse("INGV", "#header\n$row\n$row").single()
 check(e.id=="test");check(e.utcMillis==1577836800123L);check(e.latitude==37.0);check(e.longitude==12.0);check(e.depthKm==10.0);check(e.magnitude==2.3);check(e.magnitudeType=="ML");check(e.author=="agency");check(e.eventType=="earthquake")
 check(FdsnText.parse("GFZ",row.replace("|2.3|","||")).single().magnitude==null)
 check(FdsnText.parse("EMSC","#header\n").isEmpty())
 check(runCatching{FdsnText.parse("INGV","<html>error</html>")}.isFailure)
 check(runCatching{FdsnText.parse("INGV",row.replace("|37|","|99|"))}.isFailure)
 check(FdsnText.parse("GFZ",row.replace("00.123|","00.123Z|")).single().utcMillis==e.utcMillis)
 println("14 FDSN checks passed")
}
