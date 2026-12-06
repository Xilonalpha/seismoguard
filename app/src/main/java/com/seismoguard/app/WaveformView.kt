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
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val colors = intArrayOf(0xFF00D9ED.toInt(),0xFF70E1A1.toInt(),0xFFFFC46B.toInt())
    fun update(values: FloatArray) {
        data = if(values.size % 3 == 0 && values.all { it.isFinite() }) values.copyOf() else FloatArray(0)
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
        for(axis in 0..2) {
            val center = height*(axis+0.5f)/3f
            paint.color = 0xFF315267.toInt()
            for(j in 0..4) {
                val x=left+(right-left)*j/4f
                canvas.drawLine(x, height*axis/3f, x, height*(axis+1)/3f, paint)
            }
            canvas.drawLine(left,center,right,center,paint)
            val base = data[axis]
            val peak = (0 until n).maxOf { abs(data[it*3+axis]-base) }
            val scale = peak.coerceAtLeast(0.1f)
            val amplitude = height/10f
            paint.color = colors[axis]
            for(i in 1 until n) {
                canvas.drawLine(left+(right-left)*(i-1f)/(n-1),center-(data[(i-1)*3+axis]-base)/scale*amplitude,
                    left+(right-left)*i/(n-1),center-(data[i*3+axis]-base)/scale*amplitude,paint)
            }
            canvas.drawText("${"XYZ"[axis]}  Δmax ${"%.3f".format(peak)} m/s² | auto",left,center-height/9f,paint)
        }
    }
}