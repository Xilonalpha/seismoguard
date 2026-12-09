package com.seismoguard.app

import android.content.Context
import android.graphics.*
import android.view.View

/** Device axes follow Android sensor coordinates, independent of display rotation. */
class CalibrationPoseView(context:Context,private val face:SixFaceCalibration.Face):View(context){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w:Int,h:Int){setMeasuredDimension(MeasureSpec.getSize(w),(160*resources.displayMetrics.density).toInt())}
    override fun onDraw(c:Canvas){
        super.onDraw(c)
        c.save();c.translate(width/2f,height/2f);val scale=minOf(width/240f,height/160f);c.scale(scale,scale)
        p.color=Color.GRAY;p.strokeWidth=2f;c.drawLine(-100f,65f,100f,65f,p)
        c.save()
        if(face.axis==0)c.rotate(if(face.sign>0)-90f else 90f)
        if(face.axis==1 && face.sign<0)c.rotate(180f)
        val r=if(face.axis==2) RectF(-65f,25f,65f,61f) else RectF(-27f,-57f,27f,57f)
        p.color=Color.rgb(35,53,65);c.drawRoundRect(r,7f,7f,p)
        p.color=Color.CYAN;p.style=Paint.Style.STROKE;p.strokeWidth=2f;c.drawRoundRect(r,7f,7f,p);p.style=Paint.Style.FILL
        p.color=if(face.axis==2 && face.sign<0) Color.GRAY else Color.CYAN
        c.drawCircle(r.centerX(),r.top+8f,3f,p)
        c.restore()
        p.color=Color.CYAN;p.textSize=16f;p.textAlign=Paint.Align.CENTER
        c.drawText(if(face.axis==2 && face.sign<0) "−Z ↑" else "${if(face.sign>0) "+" else "−"}${"XYZ"[face.axis]} ↑",85f,-43f,p)
        c.restore()
    }
}
