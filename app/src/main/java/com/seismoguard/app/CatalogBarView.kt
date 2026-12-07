package com.seismoguard.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.view.View

/** Counts from a single filtered catalog snapshot, never generated sample values. */
class CatalogBarView(context: Context, values: Map<String,Int>): View(context) {
    private val rows=values.entries.map { it.key to it.value }
    private val maximum=rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        contentDescription=rows.joinToString("; ") { (label,count) -> "$label: $count" }
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if(rows.isEmpty() || width<=0) return
        val density=resources.displayMetrics.density
        val rowHeight=height.toFloat()/rows.size
        paint.textSize=12f*resources.displayMetrics.scaledDensity
        val padding=4*density
        val countWidth=rows.maxOf { paint.measureText(it.second.toString()) }+padding*2
        val available=(width-countWidth-padding*2).coerceAtLeast(0f)
        rows.forEachIndexed { index,(label,count) ->
            val top=index*rowHeight
            paint.color=Color.rgb(234,244,250)
            val clipped=android.text.TextUtils.ellipsize(label,android.text.TextPaint(paint),available,android.text.TextUtils.TruncateAt.END).toString()
            canvas.drawText(clipped,padding,top+paint.textSize,paint)
            canvas.drawText(count.toString(),width-countWidth+padding,top+paint.textSize,paint)
            val y=top+paint.textSize+3*density
            val bottom=(top+rowHeight-3*density).coerceAtLeast(y)
            paint.color=Color.rgb(35,58,74)
            canvas.drawRect(padding,y,padding+available,bottom,paint)
            paint.color=Color.rgb(0,217,237)
            canvas.drawRect(padding,y,padding+available*count.toFloat()/maximum,bottom,paint)
        }
    }
}
