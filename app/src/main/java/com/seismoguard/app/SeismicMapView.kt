package com.seismoguard.app

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.*
import org.json.JSONObject
import kotlin.math.*

/** Orthographic globe using bundled Natural Earth geography and actual catalog reports. */
class SeismicMapView @JvmOverloads constructor(context:Context, attrs:AttributeSet?=null):View(context,attrs) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var land:List<List<DoubleArray>> = emptyList()
    private var allEvents=emptyList<CatalogEvent>()
    private var events=emptyList<CatalogEvent>()
    private var source:String?=null
    private var minMagnitude:Double?=null
    private var maxDepth:Double?=null
    private var selected:CatalogEvent?=null
    var onEvent:((CatalogEvent)->Unit)?=null
    private var zoom=1f
    private var longitude=15.0
    private var latitude=15.0
    private var touching=false
    private var resumeAt=0L
    private var lastFrame=0L
    private val meridians=(-180 until 180 step 30).map{lon->(-90..90 step 3).map{doubleArrayOf(lon.toDouble(),it.toDouble())}}
    private val parallels=(-60..60 step 30).map{lat->(-180..180 step 3).map{doubleArrayOf(it.toDouble(),lat.toDouble())}}
    private val linePath=Path()
    private val clip=Path()
    private val radius get()=min(width,height)*0.46f*zoom
    init {
        Thread {
            val result=runCatching {
                val root=JSONObject(context.applicationContext.assets.open("ne_110m_land.geojson").bufferedReader().use{it.readText()})
                val rings=mutableListOf<List<DoubleArray>>()
                fun polygon(a:org.json.JSONArray) {
                    if(a.length()==0)return
                    val ring=a.getJSONArray(0)
                    rings.add(List(ring.length()){i->val p=ring.getJSONArray(i); doubleArrayOf(p.getDouble(0),p.getDouble(1))})
                }
                val features=root.getJSONArray("features")
                for(i in 0 until features.length()){
                    val g=features.getJSONObject(i).getJSONObject("geometry")
                    val a=g.getJSONArray("coordinates")
                    when(g.getString("type")){
                        "Polygon"->polygon(a)
                        "MultiPolygon"->for(j in 0 until a.length())polygon(a.getJSONArray(j))
                    }
                }
                rings
            }
            post { land=result.getOrDefault(emptyList()); invalidate() }
        }.start()
    }
    fun visibleReports():List<CatalogEvent> = events.toList()
    fun resetViewport(){zoom=1f;longitude=15.0;latitude=15.0;invalidate()}
    fun filter(sourceName: String?, minimum: Double?, depth: Double? = maxDepth): Int {
        source=sourceName; minMagnitude=minimum; maxDepth=depth
        events=allEvents.filter { (source == null || it.source == source) && (minMagnitude == null || it.magnitude?.let { m -> m >= minMagnitude!! } == true) && (maxDepth == null || it.depthKm?.let { d -> d.isFinite() && d <= maxDepth!! } == true) }
        selected=null; invalidate(); return events.size
    }

    fun setEvents(input: List<CatalogEvent>): Int {
        allEvents = input.filter { e -> e.latitude?.let { it.isFinite() && it in -90.0..90.0 } == true && e.longitude?.let { it.isFinite() && it in -180.0..180.0 } == true }
        return filter(source,minMagnitude)
    }

    private fun project(lon:Double,lat:Double):DoubleArray {
        val p=Math.toRadians(lat); val d=Math.toRadians(lon-longitude);val b=Math.toRadians(latitude)
        return doubleArrayOf(cos(p)*sin(d),cos(b)*sin(p)-sin(b)*cos(p)*cos(d),sin(b)*sin(p)+cos(b)*cos(p)*cos(d))
    }
    private fun px(p:DoubleArray)=width/2f+(p[0]*radius).toFloat()
    private fun py(p:DoubleArray)=height/2f-(p[1]*radius).toFloat()
    private fun line(canvas:Canvas,points:List<DoubleArray>){
        val path=linePath;path.rewind();var active=false
        for(point in points){
            val p=project(point[0],point[1])
            if(p[2]>=0){if(active)path.lineTo(px(p),py(p)) else path.moveTo(px(p),py(p));active=true}else active=false
        }
        canvas.drawPath(path,paint)
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        if(radius<=0)return
        val now=android.os.SystemClock.uptimeMillis()
        if(!touching && now>=resumeAt && lastFrame>0)longitude=(longitude+(now-lastFrame).coerceIn(0,100)*0.008)%360
        lastFrame=now
        val cx=width/2f;val cy=height/2f;val r=radius
        paint.style=Paint.Style.FILL
        paint.shader=RadialGradient(cx,cy,r*1.08f,intArrayOf(Color.TRANSPARENT,Color.argb(95,42,183,240),Color.TRANSPARENT),floatArrayOf(0.88f,0.93f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r*1.08f,paint)
        paint.shader=RadialGradient(cx-r*.3f,cy-r*.35f,r*1.5f,intArrayOf(Color.rgb(31,83,115),Color.rgb(5,20,38)),null,Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r,paint);paint.shader=null
        canvas.save()
        clip.rewind();clip.addCircle(cx,cy,r,Path.Direction.CW)
        canvas.clipPath(clip)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=1f;paint.color=Color.rgb(48,85,105)
        for(points in meridians)line(canvas,points)
        for(points in parallels)line(canvas,points)
        // Fill only fully visible rings; partially visible coastlines remain outlines
        // rather than closing across the hidden hemisphere with a false chord.
        for(ring in land){
            if(ring.all{project(it[0],it[1])[2]>=0}){
                paint.style=Paint.Style.FILL;paint.color=Color.rgb(31,83,79)
                line(canvas,ring)
            }
            paint.style=Paint.Style.STROKE;paint.color=Color.rgb(74,164,151);paint.strokeWidth=1.5f
            line(canvas,ring)
        }
        for(e in events.asReversed()){
            val p=project(e.longitude!!,e.latitude!!)
            if(p[2]<0)continue
            val mag=e.magnitude?.takeIf{it.isFinite()}
            val size=(if(mag==null)3f else (3+mag.coerceIn(0.0,9.0)*.65).toFloat())*resources.displayMetrics.density
            paint.color=when {
                e==selected -> Color.WHITE
                mag==null -> Color.rgb(175,190,204)
                mag>=6 -> Color.rgb(255,83,91)
                mag>=4 -> Color.rgb(255,181,64)
                else -> Color.rgb(0,217,237)
            }
            paint.style=if(mag==null)Paint.Style.STROKE else Paint.Style.FILL
            canvas.drawCircle(px(p),py(p),size,paint)
            if(e==selected){paint.style=Paint.Style.STROKE;paint.strokeWidth=2f*resources.displayMetrics.density;canvas.drawCircle(px(p),py(p),size+5f*resources.displayMetrics.density,paint);paint.strokeWidth=1.5f}
        }
        canvas.restore()
        paint.style=Paint.Style.STROKE;paint.color=Color.rgb(78,157,184);paint.strokeWidth=2f
        canvas.drawCircle(cx,cy,r,paint);paint.style=Paint.Style.FILL
        if(isShown && windowVisibility==VISIBLE && !touching)postInvalidateDelayed(if(now<resumeAt) (resumeAt-now).coerceAtLeast(33L) else 50L)
    }
    private val scale=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(d:ScaleGestureDetector):Boolean{zoom=(zoom*d.scaleFactor).coerceIn(1f,5f);invalidate();return true}
    })
    private val gestures=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){
        override fun onDown(e:MotionEvent)=true
        override fun onScroll(e1:MotionEvent?,e2:MotionEvent,dx:Float,dy:Float):Boolean{
            if(!scale.isInProgress){longitude=(longitude+dx*90/radius.coerceAtLeast(1f))%360;latitude=(latitude-dy*90/radius.coerceAtLeast(1f)).coerceIn(-89.0,89.0);invalidate()}
            return true
        }
        override fun onSingleTapUp(e:MotionEvent):Boolean{
            selected=events.map{it to project(it.longitude!!,it.latitude!!)}.filter{it.second[2]>=0}.minByOrNull{hypot((px(it.second)-e.x).toDouble(),(py(it.second)-e.y).toDouble())}?.takeIf{hypot((px(it.second)-e.x).toDouble(),(py(it.second)-e.y).toDouble())<=24*resources.displayMetrics.density}?.first
            performClick();invalidate();return true
        }
    })
    override fun onTouchEvent(event:MotionEvent):Boolean{
        if(event.actionMasked==MotionEvent.ACTION_DOWN){touching=true;parent?.requestDisallowInterceptTouchEvent(true)}
        scale.onTouchEvent(event);gestures.onTouchEvent(event)
        if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL){touching=false;resumeAt=android.os.SystemClock.uptimeMillis()+5000;parent?.requestDisallowInterceptTouchEvent(false);invalidate()}
        return true
    }
    override fun performClick():Boolean{super.performClick();selected?.let{onEvent?.invoke(it)};return true}
}
