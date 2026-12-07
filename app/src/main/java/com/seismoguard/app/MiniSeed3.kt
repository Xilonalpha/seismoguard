package com.seismoguard.app
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Instant

/** miniSEED 3 uncompressed numeric records only. Values remain in source units. */
object MiniSeed3 {
    data class Record(val source:String,val start:Instant,val hz:Double,val flags:Int,val encoding:Int,val publication:Int,val samples:DoubleArray)
    internal fun crc(bytes:ByteArray,start:Int,length:Int):Long {
        var c=-1
        for(i in 0 until length){
            c=c xor (if(i in 28..31) 0 else bytes[start+i].toInt() and 255)
            repeat(8){c=(c ushr 1) xor (if(c and 1!=0) 0x82F63B78.toInt() else 0)}
        }
        return c.inv().toLong() and 0xffffffffL
    }
    fun parse(bytes:ByteArray):List<Record>{
        require(bytes.size in 40..8_000_000)
        val out=mutableListOf<Record>();var pos=0
        while(pos<bytes.size){
            require(bytes.size-pos>=40)
            val b=ByteBuffer.wrap(bytes,pos,bytes.size-pos).slice().order(ByteOrder.LITTLE_ENDIAN)
            fun u8(i:Int)=b.get(i).toInt() and 255
            fun u16(i:Int)=b.getShort(i).toInt() and 65535
            fun u32(i:Int)=b.getInt(i).toLong() and 0xffffffffL
            require(u8(0)==77 && u8(1)==83 && u8(2)==3)
            val ns=u32(4);require(ns<1_000_000_000)
            require(u8(14)<60){"Leap second unsupported"}
            val time=LocalDate.ofYearDay(u16(8),u16(10)).atTime(u8(12),u8(13),u8(14),ns.toInt()).toInstant(ZoneOffset.UTC)
            val rate=b.getDouble(16);val hz=if(rate<0) -1/rate else rate
            require(hz.isFinite() && hz>0)
            val count=u32(24);val id=u8(33);val extra=u16(34);val payload=u32(36)
            val total=40L+id+extra+payload
            require(id>0 && total<=bytes.size-pos && count in 1..1_000_000)
            require(crc(bytes,pos,total.toInt())==u32(28)){"CRC mismatch"}
            val enc=u8(15)
            val source=String(bytes,pos+40,id,Charsets.US_ASCII)
            require(source.all{it.code in 33..126})
            b.position(40+id+extra)
            val values=if(enc==10 || enc==11){
                Steim.decode(bytes,pos+40+id+extra,payload.toInt(),count.toInt(),enc)
            }else{
                val width=when(enc){1->2;3,4->4;5->8;else->throw IllegalArgumentException("Unsupported encoding: $enc")}
                require(payload==count*width)
                DoubleArray(count.toInt()){when(enc){1->b.short.toDouble();3->b.int.toDouble();4->b.float.toDouble();else->b.double}}
            }
            require(values.all{it.isFinite()})
            out.add(Record(source,time,hz,u8(3),enc,u8(32),values))
            pos+=total.toInt()
        }
        return out
    }
}
