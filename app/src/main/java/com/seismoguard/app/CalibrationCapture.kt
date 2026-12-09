package com.seismoguard.app

import android.hardware.*
import android.os.*
import android.content.Context
import androidx.appcompat.app.AlertDialog

/** Foreground-only guided acquisition; cancellation never overwrites an existing profile. */
class CalibrationCapture(private val activity: MainActivity) : SensorEventListener {
    private val manager=activity.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor=manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val handler=Handler(Looper.getMainLooper())
    private val faces=linkedMapOf<SixFaceCalibration.Face,List<MotionSample>>()
    private val samples=mutableListOf<MotionSample>()
    private var dialog:AlertDialog?=null
    private var active=false
    private var gravity=0.0
    fun start() {
        cancel()
        val fix=if(androidx.core.content.ContextCompat.checkSelfPermission(activity,android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED &&
            androidx.core.content.ContextCompat.checkSelfPermission(activity,android.Manifest.permission.ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED) null else runCatching{
            val lm=activity.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            lm.getProviders(true).mapNotNull{lm.getLastKnownLocation(it)}
                .filter{it.hasAccuracy() && it.accuracy<=10000 && it.hasAltitude() && SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos in 0L..300_000_000_000L}
                .minByOrNull{it.accuracy}
        }.getOrNull()
        val modeled=fix?.let{NormalGravity.estimate(it.latitude,it.altitude)}
        val input=android.widget.EditText(activity).apply { hint=activity.getString(R.string.sg_cal_0); inputType=8194 }
        if(modeled!=null)input.setText(String.format(java.util.Locale.ROOT,"%.6f",modeled))
        dialog=AlertDialog.Builder(activity).setTitle(activity.getString(R.string.sg_cal_1)).setMessage(activity.getString(R.string.sg_cal_2)+if(modeled!=null)"\n"+activity.getString(R.string.sg_gravity_model) else "").setView(input).setNegativeButton(activity.getString(R.string.sg_dialog_cancel),null).setPositiveButton(activity.getString(R.string.sg_dialog_continue)){_,_->
            val g=input.text.toString().toDoubleOrNull()
            if(g==null || !g.isFinite() || g !in 9.7..9.9 || sensor==null) message(activity.getString(R.string.sg_cal_3)) else { gravity=g; next() }
        }.show()
    }
    private fun next() {
        val face=SixFaceCalibration.Face.values().firstOrNull{it !in faces}
        if(face==null) {
            val result=SixFaceCalibration.fit(faces,gravity,0.08,0.2,2_000_000_000L)
            if(result==null) { message(activity.getString(R.string.sg_cal_4)); return }
            val c=result.calibration
            val saved=activity.getSharedPreferences("instrument_calibration",Context.MODE_PRIVATE).edit().putString("bias",c.bias.joinToString(",")).putString("gain",c.gain.joinToString(",")).putString("gravity",gravity.toString()).putString("residual",result.residualRms.toString()).putInt("samples",result.samples).putLong("utc",System.currentTimeMillis()).commit()
            message(if(saved) activity.getString(R.string.sg_cal_5, result.residualRms.toString()) else activity.getString(R.string.sg_cal_6))
            return
        }
        val axis=listOf(activity.getString(R.string.sg_cal_7),activity.getString(R.string.sg_cal_8),activity.getString(R.string.sg_cal_9))[face.axis]
        dialog=AlertDialog.Builder(activity).setTitle(activity.getString(R.string.sg_cal_10, faces.size+1, face.name)).setMessage(activity.getString(R.string.sg_cal_11, axis, activity.getString(if(face.sign>0) R.string.sg_cal_12 else R.string.sg_cal_13))).setView(CalibrationPoseView(activity,face)).setNegativeButton(activity.getString(R.string.sg_dialog_cancel)){_,_->cancel()}.setPositiveButton(activity.getString(R.string.sg_cal_14)){_,_->capture(face)}.show()
    }
    private fun capture(face:SixFaceCalibration.Face) {
        samples.clear()
        val progress=android.widget.TextView(activity).apply{
            textSize=32f;gravity=android.view.Gravity.CENTER
            setPadding(16,24,16,24)
        }
        dialog=AlertDialog.Builder(activity).setTitle(activity.getString(R.string.sg_cal_16,face.name))
            .setMessage(activity.getString(R.string.sg_cal_17)).setView(progress)
            .setNegativeButton(activity.getString(R.string.sg_dialog_cancel)){_,_->cancel()}.setCancelable(false).show()
        active=manager.registerListener(this,requireNotNull(sensor),10_000)
        if(!active){dialog?.dismiss();message(activity.getString(R.string.sg_cal_15));return}
        val started=SystemClock.elapsedRealtime()
        var captureStart:Long?=null
        val tick=object:Runnable{
            override fun run(){
                val now=SystemClock.elapsedRealtime()
                if(captureStart==null){
                    val latest=samples.lastOrNull()?.nanos
                    if(latest!=null) samples.removeAll{latest-it.nanos>2_500_000_000L}
                    progress.text="⏳"
                    if(CalibrationFaceQuality.accept(face,samples,gravity)){
                        samples.clear()
                        captureStart=now
                    }else if(now-started>=60_000L){
                        manager.unregisterListener(this@CalibrationCapture);active=false;dialog?.dismiss()
                        message(activity.getString(R.string.sg_cal_retry_face));return
                    }
                    handler.postDelayed(this,100);return
                }
                val elapsed=now-requireNotNull(captureStart)
                progress.text="● "+((3000-elapsed).coerceAtLeast(0)+999)/1000
                if(elapsed<3000){handler.postDelayed(this,100);return}
                manager.unregisterListener(this@CalibrationCapture);active=false;dialog?.dismiss()
                if(CalibrationFaceQuality.accept(face,samples,gravity)){
                    faces[face]=samples.toList();next()
                }else{
                    dialog=AlertDialog.Builder(activity).setTitle(activity.getString(R.string.sg_cal_18))
                        .setMessage(activity.getString(R.string.sg_cal_retry_face))
                        .setNegativeButton(activity.getString(R.string.sg_dialog_cancel)){_,_->cancel()}
                        .setPositiveButton(activity.getString(R.string.sg_dialog_continue)){_,_->next()}.show()
                }
            }
        }
        tick.run()
    }
    override fun onSensorChanged(event:SensorEvent) {
        if(active && event.values.size>=3 && samples.size<10000) samples.add(MotionSample(event.timestamp,event.values[0],event.values[1],event.values[2]))
    }
    override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
    private fun message(text:String){dialog=AlertDialog.Builder(activity).setTitle(activity.getString(R.string.sg_cal_18)).setMessage(text).setPositiveButton(activity.getString(R.string.sg_dialog_close),null).show()}
    fun cancel(){active=false;handler.removeCallbacksAndMessages(null);manager.unregisterListener(this);dialog?.dismiss();dialog=null;faces.clear();samples.clear()}
}
