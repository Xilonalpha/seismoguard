package com.seismoguard.app
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
class WaveformView(context: Context, attrs: AttributeSet? = null): View(context, attrs) {
    private var data = FloatArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth=2f }
    fun update(values: FloatArray) { data=values; invalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(20,25,32))
        val n=data.size/3
        val colors=intArrayOf(Color.CYAN,Color.GREEN,Color.YELLOW)
        for (axis in 0..2) {
            val center=height*(axis+0.5f)/3f
            paint.color=Color.GRAY; canvas.drawLine(0f,center,width.toFloat(),center,paint)
            if(n<2) continue
            val base=data[axis]
            val scale=(0 until n).maxOf { abs(data[it*3+axis]-base) }.coerceAtLeast(0.1f)
            paint.color=colors[axis]
            for(i in 1 until n) canvas.drawLine(width*(i-1f)/(n-1),center-(data[(i-1)*3+axis]-base)/scale*height/7f,width*i.toFloat()/(n-1),center-(data[i*3+axis]-base)/scale*height/7f,paint)
            paint.textSize=24f; canvas.drawText("${"XYZ"[axis]} ±${"%.2f".format(scale)} m/s²",8f,center-height/9f,paint)
        }
    }
}
