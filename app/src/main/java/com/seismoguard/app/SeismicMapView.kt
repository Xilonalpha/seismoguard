package com.seismoguard.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/** Equirectangular coordinate plot of catalog reports; no synthetic locations or inferred magnitudes. */
class SeismicMapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null): View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var events = emptyList<CatalogEvent>()
    var onEvent: ((CatalogEvent) -> Unit)? = null
    private var selected: CatalogEvent? = null
    private val inset get() = 20f * resources.displayMetrics.density
    fun setEvents(input: List<CatalogEvent>): Int {
        events = input.filter { e -> e.latitude?.let { it.isFinite() && it in -90.0..90.0 } == true && e.longitude?.let { it.isFinite() && it in -180.0..180.0 } == true }
        selected = null
        invalidate()
        return events.size
    }
    private fun x(lon: Double) = inset + ((lon + 180.0) / 360.0 * (width - 2*inset)).toFloat()
    private fun y(lat: Double) = inset + ((90.0 - lat) / 180.0 * (height - 2*inset)).toFloat()
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if(width <= 2*inset || height <= 2*inset) return
        paint.color = Color.rgb(53,78,94)
        paint.strokeWidth = resources.displayMetrics.density
        paint.textSize = 10f * resources.displayMetrics.scaledDensity
        for(lon in -180..180 step 60) {
            val px=x(lon.toDouble())
            canvas.drawLine(px,inset,px,height-inset,paint)
            if(lon != 180) canvas.drawText(lon.toString()+"°",px+2,height-inset+paint.textSize,paint)
        }
        for(lat in -90..90 step 30) {
            val py=y(lat.toDouble())
            canvas.drawLine(inset,py,width-inset,py,paint)
            canvas.drawText(lat.toString()+"°",2f,py-2,paint)
        }
        for(e in events.asReversed()) {
            paint.color = if(e == selected) Color.WHITE else Color.rgb(0,217,237)
            canvas.drawCircle(x(e.longitude!!),y(e.latitude!!),3f*resources.displayMetrics.density,paint)
        }
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if(event.action == MotionEvent.ACTION_DOWN) return true
        if(event.action == MotionEvent.ACTION_UP) {
            selected = events.minByOrNull { hypot((x(it.longitude!!)-event.x).toDouble(),(y(it.latitude!!)-event.y).toDouble()) }?.takeIf { hypot((x(it.longitude!!)-event.x).toDouble(),(y(it.latitude!!)-event.y).toDouble()) <= 24*resources.displayMetrics.density }
            invalidate()
            performClick()
            return true
        }
        return true
    }
    override fun performClick(): Boolean {
        super.performClick()
        selected?.let { onEvent?.invoke(it) }
        return true
    }
}
