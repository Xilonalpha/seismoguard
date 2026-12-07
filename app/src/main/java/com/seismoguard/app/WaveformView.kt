package com.seismoguard.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

class WaveformView(context: Context, attrs: AttributeSet? = null): View(context, attrs) {
    private var data = FloatArray(0)
    private var nanos = LongArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val colors = intArrayOf(0xFF00D9ED.toInt(),0xFF70E1A1.toInt(),0xFFFFC46B.toInt())
    fun update(values: FloatArray, timestamps: LongArray) {
        val valid=values.size % 3 == 0 && values.size/3 == timestamps.size && values.all { it.isFinite() } && timestamps.indices.all { timestamps[it]>=0 && (it==0 || timestamps[it]>timestamps[it-1]) }
        data=if(valid) values.copyOf() else FloatArray(0)
        nanos=if(valid) timestamps.copyOf() else LongArray(0)
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF102638.toInt())
        paint.strokeWidth = density
        paint.textSize = 12f * density
        val n = data.size / 3
        if(n < 2) {
            paint.color = 0xFFA7C0D0.toInt()
            canvas.drawText(context.getString(R.string.sg_wave_empty), 8f*density, height/2f, paint)
            return
        }
        val left = 8f*density
        val right = width-left
        if(right <= left) return
        val span=(nanos.last()-nanos.first()).toDouble()
        val intervals=(1 until n).map { nanos[it]-nanos[it-1] }.sorted()
        val median=intervals[intervals.size/2].toDouble()
        val gaps=intervals.count { it>3*median }
        fun x(i:Int)=left+(right-left)*((nanos[i]-nanos.first())/span).toFloat()
        val plotHeight=height-24f*density
        paint.color=0xFFA7C0D0.toInt()
        canvas.drawText(context.getString(R.string.sg_wave_timing,span/1e9,(n-1)*1e9/span,gaps),left,height-5f*density,paint)
        for(axis in 0..2) {
            val center = plotHeight*(axis+0.5f)/3f
            paint.color = 0xFF315267.toInt()
            for(j in 0..4) {
                val x=left+(right-left)*j/4f
                canvas.drawLine(x, plotHeight*axis/3f, x, plotHeight*(axis+1)/3f, paint)
            }
            canvas.drawLine(left,center,right,center,paint)
            val base = data[axis]
            val peak = (0 until n).maxOf { abs(data[it*3+axis]-base) }
            val scale = peak.coerceAtLeast(0.1f)
            val amplitude = plotHeight/10f
            paint.color = colors[axis]
            for(i in 1 until n) {
                if(nanos[i]-nanos[i-1]>3*median) continue
                canvas.drawLine(x(i-1),center-(data[(i-1)*3+axis]-base)/scale*amplitude,
                    x(i),center-(data[i*3+axis]-base)/scale*amplitude,paint)
            }
            canvas.drawText("${"XYZ"[axis]}  Δmax ${"%.3f".format(peak)} m/s² | auto",left,center-plotHeight/9f,paint)
        }
    }
}