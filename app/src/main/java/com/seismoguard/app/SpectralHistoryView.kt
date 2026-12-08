package com.seismoguard.app
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.util.AttributeSet
import android.view.View
import kotlin.math.log10

/** Rolling history of measured periodograms, not a continuous STFT. */
class SpectralHistoryView(context:Context,attrs:AttributeSet?=null):View(context,attrs) {
    private data class Frame(val t:Long,val colors:IntArray?,val df:Double)
    private val frames=java.util.ArrayDeque<Frame>()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val d=resources.displayMetrics.density
    fun clear(){frames.clear();invalidate()}
    fun update(t:Long,p:DoubleArray?,df:Double){
        if(t<0)return
        if(frames.isNotEmpty() && t<=frames.last.t) frames.clear()
        val valid=p!=null && p.size in 2..4097 && df.isFinite() && df>0 && (df*(p.size-1)).isFinite() && p.all { it.isFinite() && it>=0 }
        val colors=if(valid && p!=null) IntArray(p.size){k->
            val level=if(p[k]>0) ((10*log10(p[k])+100)/120).coerceIn(0.0,1.0) else 0.0
            Color.rgb((255*level).toInt(),(190*level).toInt(),(50+150*level).toInt())
        } else null
        frames.addLast(Frame(t,colors,df))
        while(frames.size>120 || t-frames.first.t>60_000_000_000L)frames.removeFirst()
        contentDescription=context.getString(R.string.sg_history_psd_title)
        invalidate()
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        canvas.drawColor(0xFF102638.toInt())
        paint.color=0xFFA7C0D0.toInt();paint.textSize=12*d
        canvas.drawText(context.getString(R.string.sg_history_psd_title),8*d,17*d,paint)
        val valid=frames.filter { it.colors!=null }
        if(valid.isEmpty()){canvas.drawText(context.getString(R.string.sg_psd_empty),8*d,height/2f,paint);return}
        val maxHz=valid.maxOf { it.df*(it.colors!!.size-1) }
        // Fixed reference: 1 (m/s²)²/Hz, independent of the visible history.
        val l=12*d;val r=width-12*d;val top=56*d;val bottom=height-25*d
        if(r<=l || bottom<=top)return
        val end=frames.last.t
        fun x(t:Long)=r-(r-l)*((end-t)/60e9).toFloat()
        canvas.save();canvas.clipRect(l,top,r,bottom)
        for(f in valid){
            val colors=f.colors ?: continue
            val left=x(f.t-1_000_000_000L);val right=x(f.t)
            for(k in colors.indices){
                paint.color=colors[k]
                val y1=bottom-(bottom-top)*((k-.5)*f.df/maxHz).toFloat()
                val y2=bottom-(bottom-top)*((k+.5)*f.df/maxHz).toFloat()
                canvas.drawRect(left,y2,right,y1,paint)
            }
        }
        canvas.restore()
        paint.color=0xFFA7C0D0.toInt()
        canvas.drawText("%.1f Hz | −100…20 dB".format(maxHz),l,34*d,paint)
        canvas.drawText("1 (m/s²)²/Hz = 0 dB",l,48*d,paint)
        canvas.drawText("−60 s",l,bottom+16*d,paint)
        paint.textAlign=Paint.Align.RIGHT;canvas.drawText("0 s",r,bottom+16*d,paint);paint.textAlign=Paint.Align.LEFT
    }
}
