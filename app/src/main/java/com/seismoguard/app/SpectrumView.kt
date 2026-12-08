package com.seismoguard.app
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class SpectrumView(context: Context, attrs: AttributeSet? = null): View(context,attrs) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val d=resources.displayMetrics.density
    private var power=DoubleArray(0)
    private var peak=0.0
    private var bin=0.0
    private var segments=0
    private val isWelch get()=id==R.id.welchSpectrum
    private fun title()=if(isWelch) context.getString(R.string.sg_welch_title,segments) else context.getString(R.string.sg_psd_title)
    fun update(values:DoubleArray?, binHz:Double, segmentCount:Int=0) {
        segments=segmentCount.coerceIn(0,8)
        power=if(values!=null && values.size in 2..4097 && binHz.isFinite() && binHz>0 && (binHz*(values.size-1)).isFinite() && values.all { it.isFinite() && it>=0 }) values.copyOf() else DoubleArray(0)
        peak=power.maxOrNull() ?: 0.0
        bin=binHz
        contentDescription=title()+". "+if(power.isEmpty()) context.getString(R.string.sg_psd_empty) else context.getString(R.string.sg_psd_range,bin*(power.size-1))
        invalidate()
    }
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF102638.toInt())
        paint.strokeWidth=d
        paint.textAlign=Paint.Align.LEFT
        paint.textSize=12*d
        paint.color=0xFFA7C0D0.toInt()
        canvas.drawText(title(),8*d,18*d,paint)
        if(power.isEmpty()) {
            canvas.drawText(context.getString(R.string.sg_psd_empty),8*d,height/2f,paint)
            return
        }
        val l=12*d; val r=width-12*d; val top=42*d; val bottom=height-28*d
        if(r<=l || bottom<=top) return
        canvas.drawText("%.3g (m/s²)²/Hz".format(peak),l,34*d,paint)
        for(i in 0..4) {
            val x=l+(r-l)*i/4
            paint.color=0xFF315267.toInt()
            canvas.drawLine(x,top,x,bottom,paint)
            paint.color=0xFFA7C0D0.toInt()
            paint.textAlign=when(i){0->Paint.Align.LEFT;4->Paint.Align.RIGHT;else->Paint.Align.CENTER}
            canvas.drawText("%.1f".format(bin*(power.size-1)*i/4),x,bottom+16*d,paint)
        }
        paint.textAlign=Paint.Align.LEFT
        canvas.drawText("Hz",r-18*d,bottom+26*d,paint)
        paint.color=0xFF00D9ED.toInt()
        paint.strokeWidth=1.5f*d
        fun x(i:Int)=l+(r-l)*i/(power.size-1)
        fun y(i:Int)=bottom-(bottom-top)*(if(peak>0) power[i]/peak else 0.0).toFloat()
        for(i in 1 until power.size) canvas.drawLine(x(i-1),y(i-1),x(i),y(i),paint)
    }
}
