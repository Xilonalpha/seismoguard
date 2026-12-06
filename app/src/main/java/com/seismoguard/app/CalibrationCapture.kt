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
        val input=android.widget.EditText(activity).apply { hint="Gravitație de referință (m/s²)"; inputType=8194 }
        dialog=AlertDialog.Builder(activity).setTitle("Calibrare experimentală").setMessage("Oprește monitorizarea și folosește o suprafață stabilă. Introdu o valoare de referință cunoscută, nu o măsurătoare presupusă.").setView(input).setNegativeButton("Anulează",null).setPositiveButton("Continuă"){_,_->
            val g=input.text.toString().toDoubleOrNull()
            if(g==null || !g.isFinite() || g !in 9.7..9.9 || sensor==null) message("Referință invalidă sau accelerometru indisponibil") else { gravity=g; next() }
        }.show()
    }
    private fun next() {
        val face=SixFaceCalibration.Face.values().firstOrNull{it !in faces}
        if(face==null) {
            val result=SixFaceCalibration.fit(faces,gravity,0.08,0.2,2_000_000_000L)
            if(result==null) { message("Calibrare respinsă: poziții sau stabilitate incompatibile"); return }
            val c=result.calibration
            val saved=activity.getSharedPreferences("instrument_calibration",Context.MODE_PRIVATE).edit().putString("bias",c.bias.joinToString(",")).putString("gain",c.gain.joinToString(",")).putString("gravity",gravity.toString()).putString("residual",result.residualRms.toString()).putInt("samples",result.samples).putLong("utc",System.currentTimeMillis()).commit()
            message(if(saved) "Profil experimental salvat. RMS: ${result.residualRms} m/s². Repornește monitorizarea pentru aplicarea experimentală a sensibilității." else "Salvare eșuată")
            return
        }
        val axis=listOf("dreapta (X)","spre partea superioară (Y)","spre exteriorul ecranului (Z)")[face.axis]
        dialog=AlertDialog.Builder(activity).setTitle("Poziția ${faces.size+1}/6: ${face.name}").setMessage("Orientează axa $axis ${if(face.sign>0) "în sus" else "în jos"}. Menține telefonul nemișcat, apoi pornește captura.").setNegativeButton("Anulează"){_,_->cancel()}.setPositiveButton("Măsoară"){_,_->capture(face)}.show()
    }
    private fun capture(face:SixFaceCalibration.Face) {
        samples.clear()
        active=manager.registerListener(this,requireNotNull(sensor),10_000)
        if(!active){message("Senzor indisponibil");return}
        dialog=AlertDialog.Builder(activity).setTitle("Măsurare ${face.name}").setMessage("Nu mișca telefonul timp de 3 secunde.").setNegativeButton("Anulează"){_,_->cancel()}.setCancelable(false).show()
        handler.postDelayed({
            manager.unregisterListener(this);active=false;dialog?.dismiss()
            faces[face]=samples.toList();next()
        },3000)
    }
    override fun onSensorChanged(event:SensorEvent) {
        if(active && event.values.size>=3) samples.add(MotionSample(event.timestamp,event.values[0],event.values[1],event.values[2]))
    }
    override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
    private fun message(text:String){dialog=AlertDialog.Builder(activity).setTitle("Calibrare").setMessage(text).setPositiveButton("Închide",null).show()}
    fun cancel(){active=false;handler.removeCallbacksAndMessages(null);manager.unregisterListener(this);dialog?.dismiss();dialog=null;faces.clear();samples.clear()}
}
