package com.seismoguard.app
import java.nio.ByteBuffer
import java.nio.ByteOrder
/** Steim frame decoder; first difference is continuity information, not a sample. */
object Steim {
    fun decode(bytes:ByteArray,offset:Int,length:Int,count:Int,encoding:Int):DoubleArray {
        require(encoding==10 || encoding==11)
        require(offset>=0 && length>=64 && length%64==0 && offset.toLong()+length<=bytes.size && count in 1..1_000_000)
        val b=ByteBuffer.wrap(bytes,offset,length).slice().order(ByteOrder.BIG_ENDIAN)
        val out=DoubleArray(count)
        val x0=b.getInt(4);val xn=b.getInt(8)
        out[0]=x0.toDouble()
        var value=x0;var n=1;var first=true
        fun emit(word:Int,bits:Int,number:Int){
            for(j in number-1 downTo 0){
                val shift=j*bits
                val d=if(bits==32)word else (word shl (32-bits-shift)) shr (32-bits)
                if(first){first=false;continue}
                require(n<count){"Excess Steim differences"}
                value+=d;out[n++]=value.toDouble()
            }
        }
        for(frame in 0 until length/64){
            val base=frame*64;val control=b.getInt(base)
            for(i in 1..15){
                if(frame==0 && i<=2)continue
                val code=(control ushr (30-2*i)) and 3
                if(code==0)continue
                val w=b.getInt(base+4*i)
                if(code==1)emit(w,8,4)
                else if(encoding==10){if(code==2)emit(w,16,2) else emit(w,32,1)}
                else {
                    val dn=w ushr 30
                    when(code){
                        2->when(dn){1->emit(w,30,1);2->emit(w,15,2);3->emit(w,10,3);else->error("Invalid Steim2 dnib")}
                        3->when(dn){0->emit(w,6,5);1->emit(w,5,6);2->emit(w,4,7);else->error("Invalid Steim2 dnib")}
                    }
                }
            }
        }
        require(!first && n==count && value==xn){"Steim sample count or reverse integration mismatch"}
        return out
    }
}
