package com.seismoguard.app
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.time.Instant
object ProfessionalDialog {
    fun show(a:AppCompatActivity){
        val panel=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
        val sources=FdsnDataSelect.Source.values()
        val source=Spinner(a).apply{adapter=ArrayAdapter(a,android.R.layout.simple_spinner_dropdown_item,sources.map{it.name})}
        panel.addView(source)
        fun field(h:String)=EditText(a).apply{hint=h;setSingleLine(true);panel.addView(this)}
        val net=field("NET");val sta=field("STA");val loc=field("LOC");val cha=field("CHA")
        val start=field("UTC start (ISO 8601)");val end=field("UTC end (ISO 8601)")
        val dialog=AlertDialog.Builder(a).setTitle(R.string.sg_prof_title).setView(ScrollView(a).apply{addView(panel)}).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_prof_fetch,null).create()
        dialog.setOnShowListener{
            val button=dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            button.setOnClickListener{
                val args=listOf(net,sta,loc,cha,start,end).map{it.text.toString().trim()}
                val provider=sources[source.selectedItemPosition]
                button.isEnabled=false
                Thread{
                    val result=runCatching{ProfessionalWaveform.fetch(provider,args[0],args[1],args[2],args[3],Instant.parse(args[4]),Instant.parse(args[5]))}
                    a.runOnUiThread{
                        if(a.isFinishing || a.isDestroyed || !dialog.isShowing)return@runOnUiThread
                        button.isEnabled=true
                        result.onSuccess{data->
                            dialog.dismiss()
                            val segments=data.values.flatten()
                            if(segments.isEmpty())Toast.makeText(a,R.string.sg_prof_empty,Toast.LENGTH_LONG).show()
                            else AlertDialog.Builder(a).setTitle(R.string.sg_prof_title).setView(ProfessionalPlot(a,segments)).setPositiveButton(R.string.sg_dialog_close,null).show()
                        }.onFailure{Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show()}
                    }
                }.start()
            }
        }
        dialog.show()
    }
}
