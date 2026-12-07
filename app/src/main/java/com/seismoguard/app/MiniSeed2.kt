package com.seismoguard.app
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.ZoneOffset
/** Restricted miniSEED 2 reader: big-endian headers, mandatory blockette 1000. */
object MiniSeed2 {
    fun parse(bytes:ByteArray):List<MiniSeed3.Record>{
        require(bytes.size in 256..8_000_000)
        val out=mutableListOf<MiniSeed3.Record>();var pos=0
        while(pos<bytes.size){
            require(bytes.size-pos>=48)
            val b=ByteBuffer.wrap(bytes,pos,bytes.size-pos).slice().order(ByteOrder.BIG_ENDIAN)
            fun u(i:Int)=b.get(i).toInt() and 255
            fun s(i:Int)=b.getShort(i).toInt() and 65535
            fun str(i:Int,n:Int)=String(bytes,pos+i,n,Charsets.US_ASCII).trim()
            require(u(6).toChar() in "DRQM")
            val count=s(30);val data=s(44)
            require(count>0 && data in 56..(bytes.size-pos))
            var next=s(46);var length=0;var enc=-1;var order=1;var micro=0;var frames=0;var actual:Double?=null
            val visited=mutableSetOf<Int>()
            while(next!=0){
                require(next>=48 && next+4<=data && visited.add(next))
                val type=s(next);val following=s(next+2)
                when(type){
                    1000->{require(next+8<=data && length==0);enc=u(next+4);order=u(next+5);val exp=u(next+6);require(exp in 8..20 && order in 0..1);length=1 shl exp}
                    1001->{require(next+8<=data);micro=b.get(next+5).toInt();frames=u(next+7)}
                    100->{require(next+12<=data);actual=b.getFloat(next+4).toDouble()}
                }
                next=following
            }
            require(length in data..(bytes.size-pos))
            fun factor(v:Int)=if(v<0) -1.0/v else v.toDouble()
            val hz=actual ?: (factor(b.getShort(32).toInt())*factor(b.getShort(34).toInt()))
            require(hz.isFinite() && hz>0 && u(26)<60 && s(28)<10000)
            var time=LocalDate.ofYearDay(s(20),s(22)).atTime(u(24),u(25),u(26),s(28)*100000).toInstant(ZoneOffset.UTC).plusNanos(micro*1000L)
            if(u(36) and 2==0)time=time.plusNanos(b.getInt(40)*100000L)
            val cha=str(15,3);require(cha.length==3 && str(18,2).isNotEmpty() && str(8,5).isNotEmpty())
            val source="FDSN:"+str(18,2)+"_"+str(8,5)+"_"+str(13,2)+"_"+cha.toList().joinToString("_")
            val values=if(enc in 10..11){
                require(order==1)
                val size=if(frames>0)frames*64 else length-data
                require(size<=length-data)
                Steim.decode(bytes,pos+data,size,count,enc)
            }else{
                val width=when(enc){1->2;3,4->4;5->8;else->error("Unsupported encoding")}
                require(count*width<=length-data)
                b.order(if(order==1)ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN);b.position(data)
                DoubleArray(count){when(enc){1->b.short.toDouble();3->b.int.toDouble();4->b.float.toDouble();else->b.double}}
            }
            require(values.all{it.isFinite()})
            out.add(MiniSeed3.Record(source,time,hz,0,enc,0,values))
            pos+=length
        }
        return out
    }
}
