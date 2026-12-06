package com.seismoguard.app
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

object ResearchImport {
    fun read(input: InputStream): List<StationExchange.Pick> {
        val out=java.io.ByteArrayOutputStream()
        val buffer=ByteArray(4096)
        while(true){ val n=input.read(buffer); if(n<0) break; require(n>0); require(out.size()+n<=65536){"Fișier prea mare"}; out.write(buffer,0,n) }
        val text=Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(out.toByteArray())).toString()
        return StationExchange.parse(text.removePrefix("\uFEFF"))
    }
    data class Model(val velocity:Double,val depth:Double,val radius:Double,val step:Double){
        init { require(velocity.isFinite() && velocity>0 && depth.isFinite() && depth>=0 && radius in 0.1..100.0 && step.isFinite() && step>0 && radius/step<=100) }
    }
    fun solve(picks:List<StationExchange.Pick>,model:Model)=StationExchange.locate(picks,model.velocity,model.depth,model.radius,model.step)
}
