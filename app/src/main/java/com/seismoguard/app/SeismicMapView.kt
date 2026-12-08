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
    private var land: android.graphics.Path? = null
    init {
        Thread {
            val result = runCatching { LandGeometry.load(context.applicationContext) }
            post { land=result.getOrNull(); invalidate() }
        }.start()
    }
    private var allEvents = emptyList<CatalogEvent>()
    private var events = emptyList<CatalogEvent>()
    private var source: String? = null
    private var minMagnitude: Double? = null
    private var maxDepth: Double? = null
    fun visibleReports(): List<CatalogEvent> = events.toList()
    private var zoom = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var multiTouch = false
    private fun clampPan() {
        offsetX = offsetX.coerceIn(-((width-2*inset).coerceAtLeast(0f))*(zoom-1)/2, ((width-2*inset).coerceAtLeast(0f))*(zoom-1)/2)
        offsetY = offsetY.coerceIn(-((height-2*inset).coerceAtLeast(0f))*(zoom-1)/2, ((height-2*inset).coerceAtLeast(0f))*(zoom-1)/2)
    }
    fun resetViewport() { zoom=1f; offsetX=0f; offsetY=0f; invalidate() }
    fun filter(sourceName: String?, minimum: Double?, depth: Double? = maxDepth): Int {
        source=sourceName; minMagnitude=minimum; maxDepth=depth
        events=allEvents.filter { (source == null || it.source == source) && (minMagnitude == null || it.magnitude?.let { m -> m >= minMagnitude!! } == true) && (maxDepth == null || it.depthKm?.let { d -> d.isFinite() && d <= maxDepth!! } == true) }
        selected=null; invalidate(); return events.size
    }
    private val scaleDetector = android.view.ScaleGestureDetector(context, object: android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: android.view.ScaleGestureDetector): Boolean {
            val old=zoom
            zoom=(zoom*d.scaleFactor).coerceIn(1f,16f)
            val ratio=zoom/old
            offsetX=(offsetX+width/2f-d.focusX)*ratio-width/2f+d.focusX
            offsetY=(offsetY+height/2f-d.focusY)*ratio-height/2f+d.focusY
            clampPan(); invalidate(); return true
        }
    })
    private val gestures = android.view.GestureDetector(context, object: android.view.GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent)=true
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if(!multiTouch && zoom>1f) { offsetX-=distanceX; offsetY-=distanceY; clampPan(); invalidate() }
            return true
        }
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if(multiTouch || e.x !in inset..(width-inset) || e.y !in inset..(height-inset)) return false
            selected=events.asSequence().filter { x(it.longitude!!) in inset..(width-inset) && y(it.latitude!!) in inset..(height-inset) }.minByOrNull { hypot((x(it.longitude!!)-e.x).toDouble(),(y(it.latitude!!)-e.y).toDouble()) }?.takeIf { hypot((x(it.longitude!!)-e.x).toDouble(),(y(it.latitude!!)-e.y).toDouble()) <= 24*resources.displayMetrics.density }
            invalidate(); performClick(); return true
        }
    })
    var onEvent: ((CatalogEvent) -> Unit)? = null
    private var selected: CatalogEvent? = null
    private val inset get() = 20f * resources.displayMetrics.density
    fun setEvents(input: List<CatalogEvent>): Int {
        allEvents = input.filter { e -> e.latitude?.let { it.isFinite() && it in -90.0..90.0 } == true && e.longitude?.let { it.isFinite() && it in -180.0..180.0 } == true }
        return filter(source,minMagnitude)
    }
    private fun x(lon: Double) = width/2f + ((lon / 360.0) * (width - 2*inset)).toFloat()*zoom + offsetX
    private fun y(lat: Double) = height/2f - (lat / 180.0 * (height - 2*inset)).toFloat()*zoom + offsetY
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if(width <= 2*inset || height <= 2*inset) return
        canvas.save()
        canvas.clipRect(inset,inset,width-inset,height-inset)
        land?.let { shape ->
            canvas.save()
            canvas.translate(x(0.0),y(0.0))
            canvas.scale((width-2*inset)*zoom/360f,(height-2*inset)*zoom/180f)
            paint.color=Color.rgb(31,67,77)
            canvas.drawPath(shape,paint)
            canvas.restore()
        }
        paint.color = Color.rgb(53,78,94)
        paint.strokeWidth = resources.displayMetrics.density
        paint.textSize = 10f * resources.displayMetrics.scaledDensity
        val lonStep = when { zoom >= 12f -> 5; zoom >= 6f -> 10; zoom >= 3f -> 30; else -> 60 }
        val latStep = when { zoom >= 12f -> 5; zoom >= 6f -> 10; zoom >= 3f -> 15; else -> 30 }
        for(lon in -180..180 step lonStep) {
            val px=x(lon.toDouble())
            if(px !in inset..(width-inset)) continue
            canvas.drawLine(px,inset,px,height-inset,paint)
            if(lon != 180) canvas.drawText(lon.toString()+"°",px+2,height-inset-2,paint)
        }
        for(lat in -90..90 step latStep) {
            val py=y(lat.toDouble())
            if(py !in inset..(height-inset)) continue
            canvas.drawLine(inset,py,width-inset,py,paint)
            canvas.drawText(lat.toString()+"°",inset+2f,py-2,paint)
        }
        for(e in events.asReversed()) {
            val px=x(e.longitude!!); val py=y(e.latitude!!)
            if(px !in inset..(width-inset) || py !in inset..(height-inset)) continue
            val mag=e.magnitude?.takeIf { it.isFinite() }
            val radius=(if(mag==null) 3f else (3.0+mag.coerceIn(0.0,9.0)*0.65).toFloat())*resources.displayMetrics.density
            paint.color = if(e == selected) Color.WHITE else Color.rgb(0,217,237)
            paint.style=if(mag==null) Paint.Style.STROKE else Paint.Style.FILL
            canvas.drawCircle(px,py,radius,paint)
            paint.style=Paint.Style.FILL
        }
        selected?.let { e ->
            val px=x(e.longitude!!); val py=y(e.latitude!!)
            if(px in inset..(width-inset) && py in inset..(height-inset)) {
                paint.color=Color.WHITE; paint.style=Paint.Style.STROKE; paint.strokeWidth=2*resources.displayMetrics.density
                canvas.drawCircle(px,py,12*resources.displayMetrics.density,paint)
                paint.style=Paint.Style.FILL
            }
        }
        canvas.restore()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if(event.actionMasked == MotionEvent.ACTION_DOWN) multiTouch=false
        if(event.pointerCount>1) multiTouch=true
        parent.requestDisallowInterceptTouchEvent(multiTouch || zoom>1f)
        scaleDetector.onTouchEvent(event)
        gestures.onTouchEvent(event)
        if(event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) parent.requestDisallowInterceptTouchEvent(false)
        return true
    }
    override fun performClick(): Boolean {
        super.performClick()
        selected?.let { onEvent?.invoke(it) }
        return true
    }
}
