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
        val now=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
        start.setText(now.minusSeconds(600).toString());end.setText(now.minusSeconds(300).toString())
        val capture=Button(a).apply{text=a.getString(R.string.sg_capture_start);panel.addView(this)}
        val captureStatus=TextView(a).apply{panel.addView(this)}
        capture.setOnClickListener{
            ComparisonWindowStore.clear()
            val requested=runCatching{a.startService(android.content.Intent(a,SeismoService::class.java).setAction(SeismoService.ACTION_CAPTURE_COMPARISON))}.isSuccess
            if(!requested){captureStatus.setText(R.string.sg_capture_unavailable);return@setOnClickListener}
            capture.isEnabled=false
            captureStatus.setText(R.string.sg_capture_wait)
            val deadline=android.os.SystemClock.elapsedRealtime()+30000
            val handler=android.os.Handler(android.os.Looper.getMainLooper())
            handler.post(object:Runnable{
                override fun run(){
                    if(a.isDestroyed || a.isFinishing || !panel.isAttachedToWindow)return
                    val w=ComparisonWindowStore.peek()
                    if(w!=null){
                        val first=w.anchor.estimate(w.samples.first().nanos)
                        val last=w.anchor.estimate(w.samples.last().nanos)
                        if(first!=null && last!=null){
                            start.setText(Instant.ofEpochMilli(first).minusSeconds(1).toString())
                            end.setText(Instant.ofEpochMilli(last).plusSeconds(1).toString())
                            captureStatus.setText(R.string.sg_capture_ready)
                        }else captureStatus.setText(R.string.sg_capture_unavailable)
                        capture.isEnabled=true
                    }else if(android.os.SystemClock.elapsedRealtime()>=deadline){
                        captureStatus.setText(R.string.sg_capture_unavailable)
                        capture.isEnabled=true
                    }else handler.postDelayed(this,500)
                }
            })
        }
        val channels=Button(a).apply{text=a.getString(R.string.sg_prof_channels);panel.addView(this)}
        channels.setOnClickListener{
            val n=net.text.toString().trim();val s=sta.text.toString().trim()
            val times=runCatching{Instant.parse(start.text.toString().trim()) to Instant.parse(end.text.toString().trim())}.getOrNull()
            if(times==null || !n.matches(Regex("[A-Za-z0-9]{1,8}")) || !s.matches(Regex("[A-Za-z0-9]{1,8}"))){Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show();return@setOnClickListener}
            channels.isEnabled=false
            Thread{
                val result=runCatching{FdsnStationClient.fetchChannels(FdsnStationClient.Source.INGV,n,s,times.first,times.second).channels.filter{it.channel.length==3 && (it.location.isEmpty() || it.location.length==2)}.distinctBy{it.location to it.channel}.sortedWith(compareBy({!it.channel.endsWith("Z")},{it.channel},{it.location}))}
                a.runOnUiThread{
                    if(a.isFinishing || a.isDestroyed || !panel.isAttachedToWindow)return@runOnUiThread
                    channels.isEnabled=true
                    result.onSuccess{rows->
                        if(rows.isEmpty())Toast.makeText(a,R.string.sg_prof_empty,Toast.LENGTH_LONG).show()
                        else AlertDialog.Builder(a).setTitle(R.string.sg_prof_channels).setItems(rows.map{"${it.location.ifEmpty{"--"}}.${it.channel}"}.toTypedArray()){_,i->
                            net.setText(n);sta.setText(s);loc.setText(rows[i].location);cha.setText(rows[i].channel);source.setSelection(sources.indexOf(FdsnDataSelect.Source.INGV))
                        }.show()
                    }.onFailure{Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show()}
                }
            }.start()
        }
        val autoSelect=CheckBox(a).apply{text=a.getString(R.string.sg_auto_station);isChecked=true;panel.addView(this)}
        val discover=Button(a).apply{text=a.getString(R.string.sg_prof_discover);panel.addView(this)}
        discover.setOnClickListener{
            if(androidx.core.content.ContextCompat.checkSelfPermission(a,android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED &&
                androidx.core.content.ContextCompat.checkSelfPermission(a,android.Manifest.permission.ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                Toast.makeText(a,R.string.sg_prof_location,Toast.LENGTH_LONG).show();return@setOnClickListener
            }
            val lm=a.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
            val fix=runCatching{lm.getProviders(true).mapNotNull{lm.getLastKnownLocation(it)}.filter{it.hasAccuracy() && it.accuracy<=10000 && android.os.SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos in 0L..300_000_000_000L}.minByOrNull{it.accuracy}}.getOrNull()
            if(fix==null){Toast.makeText(a,R.string.sg_prof_location,Toast.LENGTH_LONG).show();return@setOnClickListener}
            val times=runCatching{Instant.parse(start.text.toString().trim()) to Instant.parse(end.text.toString().trim())}.getOrNull()
            if(times==null){Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show();return@setOnClickListener}
            discover.isEnabled=false
            val automaticStation=autoSelect.isChecked
            Thread{
                if(automaticStation){
                    val selected=runCatching{StationChannelSelection.choose(FdsnStationClient.nearbyChannels(FdsnStationClient.Source.INGV,fix.latitude,fix.longitude,2.0,times.first,times.second),fix.latitude,fix.longitude,times.first,times.second)}
                    a.runOnUiThread{
                        if(a.isFinishing || a.isDestroyed || !panel.isAttachedToWindow)return@runOnUiThread
                        discover.isEnabled=true
                        selected.onSuccess{row->
                            if(row==null)Toast.makeText(a,R.string.sg_prof_empty,Toast.LENGTH_LONG).show()
                            else if(start.text.toString().trim()==times.first.toString() && end.text.toString().trim()==times.second.toString()){
                                net.setText(row.network);sta.setText(row.station);loc.setText(row.location);cha.setText(row.channel);source.setSelection(sources.indexOf(FdsnDataSelect.Source.INGV))
                            }else Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show()
                        }.onFailure{Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show()}
                    }
                    return@Thread
                }
                val result=runCatching{FdsnStationClient.nearby(FdsnStationClient.Source.INGV,fix.latitude,fix.longitude,2.0,times.first,times.second).take(30)}
                a.runOnUiThread{
                    if(a.isFinishing || a.isDestroyed || !panel.isAttachedToWindow)return@runOnUiThread
                    discover.isEnabled=true
                    result.onSuccess{rows->
                        if(rows.isEmpty())Toast.makeText(a,R.string.sg_prof_empty,Toast.LENGTH_LONG).show()
                        else AlertDialog.Builder(a).setTitle(R.string.sg_prof_discover).setItems(rows.map{"${it.network}.${it.station} – ${it.site}"}.toTypedArray()){_,i->net.setText(rows[i].network);sta.setText(rows[i].station);loc.setText("");cha.setText("");source.setSelection(sources.indexOf(FdsnDataSelect.Source.INGV))}.show()
                    }.onFailure{Toast.makeText(a,R.string.sg_prof_error,Toast.LENGTH_LONG).show()}
                }
            }.start()
        }
        val calibrated=CheckBox(a).apply{text=a.getString(R.string.sg_cal_experimental);panel.addView(this)}
        val compare=CheckBox(a).apply{text=a.getString(R.string.sg_compare_enable);panel.addView(this)}
        compare.setOnCheckedChangeListener{_,checked->if(checked)calibrated.isChecked=true}
        val automatic=CheckBox(a).apply{text=a.getString(R.string.sg_cal_auto);isChecked=true;panel.addView(this)}
        val band=field("Hz: f1, f2, f3, f4")
        band.isEnabled=false
        automatic.setOnCheckedChangeListener{_,checked->band.isEnabled=!checked}
        val floor=field("λ / max |H|")
        floor.setText("0.001")
        fun calibrationControls(){
            val visible=if(calibrated.isChecked || compare.isChecked)android.view.View.VISIBLE else android.view.View.GONE
            automatic.visibility=visible;band.visibility=visible;floor.visibility=visible
        }
        calibrated.setOnCheckedChangeListener{_,_->calibrationControls()}
        compare.setOnCheckedChangeListener{_,checked->if(checked)calibrated.isChecked=true;calibrationControls()}
        calibrationControls()
        val dialog=AlertDialog.Builder(a).setTitle(R.string.sg_prof_title).setView(ScrollView(a).apply{addView(panel)}).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_prof_fetch,null).create()
        dialog.setOnShowListener{
            val button=dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            button.setOnClickListener{
                val args=listOf(net,sta,loc,cha,start,end).map{it.text.toString().trim()}
                if(!args[0].matches(Regex("[A-Za-z0-9]{1,8}")) || !args[1].matches(Regex("[A-Za-z0-9]{1,8}")) || !args[3].matches(Regex("[A-Za-z0-9]{3}"))){
                    discover.performClick();return@setOnClickListener
                }
                if(args[0].isBlank() || args[1].isBlank() || args[3].isBlank()){
                    discover.performClick()
                    return@setOnClickListener
                }
                val provider=sources[source.selectedItemPosition]
                val useCalibration=calibrated.isChecked || compare.isChecked
                val window=if(compare.isChecked)ComparisonWindowStore.peek() else null
                if(compare.isChecked && (window==null || window.calibration==null || window.rotation==null)){Toast.makeText(a,R.string.sg_compare_missing,Toast.LENGTH_LONG).show();return@setOnClickListener}
                val bandText=band.text.toString()
                val autoBand=automatic.isChecked
                val floorText=floor.text.toString()
                if(useCalibration && provider!=FdsnDataSelect.Source.INGV){Toast.makeText(a,R.string.sg_cal_ingv,Toast.LENGTH_LONG).show();return@setOnClickListener}
                button.isEnabled=false
                if(useCalibration){
                    Thread{
                        val result=runCatching{ProfessionalCalibration.fetchBatch(args[0],args[1],args[2],args[3],Instant.parse(args[4]),Instant.parse(args[5]),if(autoBand)null else bandText.split(",").map{it.trim().toDouble()},floorText.toDouble())}
                        val reports=if(window==null)emptyList() else result.getOrNull()?.rows.orEmpty().take(20).map{row->runCatching{ComparisonPipeline.analyze(window,row)}.getOrNull()}
                        a.runOnUiThread{
                            if(a.isFinishing || a.isDestroyed || !dialog.isShowing)return@runOnUiThread
                            button.isEnabled=true
                            result.onSuccess{batch->
                                val rows=batch.rows
                                if(rows.isEmpty())Toast.makeText(a,R.string.sg_prof_empty,Toast.LENGTH_LONG).show()
                                else {
                                    val plots=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL}
                                    if(window!=null){
                                        reports.forEachIndexed{i,r->plots.addView(TextView(a).apply{text=if(r==null)a.getString(R.string.sg_compare_failed,i+1) else ComparisonReport.format(r)})}
                                        plots.addView(TextView(a).apply{text=a.getString(R.string.sg_compare_warning)})
                                    }
                                    for(r in rows.take(20)){
                                        val raw=r.raw
                                        val endTime=raw.start.plusNanos((raw.samples.size/raw.hz*1e9).toLong())
                                        plots.addView(ProfessionalPlot(a,listOf(ProfessionalWaveform.Segment(raw,endTime,null))))
                                        plots.addView(ProfessionalPlot(a,listOf(ProfessionalWaveform.Segment(raw.copy(samples=r.calibrated.samples),endTime,null)),a.getString(R.string.sg_cal_experimental)+" ["+r.calibrated.units+"]"))
                                    }
                                    if(rows.size>20)plots.addView(TextView(a).apply{text=a.getString(R.string.sg_cal_partial,20,rows.size)})
                                    dialog.dismiss()
                                    AlertDialog.Builder(a).setTitle(R.string.sg_cal_experimental).setView(ScrollView(a).apply{addView(plots)}).setNeutralButton(R.string.sg_cal_export){_,_->
                                        Thread{
                                            val result=runCatching{
                                                val dir=java.io.File(a.cacheDir,"calibrated_exports").apply{mkdirs()}
                                                ExportRetention.prune(dir,System.currentTimeMillis())
                                                val file=java.io.File.createTempFile("seismoguard_",if(window==null)".csv" else ".zip",dir)
                                                try{
                                                    if(window==null)file.bufferedWriter().use{CalibrationCsv.write(rows,it)}
                                                    else file.outputStream().use{ComparisonArchive.write(it,window,rows,reports,batch.provenance)}
                                                    file
                                                }catch(e:Exception){file.delete();throw e}
                                            }
                                            a.runOnUiThread{
                                                if(a.isFinishing || a.isDestroyed){result.getOrNull()?.delete();return@runOnUiThread}
                                                result.onSuccess{file->
                                                    runCatching{
                                                    val uri=androidx.core.content.FileProvider.getUriForFile(a,a.packageName+".calibrationfiles",file)
                                                    val intent=android.content.Intent(android.content.Intent.ACTION_SEND).apply{type=if(window==null)"text/csv" else "application/zip";putExtra(android.content.Intent.EXTRA_STREAM,uri);addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)}
                                                    a.startActivity(android.content.Intent.createChooser(intent,a.getString(R.string.sg_cal_export)))
                                                    }.onFailure{file.delete();Toast.makeText(a,R.string.sg_cal_failed,Toast.LENGTH_LONG).show()}
                                                }.onFailure{Toast.makeText(a,R.string.sg_cal_failed,Toast.LENGTH_LONG).show()}
                                            }
                                        }.start()
                                    }.setPositiveButton(R.string.sg_dialog_close,null).show()
                                }
                            }.onFailure{Toast.makeText(a,R.string.sg_cal_failed,Toast.LENGTH_LONG).show()}
                        }
                    }.start()
                    return@setOnClickListener
                }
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
