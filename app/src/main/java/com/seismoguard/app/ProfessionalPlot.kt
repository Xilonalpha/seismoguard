package com.seismoguard.app
import android.content.Context
import android.graphics.*
import android.view.View
import java.time.Duration
import kotlin.math.abs
class ProfessionalPlot(context:Context,private val segments:List<ProfessionalWaveform.Segment>,private val label:String=context.getString(R.string.sg_prof_raw)):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val origin=segments.minOf{it.record.start}
    private fun seconds(t:java.time.Instant)=Duration.between(origin,t).let{it.seconds+it.nano/1e9}
    private val span=segments.maxOf{seconds(it.endExclusive)}
    private val peak=segments.maxOf{it.record.samples.maxOf{v->abs(v)}}.let{if(it>0)it else 1.0}
    init{minimumHeight=(300*resources.displayMetrics.density).toInt();contentDescription=label}
    override fun onDraw(c:Canvas){
        super.onDraw(c)
        c.drawColor(Color.rgb(8,21,34))
        paint.color=Color.WHITE;paint.textSize=12*resources.displayMetrics.scaledDensity
        c.drawText(label,8f,paint.textSize+8,paint)
        c.drawText(origin.toString(),8f,paint.textSize*2+8,paint)
        val top=paint.textSize*3;val mid=(height+top)/2f;val amp=(height-top)*0.43f
        paint.color=Color.CYAN;paint.strokeWidth=1f
        if(span<=0)return
        for(s in segments){
            val r=s.record;val offset=seconds(r.start);val n=r.samples.size
            val stride=maxOf(1,n/maxOf(1,width*2))
            var i=0
            while(i<n){
                val stop=minOf(n,i+stride);var lo=r.samples[i];var hi=lo
                for(j in i until stop){lo=minOf(lo,r.samples[j]);hi=maxOf(hi,r.samples[j])}
                val x=((offset+i/r.hz)/span*width).toFloat()
                if(lo==hi)c.drawPoint(x,mid-(lo/peak*amp).toFloat(),paint) else c.drawLine(x,mid-(lo/peak*amp).toFloat(),x,mid-(hi/peak*amp).toFloat(),paint)
                i=stop
            }
        }
    }
}
