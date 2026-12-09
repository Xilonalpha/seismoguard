package com.seismoguard.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.google.android.material.button.MaterialButton
import android.widget.TextView

class MainActivity : AppCompatActivity() {
    private fun Int.dp(): Int = (this * resources.displayMetrics.density + 0.5f).toInt()
    private fun shareResearchFiles(files: List<java.io.File>) {
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_dialog_research_export)
            .setMessage(R.string.sg_dialog_research_privacy)
            .setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_share) { _, _ ->
                val uris = ArrayList(files.map { androidx.core.content.FileProvider.getUriForFile(this,"$packageName.files",it) })
                val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM,uris.first())
                    else Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris)
                startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Export cercetare"))
            }.show()
    }

    private fun annotateRecording(file: java.io.File) {
        val labels = TrainingRecord.Label.values()
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_0)
            .setItems(arrayOf(getString(R.string.sg_menu_0), getString(R.string.sg_menu_1), getString(R.string.sg_menu_2), getString(R.string.sg_menu_3))) { _, index ->
                val note = android.widget.EditText(this).apply { hint=getString(R.string.sg_input_0); setSingleLine(true) }
                androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_1).setView(note)
                    .setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_save) { _, _ ->
                        val description = note.text.toString().trim()
                        stationTask {
                            require(file.length() in 1L..20_000_000L)
                            val value = TrainingRecord.annotation(TrainingRecord.digest(file.readBytes()),labels[index],System.currentTimeMillis(),description) ?: error(getString(R.string.sg_feedback_0))
                            val target = java.io.File(file.parentFile,file.name+".label.txt")
                            val tmp = java.io.File(file.parentFile,target.name+".tmp")
                            tmp.writeText(value); check(tmp.renameTo(target))
                            getString(R.string.sg_feedback_1)
                        }
                    }.show()
            }.show()
    }

    private var calibrationCapture: CalibrationCapture? = null
    private fun openCalibration(){
        calibrationCapture?.cancel()
        calibrationCapture=CalibrationCapture(this).also{it.start()}
    }
    override fun onPause() { calibrationCapture?.cancel(); calibrationCapture=null; super.onPause() }

    private val modelPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) stationTask(R.string.sg_dialog_ai_title) { NeuralPicker.install(applicationContext, requireNotNull(contentResolver.openInputStream(uri))) }
    }
    private val exportPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) stationTask {
            val pick=contentResolver.openInputStream(uri)?.use { ResearchImport.read(it) }?.single() ?: error(getString(R.string.sg_feedback_2))
            val bytes=StationIdentity.export(applicationContext,pick)
            val dir=java.io.File(cacheDir,"station_exports").apply{mkdirs()}
            val file=java.io.File.createTempFile("station-", ".sg1",dir).apply{writeBytes(bytes)}
            val share=androidx.core.content.FileProvider.getUriForFile(this,"$packageName.files",file)
            runOnUiThread { if(!isFinishing && !isDestroyed) startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="application/octet-stream";putExtra(Intent.EXTRA_STREAM,share);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},getString(R.string.sg_feedback_3))) }
            getString(R.string.sg_feedback_4)
        }
    }
    private fun groupTrusted(automatic:Boolean=false) {
        val fields=listOf(getString(R.string.sg_input_1),getString(R.string.sg_input_2),getString(R.string.sg_input_3),getString(R.string.sg_input_4),getString(R.string.sg_input_5),getString(R.string.sg_input_6),getString(R.string.sg_input_7),getString(R.string.sg_input_8)).map { label -> android.widget.EditText(this).apply{hint=label;inputType=8194} }
        val layout=android.widget.LinearLayout(this).apply{orientation=android.widget.LinearLayout.VERTICAL;fields.forEach{addView(it)}}
        val scroll=android.widget.ScrollView(this).apply{addView(layout)}
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_2).setView(scroll).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_advanced_3){_,_->
            val values=fields.map{it.text.toString().toDoubleOrNull()}
            stationTask {
                val v=values.map{requireNotNull(it){getString(R.string.sg_feedback_5)}}
                val config=CollectiveAnalysis.Config.parse(v)
                if(automatic) {
                    check(getSharedPreferences("collective",MODE_PRIVATE).edit().putString("config",v.joinToString(",")).commit())
                    return@stationTask getString(R.string.sg_dynamic_0)
                }
                val report=TrustedStations(applicationContext).use{config.run(it.history(System.currentTimeMillis()))}
                buildString {
                    append("Rezultate experimentale – nu alerte. Grupuri: ${report.groups}; acceptate de model: ${report.candidates.size}; respinse: ${report.rejected}.")
                    report.candidates.forEachIndexed { i,c -> append("\n\n" + getString(R.string.sg_location_0, i+1, c.picks.size, c.location.latitude.toString(), c.location.longitude.toString(), c.location.solution.rmsSeconds.toString(), c.location.uncertainty?.major95Km?.toString() ?: getString(R.string.sg_feedback_16), c.location.solution.originSeconds.toString())) }
                    append("\n" + getString(R.string.sg_dynamic_1))
                }
            }
        }.show()
    }
    private fun locateTrusted() {
        val start=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_9);inputType=2}
        val end=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_10);inputType=2}
        val layout=android.widget.LinearLayout(this).apply{orientation=android.widget.LinearLayout.VERTICAL;addView(start);addView(end)}
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_4).setView(layout).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_continue){_,_->
            val a=start.text.toString().toDoubleOrNull();val b=end.text.toString().toDoubleOrNull()
            Thread { val result=runCatching { require(a!=null && b!=null); TrustedStations(applicationContext).use{StationExport.window(it.history(System.currentTimeMillis()),a,b)}.also{require(it.size>=4)} }
                runOnUiThread { if(!isFinishing && !isDestroyed) result.fold({showResearchModel(it)},{Toast.makeText(this,getString(R.string.sg_input_11),Toast.LENGTH_LONG).show()}) }
            }.start()
        }.show()
    }
    private val signedPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) stationTask {
            val bytes=contentResolver.openInputStream(uri)?.use { StationWire.read(it) } ?: error(getString(R.string.sg_feedback_6))
            val pick=TrustedStations(applicationContext).use { it.accept(bytes,System.currentTimeMillis()) } ?: error("Mesaj neautorizat, expirat sau repetat")
            getString(R.string.sg_dynamic_2, pick.station)
        }
    }
    private fun showPhaseDiagnostics(){
        val professional=getSharedPreferences("interface_mode",MODE_PRIVATE).getBoolean("professional",false)
        val view=android.widget.TextView(this).apply{setPadding(16.dp(),12.dp(),16.dp(),12.dp());textSize=16f}
        val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_dialog_ai_title).setView(view).setPositiveButton(android.R.string.ok,null).create()
        val handler=android.os.Handler(android.os.Looper.getMainLooper())
        val refresh=object:Runnable{
            override fun run(){
                val d=NeuralPicker.diagnostic
                view.text=if(!professional) "" else if(!NeuralPicker.installed(this@MainActivity)) "ONNX: —" else if(d==null) "ONNX: ✓\nN = 0\nP = —\nS = —\nms = —" else "ONNX: ✓\nN = ${d.windows}\nP = ${d.p}\nS = ${d.s}\nms = ${d.durationMs}\nΔt = ${(android.os.SystemClock.elapsedRealtime()-d.completedAt)/1000}s\nUNVALIDATED_MODEL_SCORE"
                val status=when(NeuralPicker.liveStatus){
                    "STOPPED" -> R.string.sg_phase_stopped
                    "MODEL_MISSING" -> R.string.sg_phase_model_missing
                    "CALIBRATION_REQUIRED" -> R.string.sg_phase_calibration_required
                    "SENSOR_CONTEXT_REQUIRED" -> R.string.sg_phase_sensor_context_required
                    "KEEP_STATIONARY" -> R.string.sg_phase_keep_stationary
                    "LOCATION_REQUIRED" -> R.string.sg_phase_location_required
                    "COLLECTING" -> R.string.sg_phase_collecting
                    "PROCESSING" -> R.string.sg_phase_processing
                    "ANALYZED" -> R.string.sg_phase_analyzed
                    "WINDOW_REJECTED" -> R.string.sg_phase_window_rejected
                    "INFERENCE_ERROR" -> R.string.sg_phase_inference_error
                    "RUNTIME_ERROR" -> R.string.sg_phase_runtime_error
                    else -> 0
                }
                val statusText=if(status==0) NeuralPicker.liveStatus else getString(status)
                if(professional) view.append("\n"+statusText)
                else view.text=if(!NeuralPicker.installed(this@MainActivity)) getString(R.string.sg_phase_model_missing) else statusText
                if(dialog.isShowing)handler.postDelayed(this,1000)
            }
        }
        dialog.setOnDismissListener{handler.removeCallbacks(refresh)}
        dialog.show();refresh.run()
    }

    private fun stationTask(title:Int=R.string.sg_advanced_5, work:()->String) { Thread {
        val message=runCatching(work).getOrElse { getString(R.string.sg_dynamic_3, it.message.orEmpty()) }
        runOnUiThread { if(!isDestroyed && !isFinishing) androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton(R.string.sg_dialog_close,null).show() }
    }.start() }
    private var lanDiscovery: LanDiscovery? = null
    private fun discoverStations() {
        lanDiscovery?.stop()
        val output=android.widget.TextView(this).apply { text=getString(R.string.sg_feedback_7); setTextIsSelectable(true) }
        val d=LanDiscovery(applicationContext){message->runOnUiThread{if(!isDestroyed)output.append("\n"+message)}}
        lanDiscovery=d
        val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_6).setView(output).setPositiveButton(R.string.sg_dialog_close,null).create()
        dialog.setOnDismissListener{d.stop();if(lanDiscovery===d)lanDiscovery=null}
        dialog.show()
        runCatching{d.scan()}.onFailure{output.append("\n" + getString(R.string.sg_dynamic_4))}
    }
    private fun selectLanStation() {
        lanDiscovery?.stop()
        val peers=linkedMapOf<String,String>()
        val list=android.widget.ListView(this)
        val adapter=android.widget.ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,mutableListOf<String>())
        list.adapter=adapter
        val status=TextView(this).apply { setText(R.string.sg_feedback_7); setPadding(16.dp(),8.dp(),16.dp(),8.dp()) }
        val panel=android.widget.LinearLayout(this).apply {
            orientation=android.widget.LinearLayout.VERTICAL
            addView(status)
            addView(list,android.widget.LinearLayout.LayoutParams(-1,240.dp()))
        }
        lateinit var d:LanDiscovery
        d=LanDiscovery(applicationContext,found={name,ip->runOnUiThread {
            if(lanDiscovery===d && !isDestroyed && !isFinishing) {
                if(ip==null) peers.remove(name) else peers[name]=ip
                adapter.clear();adapter.addAll(peers.keys.sorted());adapter.notifyDataSetChanged()
            }
        }}){message->runOnUiThread {
            if(lanDiscovery===d && !isDestroyed && !isFinishing) status.text=message
        }}
        lanDiscovery=d
        val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_7).setView(panel).setNegativeButton(R.string.sg_dialog_close,null).create()
        list.setOnItemClickListener { _,_,index,_->
            val name=adapter.getItem(index) ?: return@setOnItemClickListener
            val ip=peers[name] ?: return@setOnItemClickListener
            val target=d.target(name)?.let{DynamicDestination.encode(it)} ?: ip
            dialog.dismiss();lanDialog(false,target)
        }
        dialog.setOnDismissListener{d.stop();if(lanDiscovery===d)lanDiscovery=null}
        dialog.show()
        runCatching{d.scan()}.onFailure{status.setText(R.string.sg_dynamic_4)}
    }
    private var lanDestination: Pair<String,String>? = null
    private val lanPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val destination=lanDestination; lanDestination=null
        if(uri!=null && destination!=null) stationTask {
            val pick=contentResolver.openInputStream(uri)?.use { ResearchImport.read(it) }?.single() ?: error("CSV indisponibil")
            val signed=StationIdentity.export(applicationContext,pick)
            val submission=StationOutbox.submit(applicationContext,destination.first,destination.second,signed)
            getString(R.string.sg_sync_detailed,
                if(submission.state==StationOutbox.DeliveryState.NEW) 1 else 0,
                if(submission.state==StationOutbox.DeliveryState.PENDING) 1 else 0,
                if(submission.state==StationOutbox.DeliveryState.DELIVERED) 1 else 0,0)
        }
    }
    private fun lanDialog(receive:Boolean, selectedHost:String="") {
        val host=android.widget.EditText(this).apply{hint=if(receive) getString(R.string.sg_input_12) else getString(R.string.sg_input_13);setText(selectedHost)}
        val secret=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_14);inputType=129}
        val stationId=if(receive) null else runCatching{DynamicDestination.id(selectedHost)}.getOrNull()
        val remember=android.widget.CheckBox(this).apply {
            setText(R.string.sg_remember_station)
            visibility=if(stationId!=null) android.view.View.VISIBLE else android.view.View.GONE
        }
        if(stationId!=null) {
            host.isEnabled=false
            runCatching{StationCredentials.read(applicationContext,stationId)}.getOrNull()?.let {
                secret.setText(it);remember.isChecked=true
            }
        }
        val layout=android.widget.LinearLayout(this).apply{orientation=android.widget.LinearLayout.VERTICAL;if(!receive)addView(host);addView(secret);addView(remember)}
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(if(receive) getString(R.string.sg_dynamic_6) else getString(R.string.sg_dynamic_7)).setView(layout).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_continue){_,_->
            val h=host.text.toString().trim();val k=secret.text.toString().trim()
            if(runCatching { LanTransport.key(k); if(!receive) DynamicDestination.validate(h) }.isFailure) {
                Toast.makeText(this,getString(R.string.sg_input_15),Toast.LENGTH_LONG).show()
                return@setPositiveButton
            }
            if(receive) stationTask {
                val advertisement=LanDiscovery(applicationContext){}
                val result=try { LanTransport.receiveMany("",k,onBound={runCatching{advertisement.advertise()}}){bytes->TrustedStations(applicationContext).use{it.accept(bytes,System.currentTimeMillis(),allowRetry=true)!=null}} } finally { advertisement.stop() }
                "Acceptate: ${result.accepted}; respinse: ${result.rejected}; erori transport: ${result.failed}"
            } else {
                if(stationId!=null && h==selectedHost) {
                    val saved=runCatching {
                        if(remember.isChecked) StationCredentials.save(applicationContext,stationId,k)
                        else StationCredentials.remove(applicationContext,stationId)
                    }
                    if(saved.isFailure) {
                        Toast.makeText(this,getString(R.string.sg_feedback_17),Toast.LENGTH_LONG).show()
                        return@setPositiveButton
                    }
                }
                lanDestination=Pair(h,k);lanPicker.launch(arrayOf("text/*","*/*"))
            }
        }.show()
    }
    private fun persistentReceiver() {
        val secret=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_14);inputType=129}
        val layout=android.widget.LinearLayout(this).apply{orientation=android.widget.LinearLayout.VERTICAL;addView(secret)}
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_8).setView(layout).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_start){_,_->
            val k=secret.text.toString().trim()
            if(runCatching{LanTransport.key(k)}.isSuccess) {
                ContextCompat.startForegroundService(this, android.content.Intent(this,LanReceiverService::class.java).putExtra("secret",k))
            } else Toast.makeText(this,getString(R.string.sg_input_15),Toast.LENGTH_LONG).show()
        }.show()
    }
    private var collectiveDestinations: Set<String> = emptySet()
    private val collectivePicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val approved=collectiveDestinations
        collectiveDestinations=emptySet()
        if(uri!=null && approved.isNotEmpty()) stationTask {
            val pick=contentResolver.openInputStream(uri)?.use { ResearchImport.read(it) }?.single()
                ?: error(getString(R.string.sg_feedback_2))
            val report=ReviewedStationSync.enqueue(applicationContext,pick,approved)
            getString(R.string.sg_sync_detailed,report.queued.size,report.pending.size,report.delivered.size,report.failed.size)
        }
    }
    private fun selectCollectiveDestinations() {
        val ids=StationCredentials.destinations(applicationContext)
        if(ids.isEmpty()) {
            Toast.makeText(this,R.string.sg_feedback_10,Toast.LENGTH_LONG).show()
            return
        }
        val checked=BooleanArray(ids.size)
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.sg_send_remembered)
            .setMultiChoiceItems(ids.toTypedArray(),checked){_,index,value->checked[index]=value}
            .setNegativeButton(R.string.sg_dialog_cancel,null)
            .setPositiveButton(R.string.sg_dialog_continue){_,_->
                collectiveDestinations=ids.filterIndexed{index,_->checked[index]}.toSet()
                if(collectiveDestinations.isNotEmpty()) collectivePicker.launch(arrayOf("text/*","*/*"))
            }.show()
    }
    private fun showLocalObservations(excluded: Boolean = false) {
        Thread {
            val files=java.io.File(filesDir,"events").listFiles()?.filter {
                it.isFile && it.name.endsWith(".csv.review.csv") && it.length() in 1L..2_000_000L &&
                    java.io.File(it.parentFile,it.name.removeSuffix(".review.csv")).isFile
            }?.sortedByDescending { it.lastModified() }?.take(50).orEmpty()
            runOnUiThread {
                if(isFinishing || isDestroyed) return@runOnUiThread
                val builder=androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(if(excluded) getString(R.string.sg_review_excluded_title) else getString(R.string.sg_unreviewed_observations))
                    .setNeutralButton(if(excluded) getString(R.string.sg_review_pending) else getString(R.string.sg_review_excluded)) { _, _ -> showLocalObservations(!excluded) }
                    .setNegativeButton(R.string.sg_dialog_close,null)
                if(files.isEmpty()) builder.setMessage(R.string.sg_feedback_20)
                else builder.setItems(files.map { it.name.removeSuffix(".csv.review.csv") }.toTypedArray()) { _, index ->
                    Thread {
                        val report=runCatching {
                            files[index].bufferedReader().use { reader ->
                                val header=reader.readLine() ?: error("Missing header")
                                require(header=="candidate_elapsed_ns,energy_ratio,gnss_estimated_utc_ms,gnss_reported_component_ms,gnss_anchor_age_s,window_complete,sample_rate_hz,max_gap_ms,station_lat,station_lon,station_accuracy_m,status")
                                val rows=reader.lineSequence().take(100).filter { row ->
                                    val fields=row.split(',')
                                    fields.size==12 && fields.last()=="UNREVIEWED_ENERGY_ONSET" &&
                                        fields[0].toLongOrNull()?.let { it>=0 }==true &&
                                        fields[1].toDoubleOrNull()?.let { it.isFinite() && it>=4 }==true &&
                                        fields[5] in setOf("true","false") &&
                                        (fields[8].isBlank()==fields[9].isBlank()) &&
                                        (fields[10].isBlank() || fields[8].isNotBlank()) &&
                                        (2..10).filter { it!=5 }.all { column ->
                                            fields[column].isBlank() || fields[column].toDoubleOrNull()?.let { value ->
                                                value.isFinite() && when(column) {
                                                    2,6 -> value>0
                                                    4 -> value in 0.0..30.0
                                                    8 -> value in -90.0..90.0
                                                    9 -> value in -180.0..180.0
                                                    else -> value>=0
                                                }
                                            }==true
                                        }
                                }.toList()
                                rows.map { it.split(',') }
                            }
                        }.getOrNull()
                        runOnUiThread {
                            if(!isFinishing && !isDestroyed) {
                                val decisions=getSharedPreferences("local_observation_review",MODE_PRIVATE)
                                fun candidateKey(row: List<String>): String {
                                    val bytes=java.security.MessageDigest.getInstance("SHA-256")
                                        .digest((files[index].name+"\n"+row.joinToString(",")).toByteArray(Charsets.UTF_8))
                                    return bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
                                }
                                val candidates=report.orEmpty().filter { decisions.getBoolean(candidateKey(it),false)==excluded }.sortedBy { it[0].toLong() }.distinctBy { candidateKey(it) }
                                val dialog=androidx.appcompat.app.AlertDialog.Builder(this)
                                    .setTitle(if(excluded) getString(R.string.sg_review_excluded_title) else getString(R.string.sg_unreviewed_observations))
                                    .setNeutralButton(if(excluded) getString(R.string.sg_review_pending) else getString(R.string.sg_review_excluded)) { _, _ -> showLocalObservations(!excluded) }
                                    .setNegativeButton(R.string.sg_dialog_close,null)
                                if(candidates.isEmpty()) dialog.setMessage(R.string.sg_feedback_20)
                                else dialog.setItems(candidates.map { row ->
                                    val utc=row[2].toDoubleOrNull()?.takeIf { it.isFinite() && it>0 }
                                    val time=utc?.let { java.text.DateFormat.getDateTimeInstance().apply { timeZone=java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(it.toLong()))+" UTC" } ?: "—"
                                    "$time · E × ${row[1]}"
                                }.toTypedArray()) { _, selected ->
                                    val row=candidates[selected]
                                    val details=listOf("elapsed ns" to row[0],"E ratio" to row[1],"UTC ms (GNSS)" to row[2],"GNSS component ms" to row[3],"GNSS age s" to row[4],"window complete" to row[5],"Hz" to row[6],"gap ms" to row[7],"lat" to row[8],"lon" to row[9],"accuracy m" to row[10])
                                    androidx.appcompat.app.AlertDialog.Builder(this)
                                        .setTitle(R.string.sg_unreviewed_observations)
                                        .setMessage(details.joinToString("\n") { (label,value) -> "$label: ${value.ifBlank { "—" }}" })
                                        .setNeutralButton(if(excluded) getString(R.string.sg_review_restore) else getString(R.string.sg_review_exclude)) { _, _ ->
                                            androidx.appcompat.app.AlertDialog.Builder(this)
                                                .setTitle(R.string.sg_unreviewed_observations)
                                                .setMessage(if(excluded) getString(R.string.sg_review_restore_confirm) else getString(R.string.sg_review_exclude_confirm))
                                                .setNegativeButton(android.R.string.cancel,null)
                                                .setPositiveButton(android.R.string.ok) { _, _ ->
                                                    decisions.edit().putBoolean(candidateKey(row),!excluded).apply()
                                                    showLocalObservations(excluded)
                                                }.show()
                                        }
                                        .setPositiveButton(R.string.sg_dialog_close,null).show()
                                }
                                dialog.show()
                            }
                        }
                    }.start()
                }
                builder.show()
            }
        }.start()
    }

    private var lastResearchResult="No regional research result received"
    private var researchExtras:android.os.Bundle?=null
    private fun configureResearch() {
        val fields=linkedMapOf<String,android.widget.EditText>()
        val panel=android.widget.LinearLayout(this).apply { orientation=android.widget.LinearLayout.VERTICAL;setPadding(16.dp(),8.dp(),16.dp(),8.dp()) }
        val labels=linkedMapOf("endpoint" to "HTTPS endpoint", "token" to "Access token",
            "lat" to "Target latitude","lon" to "Target longitude","clock_uncertainty_ms" to "Calibrated UTC uncertainty (ms)",
            "calibration_expires" to "Calibration expiry (UTC epoch ms)",
            "south" to "Region south","north" to "Region north","west" to "Region west","east" to "Region east",
            "p_speed" to "P model speed (km/s)","s_speed" to "S model speed (km/s)","depth" to "Model depth (km)",
            "radius" to "Search radius (km)","step" to "Grid step (km)","rms" to "Maximum RMS (s)","onset_sigma" to "Onset uncertainty (s)")
        panel.addView(TextView(this).apply { text="Experimental research only. Shares signed location and timing observations with the configured server. Use independently calibrated timing and a documented regional model. Not a public warning system." })
        val profileInput=android.widget.EditText(this).apply { hint="Research profile JSON";setSingleLine(false);maxLines=5;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;if(android.os.Build.VERSION.SDK_INT>=26)importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO;isSaveEnabled=false }
        panel.addView(profileInput)
        panel.addView(MaterialButton(this).apply { text="Use current location";isAllCaps=false;setOnClickListener {
            val loc=LocationTimeSync(this@MainActivity).getCurrentLocation()
            if(loc==null || !loc.latitude.isFinite() || !loc.longitude.isFinite()) Toast.makeText(this@MainActivity,"Location unavailable",Toast.LENGTH_LONG).show()
            else { fields["lat"]?.setText(loc.latitude.toString());fields["lon"]?.setText(loc.longitude.toString()) }
        } })
        panel.addView(MaterialButton(this).apply { text="Load research profile";isAllCaps=false;setOnClickListener {
            val loaded=runCatching {
                val raw=profileInput.text.toString();require(raw.length in 1..16384)
                val json=org.json.JSONObject(raw)
                require(json.keys().asSequence().toSet()==labels.keys)
                labels.keys.associateWith { key -> json.get(key).toString() }
            }.getOrNull()
            if(loaded==null)Toast.makeText(this@MainActivity,"Invalid research profile",Toast.LENGTH_LONG).show()
            else { loaded.forEach { (key,value)->fields[key]?.setText(value) };profileInput.text.clear() }
        } })
        labels.forEach { (key,label) ->
            val field=android.widget.EditText(this).apply {
                hint=label;setSingleLine(true)
                if(key=="token"){inputType=129;isSaveEnabled=false;if(android.os.Build.VERSION.SDK_INT>=26)importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO}
                else if(key!="endpoint")inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            }
            researchExtras?.let { saved -> saved.get("research_"+key)?.let { field.setText(it.toString()) } }
            fields[key]=field;panel.addView(field)
        }
        val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Regional research")
            .setView(android.widget.ScrollView(this).apply{addView(panel)})
            .setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton("Disable"){_,_->researchExtras=null;stopSeismo()}
            .setPositiveButton("Enable",null).create()
        dialog.setOnShowListener {
            dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val validation=runCatching {
                    android.os.Bundle().apply {
                        putBoolean("research_opt_in",true)
                        fields.forEach { (key,field) ->
                            val value=field.text.toString().trim()
                            when(key){
                                "endpoint","token"->putString("research_"+key,value)
                                "calibration_expires"->putLong("research_"+key,requireNotNull(value.toLongOrNull()) { "Invalid calibration expiry" })
                                else->putDouble("research_"+key,requireNotNull(value.toDoubleOrNull()) { "Invalid ${labels[key]}" })
                            }
                        }
                    }.also { ResearchServiceConfig.parse(Intent().putExtras(it)) }
                }
                val bundle=validation.getOrNull()
                if(bundle==null){
                    val error=validation.exceptionOrNull()
                    val message=if(error is IllegalArgumentException) error.message ?: "Invalid research configuration" else "Invalid research configuration"
                    Toast.makeText(this,message,Toast.LENGTH_LONG).show()
                }
                else { researchExtras=bundle;stopSeismo();dialog.dismiss();if(hasPermissions())startSeismo() }
            }
        }
        dialog.show()
    }
    private fun stationMenu() {
        val labels=intArrayOf(R.string.sg_station_group_lan,R.string.sg_station_group_sync,R.string.sg_station_group_identity,R.string.sg_station_group_analysis,R.string.sg_station_group_files)
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_menu_4)
            .setItems(labels.map{getString(it)}.toTypedArray()){_,index->stationSection(index)}
            .setNegativeButton(R.string.sg_dialog_close,null).show()
    }

    private fun stationSection(selected:Int) {
        val groups=listOf(intArrayOf(10,11,7,8,9),intArrayOf(12,13,14,15),intArrayOf(0,1,3,4),intArrayOf(6,16,17,18),intArrayOf(2,5))
        val labels=intArrayOf(R.string.sg_station_group_lan,R.string.sg_station_group_sync,R.string.sg_station_group_identity,R.string.sg_station_group_analysis,R.string.sg_station_group_files)
        val names=intArrayOf(R.string.sg_menu_5,R.string.sg_menu_6,R.string.sg_menu_7,R.string.sg_menu_8,R.string.sg_menu_9,R.string.sg_menu_10,R.string.sg_menu_11,R.string.sg_menu_12,R.string.sg_menu_13,R.string.sg_menu_14,R.string.sg_menu_15,R.string.sg_menu_16,R.string.sg_menu_17,R.string.sg_menu_18,R.string.sg_menu_19,R.string.sg_menu_20,R.string.sg_menu_21,R.string.sg_menu_22,R.string.sg_menu_23)
        val panel=android.widget.LinearLayout(this).apply {
            orientation=android.widget.LinearLayout.VERTICAL
            setPadding(16.dp(),8.dp(),16.dp(),16.dp())
        }
        val scroll=android.widget.ScrollView(this).apply { addView(panel) }
        val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_menu_4)
            .setView(scroll).setNegativeButton(R.string.sg_dialog_close,null)
            .setNeutralButton(android.R.string.cancel){_,_->stationMenu()}.create()
        groups.forEachIndexed { index, ids ->
            if(index!=selected)return@forEachIndexed
            if(index>0) panel.addView(android.view.View(this).apply { alpha=0.25f; setBackgroundColor(android.util.TypedValue().let { value -> theme.resolveAttribute(android.R.attr.textColorSecondary,value,true); if(value.resourceId!=0) ContextCompat.getColor(this@MainActivity,value.resourceId) else value.data }) },android.widget.LinearLayout.LayoutParams(-1,1.dp()).apply { topMargin=12.dp() })
            panel.addView(TextView(this).apply {
                setText(labels[index]); textSize=18f
                setTypeface(typeface,android.graphics.Typeface.BOLD)
                setPadding(0,16.dp(),0,8.dp())
            })
            if(index==4) panel.addView(MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.sg_menu_29);isAllCaps=false;minHeight=56.dp()
                setOnClickListener { dialog.dismiss();researchPicker.launch(arrayOf("text/*","application/octet-stream")) }
            },android.widget.LinearLayout.LayoutParams(-1,-2))
            if(index==3) panel.addView(MaterialButton(this).apply { text="Regional research result";isAllCaps=false;setOnClickListener { androidx.appcompat.app.AlertDialog.Builder(this@MainActivity).setTitle("Experimental result").setMessage(lastResearchResult).setPositiveButton(android.R.string.ok,null).show() } })
            if(index==3) panel.addView(MaterialButton(this).apply { text="Regional research (experimental)";isAllCaps=false;setOnClickListener { dialog.dismiss();configureResearch() } })
            if(index==3) panel.addView(MaterialButton(this).apply {
                setText(R.string.sg_unreviewed_observations); isAllCaps=false; minHeight=56.dp()
                setOnClickListener { dialog.dismiss(); showLocalObservations() }
            },android.widget.LinearLayout.LayoutParams(-1,-2))
            if(index==1) panel.addView(MaterialButton(this).apply {
                setText(R.string.sg_send_remembered);isAllCaps=false;minHeight=48.dp()
                setOnClickListener { dialog.dismiss();selectCollectiveDestinations() }
            },android.widget.LinearLayout.LayoutParams(-1,-2))
            ids.forEach { id ->
                panel.addView(MaterialButton(this,null,if(id in setOf(11,12,17)) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    setText(names[id]); isAllCaps=false
                    minHeight=56.dp()
                    gravity=android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                    setPaddingRelative(16.dp(),8.dp(),16.dp(),8.dp())
                    setOnClickListener { dialog.dismiss(); stationAction(id) }
                },android.widget.LinearLayout.LayoutParams(-1,-2))
            }
        }
        dialog.show()
    }
    private fun stationAction(i:Int){
            when(i) {
                0 -> stationTask { val k=StationIdentity.key(); getString(R.string.sg_dynamic_8, SignedStationBatch.fingerprint(k.public), java.util.Base64.getEncoder().encodeToString(k.public.encoded)) }
                1 -> { val key=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_16)}; val fp=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_17)}; val layout=android.widget.LinearLayout(this).apply{orientation=android.widget.LinearLayout.VERTICAL;addView(key);addView(fp)}; androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_9).setView(layout).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_authorize){_,_->val k=key.text.toString().trim();val f=fp.text.toString().trim();stationTask{TrustedStations(applicationContext).use{it.enroll(k,f)};getString(R.string.sg_feedback_8)}}.show() }
                2 -> signedPicker.launch(arrayOf("application/octet-stream","*/*"))
                3 -> { val id=android.widget.EditText(this).apply{hint=getString(R.string.sg_input_18)}; androidx.appcompat.app.AlertDialog.Builder(this).setTitle(getString(R.string.sg_menu_8)).setView(id).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_revoke){_,_->val f=id.text.toString().trim();stationTask{TrustedStations(applicationContext).use{it.revoke(f)};if(DynamicDestination.validId(f)) { StationOutbox.cancelStation(applicationContext,f); StationCredentials.remove(applicationContext,f) };getString(R.string.sg_feedback_9)}}.show() }
                5 -> exportPicker.launch(arrayOf("text/*","*/*"))
                6 -> locateTrusted()
                16 -> groupTrusted()
                17 -> groupTrusted(true)
                18 -> { getSharedPreferences("collective",MODE_PRIVATE).edit().remove("config").apply(); Toast.makeText(this,getString(R.string.sg_input_19),Toast.LENGTH_SHORT).show() }
                7 -> stationTask { "Secret LAN (distribuie prin canal privat): ${LanTransport.newSecret()}" }
                8 -> lanDialog(false)
                9 -> lanDialog(true)
                10 -> discoverStations()
                11 -> selectLanStation()
                12 -> persistentReceiver()
                14 -> stationTask { getString(R.string.sg_dynamic_9, StationOutbox.pending(applicationContext).toString()) }
                15 -> stationTask { StationOutbox.cancelAll(applicationContext); getString(R.string.sg_dynamic_10) }
                13 -> stopService(android.content.Intent(this, LanReceiverService::class.java))
                4 -> stationTask { TrustedStations(applicationContext).use{it.history(System.currentTimeMillis()).joinToString("\n"){p->"${p.station}: ${p.utcMs} UTC ms"}.ifBlank{getString(R.string.sg_feedback_10)}} }
            }
    }
    private val researchPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            Thread {
                val result = runCatching { contentResolver.openInputStream(uri)?.use { ResearchImport.read(it) } ?: error(getString(R.string.sg_feedback_6)) }
                runOnUiThread { if (!isFinishing && !isDestroyed) result.fold({ showResearchModel(it) }, { Toast.makeText(this,"Import invalid: ${it.message}",Toast.LENGTH_LONG).show() }) }
            }.start()
        }
    }
    private fun showResearchModel(picks: List<StationExchange.Pick>) {
        val fields = listOf(getString(R.string.sg_input_3), getString(R.string.sg_input_4), getString(R.string.sg_input_5), getString(R.string.sg_input_6)).map { label -> android.widget.EditText(this).apply { hint=label; inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL } }
        val layout=android.widget.LinearLayout(this).apply { orientation=android.widget.LinearLayout.VERTICAL; fields.forEach { addView(it) } }
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(getString(R.string.sg_dynamic_11, picks.size)).setView(layout).setNegativeButton(R.string.sg_dialog_cancel,null).setPositiveButton(R.string.sg_dialog_calculate) { _,_ ->
            val model=runCatching { val v=fields.map { it.text.toString().toDouble() }; ResearchImport.Model(v[0],v[1],v[2],v[3]) }.getOrNull()
            if(model==null) Toast.makeText(this,getString(R.string.sg_input_20),Toast.LENGTH_LONG).show()
            else Thread {
                val result=runCatching { ResearchImport.solve(picks,model) }
                runOnUiThread { if(!isFinishing && !isDestroyed) {
                    val message=result.fold({ r -> if(r==null) getString(R.string.sg_feedback_11) else getString(R.string.sg_location_1, r.latitude.toString(), r.longitude.toString(), r.solution.rmsSeconds.toString(), r.uncertainty?.let { getString(R.string.sg_location_2, it.major95Km.toString(), it.minor95Km.toString()) } ?: getString(R.string.sg_feedback_16)) }, { getString(R.string.sg_feedback_12) })
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_dialog_experimental_result).setMessage(message).setPositiveButton(R.string.sg_dialog_close,null).show()
                } }
            }.start()
        }.show()
    }
    private var live: EmscLive? = null
    private var liveStatus: String? = null
    private var lastLocal: EarthquakeEvent? = null
    private lateinit var waveform: WaveformView
    private var filterLow=1.0
    private var filterHigh=10.0
    private lateinit var spectrum: SpectrumView
    private lateinit var welchSpectrum: SpectrumView
    private lateinit var spectralHistory: SpectralHistoryView
    private lateinit var tvMetrics: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvAccel: TextView
    private lateinit var tvBaro: TextView
    private lateinit var tvLast: TextView
    private lateinit var btnStart: MaterialButton
    private lateinit var btnStop: MaterialButton

    private val requiredPerms = mutableListOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ).apply {
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "research_regional_result" -> {
                    if(!intent.getBooleanExtra("experimental",false))return
                    val count=intent.getIntExtra("station_count",0)
                    val remaining=intent.getDoubleExtra("remaining_seconds",Double.NaN)
                    val detail=if(remaining.isFinite()) "Model S: %.1f s".format(remaining) else "No reliable model estimate"
                    lastResearchResult="Experimental regional coincidence: $count stations\n$detail\nNot a confirmed earthquake or public warning."
                    Toast.makeText(this@MainActivity,lastResearchResult,Toast.LENGTH_LONG).show()
                }
                SeismoService.BROADCAST_ACCEL -> {
                    intent.getStringExtra("neural")?.let { tvStatus.text=it; return }
                    intent.getStringExtra("error")?.let { tvStatus.text=it; return }
                    tvMetrics.text = listOf(getString(R.string.sg_feedback_13) to "hz", "RMS (m/s²)" to "rms", "STA/LTA" to "ratio", getString(R.string.sg_feedback_14) to "dominant").joinToString("\n") { (label,key) -> "$label: " + if(intent.hasExtra(key)) "%.2f".format(intent.getDoubleExtra(key, Double.NaN)) else getString(R.string.sg_feedback_15) }
                    intent.getFloatArrayExtra("waveform")?.let { waveform.update(it,intent.getLongArrayExtra("waveformNanos") ?: LongArray(0)) }
                    val raw=intent.getFloatArrayExtra("waveform")
                    val times=intent.getLongArrayExtra("waveformNanos")
                    val filtered=findViewById<WaveformView>(R.id.filteredWaveform)
                    if(raw!=null && times!=null && raw.size==times.size*3){
                        val rows=List(times.size){i->MotionSample(times[i],raw[3*i],raw[3*i+1],raw[3*i+2])}
                        val result=FilteredMotion.bandPass(rows,filterLow,filterHigh)
                        if(result!=null) filtered.update(result.samples.flatMap{listOf(it.x,it.y,it.z)}.toFloatArray(),result.samples.map{it.nanos}.toLongArray())
                        else filtered.update(FloatArray(0),LongArray(0))
                    } else filtered.update(FloatArray(0),LongArray(0))

                    spectrum.update(intent.getDoubleArrayExtra("psd"),intent.getDoubleExtra("psdBinHz",Double.NaN))
                    welchSpectrum.update(intent.getDoubleArrayExtra("welchPsd"),intent.getDoubleExtra("welchBinHz",Double.NaN),intent.getIntExtra("welchSegments",0))
                    val density=intent.getDoubleArrayExtra("welchPsd")
                    val df=intent.getDoubleExtra("welchBinHz",Double.NaN)
                    val band=density?.let { BandPower.integrate(SignalAnalysis.Spectrum(df,it.toList()),filterLow,filterHigh) }
                    findViewById<android.widget.TextView>(R.id.bandPower).text=if(band==null) getString(R.string.sg_band_unavailable) else getString(R.string.sg_band_result,filterLow,filterHigh,band.meanSquare,band.resolutionHz,band.bins)

                    val baseline=intent.getDoubleExtra("baselineRms",Double.NaN)
                    val contrast=intent.getDoubleExtra("energyContrastDb",Double.NaN)
                    findViewById<android.widget.TextView>(R.id.energyMetrics).text=getString(R.string.sg_energy_baseline,if(baseline.isFinite()) "%.4f".format(baseline) else "—")+"\n"+getString(R.string.sg_energy_contrast,if(contrast.isFinite()) "%.2f".format(contrast) else "—")

                    spectralHistory.update(intent.getLongExtra("psdTime",-1L),intent.getDoubleArrayExtra("psd"),intent.getDoubleExtra("psdBinHz",Double.NaN))
                    val accel = intent.getFloatExtra("accel", Float.NaN)
                    val statSec = intent.getIntExtra("stationary", 0)
                    val isStat = intent.getBooleanExtra("isStationary", false)
                    tvAccel.text = getString(R.string.sg_live_6, accel, statSec, if (isStat) "✓" else getString(R.string.sg_live_7))
                }
                SeismoService.BROADCAST_BARO -> {
                    val baro = intent.getStringExtra("baro") ?: "--"
                    tvBaro.text = getString(R.string.sg_live_8, baro)
                }
                SeismoService.BROADCAST_QUAKE -> {
                    val peak = intent.getFloatExtra("peak", Float.NaN)
                    lastLocal = EarthquakeEvent(0, intent.getLongExtra("utc",0), intent.getDoubleExtra("lat",Double.NaN).takeIf{it.isFinite()}, intent.getDoubleExtra("lon",Double.NaN).takeIf{it.isFinite()}, null,peak,null)
                    val location = intent.getStringExtra("location") ?: getString(R.string.sg_feedback_16)
                    tvLast.text = getString(R.string.sg_dynamic_12, peak, location)

                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread { runCatching { StationOutbox.recover(applicationContext) } }.start()
        setContentView(R.layout.activity_main)
        val root=findViewById<android.view.View>(R.id.dashboardRoot)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root){v,insets->
            val bars=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(root)
        val nav = findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
        val pages = mapOf(R.id.navMonitor to R.id.pageMonitor, R.id.navCatalog to R.id.pageCatalog, R.id.navStations to R.id.pageStations, R.id.navSettings to R.id.pageSettings)
        nav.setOnItemSelectedListener { item ->
            val selected = pages[item.itemId] ?: return@setOnItemSelectedListener false
            pages.values.forEach { id -> findViewById<android.view.View>(id).visibility = if(id == selected) android.view.View.VISIBLE else android.view.View.GONE }
            findViewById<android.widget.ScrollView>(R.id.dashboardScroll).scrollTo(0,0)
            true
        }
        nav.selectedItemId = R.id.navMonitor
        val map = findViewById<SeismicMapView>(R.id.seismicMap)
        val mapStatus = findViewById<TextView>(R.id.mapStatus)
        val refresh = findViewById<MaterialButton>(R.id.btnMapRefresh)
        map.onEvent = { event ->
            val missing = getString(R.string.sg_history_unknown)
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(event.place)
                .setMessage(getString(R.string.sg_map_detail, event.source, event.id, java.time.Instant.ofEpochMilli(event.utcMillis).toString(), event.magnitude?.toString() ?: missing, event.magnitudeType.orEmpty(), event.latitude.toString(), event.longitude.toString(), event.depthKm?.toString() ?: missing))
                .setPositiveButton(R.string.sg_dialog_close, null).show()
        }
        refresh.setOnClickListener {
            refresh.isEnabled = false
            Thread {
                val results = CatalogSync.fetchAll(applicationContext)
                val online = results.values.any { it.isSuccess }
                val result = runCatching { CatalogStore(applicationContext).use { it.recent() } }
                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        refresh.isEnabled = true
                        result.onSuccess { events ->
                            val count = map.setEvents(events)
                            mapStatus.text = (if(count == 0) getString(R.string.sg_map_empty) else getString(R.string.sg_map_count, count)) + if(!online) "\n"+getString(R.string.sg_feedback_17) else ""
                        }.onFailure { mapStatus.setText(R.string.sg_feedback_17) }
                    }
                }
            }.start()
        }
        findViewById<MaterialButton>(R.id.btnMapReset).setOnClickListener { map.resetViewport() }
        var selectedSource = 0
        var selectedMagnitude = 0
        findViewById<MaterialButton>(R.id.btnMapFilter).setOnClickListener {
            val sources = arrayOf(null,"USGS","INGV","EMSC","GFZ")
            val magnitudes = arrayOf(null,2.0,3.0,4.0,5.0,6.0)
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_map_source)
                .setSingleChoiceItems(sources.map { it ?: getString(R.string.sg_map_all) }.toTypedArray(),selectedSource) { dialog, index ->
                    dialog.dismiss()
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_map_magnitude)
                        .setSingleChoiceItems(magnitudes.map { it?.let { value -> "M ≥ "+value } ?: getString(R.string.sg_map_all) }.toTypedArray(),selectedMagnitude) { second, mag ->
                            selectedSource=index; selectedMagnitude=mag
                            val count=map.filter(sources[index],magnitudes[mag])
                            mapStatus.text=getString(R.string.sg_map_count,count)
                            second.dismiss()
                        }.setNegativeButton(R.string.sg_dialog_cancel,null).show()
                }.setNegativeButton(R.string.sg_dialog_cancel,null).show()
        }
        var selectedDepth = 0
        findViewById<MaterialButton>(R.id.btnMapDepth).setOnClickListener {
            val depths = arrayOf(null, 10.0, 30.0, 70.0, 300.0)
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_history_depth)
                .setSingleChoiceItems(depths.map { it?.let { d -> "≤ $d km" } ?: getString(R.string.sg_map_all) }.toTypedArray(),selectedDepth) { dialog,index ->
                    selectedDepth=index
                    val count=map.filter(arrayOf(null,"USGS","INGV","EMSC","GFZ")[selectedSource],arrayOf(null,2.0,3.0,4.0,5.0,6.0)[selectedMagnitude],depths[index])
                    mapStatus.text=getString(R.string.sg_map_count,count)
                    dialog.dismiss()
                }.setNegativeButton(R.string.sg_dialog_cancel,null).show()
        }
        findViewById<MaterialButton>(R.id.btnMapHistory).setOnClickListener {
            val reports=map.visibleReports().sortedByDescending { it.utcMillis }
            if(reports.isEmpty()) {
                Toast.makeText(this,R.string.sg_history_empty,Toast.LENGTH_SHORT).show()
            } else {
                val list=android.widget.ListView(this)
                val missing=getString(R.string.sg_history_unknown)
                list.adapter=android.widget.ArrayAdapter(this,android.R.layout.simple_list_item_1,reports.map { e ->
                    getString(R.string.sg_history_row, e.source, e.magnitude?.toString() ?: missing, e.magnitudeType.orEmpty(), e.place, java.time.Instant.ofEpochMilli(e.utcMillis).toString())
                })
                val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_history_title).setView(list).setPositiveButton(R.string.sg_dialog_close,null).create()
                list.setOnItemClickListener { _,_,position,_ -> dialog.dismiss(); map.onEvent?.invoke(reports[position]) }
                dialog.show()
            }
        }
        findViewById<MaterialButton>(R.id.btnMapStats).setOnClickListener {
            val reports=map.visibleReports()
            val stats=CatalogStatistics.compute(reports)
            val missing=getString(R.string.sg_history_unknown)
            val body=buildString {
                appendLine(getString(R.string.sg_stats_total,stats.total))
                appendLine(getString(R.string.sg_stats_warning))
                appendLine()
                stats.sources.forEach { (source,count) -> appendLine("$source: $count") }
                appendLine()
                appendLine(getString(R.string.sg_stats_mag,stats.magnitudeCount,stats.total))
                stats.magnitudeTypes.forEach { (type,range) ->
                    appendLine(getString(R.string.sg_stats_range,type,range.count,range.min.toString(),range.max.toString()))
                }
                appendLine(getString(R.string.sg_stats_depth,stats.depthCount,stats.total,stats.minDepth?.toString() ?: missing,stats.maxDepth?.toString() ?: missing))
                appendLine()
                appendLine(getString(R.string.sg_stats_hours))
                stats.hours.forEach { (hour,count) -> appendLine("$hour: $count") }
            }
            val content=android.widget.LinearLayout(this).apply { orientation=android.widget.LinearLayout.VERTICAL; setPadding(16.dp(),12.dp(),16.dp(),12.dp()) }
            fun chart(title: String, values: Map<String,Int>) {
                content.addView(TextView(this).apply { text=title; textSize=16f; setPadding(0,12.dp(),0,8.dp()) })
                if(values.isEmpty()) {
                    content.addView(TextView(this).apply { setText(R.string.sg_history_empty) })
                } else {
                    content.addView(CatalogBarView(this,values),android.widget.LinearLayout.LayoutParams(-1,(values.size*34+12).dp()))
                }
            }
            chart(getString(R.string.sg_chart_sources),stats.sources)
            chart(getString(R.string.sg_chart_types),stats.magnitudeTypes.mapValues { it.value.count })
            chart(getString(R.string.sg_stats_hours),stats.hours.mapKeys { it.key.removeSuffix(":00Z").replace("T"," ") })
            content.addView(TextView(this).apply { text=body; setTextIsSelectable(true) })
            val scroll=android.widget.ScrollView(this).apply { addView(content) }
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_stats_title).setView(scroll).setPositiveButton(R.string.sg_dialog_close,null).show()
        }
        // Fetch on first catalog visit, not on monitor startup.
        var catalogOpened=false
        nav.setOnItemSelectedListener { item ->
            val selected=pages[item.itemId] ?: return@setOnItemSelectedListener false
            pages.values.forEach { id -> findViewById<android.view.View>(id).visibility=if(id==selected) android.view.View.VISIBLE else android.view.View.GONE }
            findViewById<android.widget.ScrollView>(R.id.dashboardScroll).scrollTo(0,0)
            if(item.itemId==R.id.navCatalog && !catalogOpened){catalogOpened=true;refresh.performClick()}
            true
        }

        findViewById<MaterialButton>(R.id.btnLanguage).setOnClickListener {
            val tags = arrayOf("", "ro", "en", "it", "fr", "es", "de", "ja", "zh-CN")
            val labels = arrayOf(getString(R.string.sg_system_language), "Română", "English", "Italiano", "Français", "Español", "Deutsch", "日本語", "简体中文")
            val current = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().toLanguageTags()
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_language)
                .setSingleChoiceItems(labels, tags.indexOf(current)) { dialog, index ->
                    dialog.dismiss()
                    androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(tags[index]))
                }.show()
        }

        waveform = findViewById(R.id.waveform)
        val prefs=getSharedPreferences("spectral_filter",MODE_PRIVATE)
        val savedLow=prefs.getString("low","1.0")?.toDoubleOrNull()
        val savedHigh=prefs.getString("high","10.0")?.toDoubleOrNull()
        if(savedLow!=null && savedHigh!=null && savedLow.isFinite() && savedHigh.isFinite() && savedLow>0 && savedHigh>savedLow){filterLow=savedLow;filterHigh=savedHigh}
        val filterButton=findViewById<android.widget.Button>(R.id.filterBand)
        fun refreshFilterLabel(){filterButton.text=getString(R.string.sg_filter_band,filterLow,filterHigh)}
        refreshFilterLabel()
        filterButton.setOnClickListener {
            val panel=android.widget.LinearLayout(this).apply { orientation=android.widget.LinearLayout.VERTICAL }
            val low=android.widget.EditText(this).apply { hint=getString(R.string.sg_filter_low);inputType=8194;setText(filterLow.toString()) }
            val high=android.widget.EditText(this).apply { hint=getString(R.string.sg_filter_high);inputType=8194;setText(filterHigh.toString()) }
            panel.addView(low);panel.addView(high)
            val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_filter_config).setView(panel).setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,null).create()
            dialog.setOnShowListener {
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val lo=low.text.toString().replace(',','.').toDoubleOrNull()
                    val hi=high.text.toString().replace(',','.').toDoubleOrNull()
                    if(lo==null || hi==null || !lo.isFinite() || !hi.isFinite() || lo<=0 || hi<=lo){
                        high.error=getString(R.string.sg_filter_invalid)
                    }else{
                        filterLow=lo;filterHigh=hi
                        prefs.edit().putString("low",lo.toString()).putString("high",hi.toString()).apply()
                        findViewById<WaveformView>(R.id.filteredWaveform).update(FloatArray(0),LongArray(0))
                        refreshFilterLabel();dialog.dismiss()
                    }
                }
            }
            dialog.show()
        }

        spectrum = findViewById(R.id.spectrum)
        welchSpectrum = findViewById(R.id.welchSpectrum)
        spectralHistory = findViewById(R.id.spectralHistory)
        findViewById<MaterialButton>(R.id.btnStations).setOnClickListener { stationMenu() }
        val monitorPage=findViewById<android.widget.LinearLayout>(R.id.pageMonitor)
        val phaseButton=com.google.android.material.button.MaterialButton(this).apply{
            setText(R.string.sg_dialog_ai_title)
            setOnClickListener{showPhaseDiagnostics()}
        }
        monitorPage.addView(phaseButton,3,android.widget.LinearLayout.LayoutParams(-1,-2))
        val modePrefs=getSharedPreferences("interface_mode",MODE_PRIVATE)
        val professionalControls=listOf(findViewById<MaterialButton>(R.id.btnStations),findViewById<MaterialButton>(R.id.btnProfessional))
        val modeSwitch=androidx.appcompat.widget.SwitchCompat(this).apply {
            setText(R.string.sg_interface_professional)
            isChecked=modePrefs.getBoolean("professional",false)
            minHeight=48.dp()
        }
        fun applyInterfaceMode(enabled:Boolean){
            professionalControls.forEach{it.visibility=if(enabled) android.view.View.VISIBLE else android.view.View.GONE}
        }
        findViewById<android.widget.LinearLayout>(R.id.pageSettings).addView(modeSwitch,android.widget.LinearLayout.LayoutParams(-1,-2))
        applyInterfaceMode(modeSwitch.isChecked)
        modeSwitch.setOnCheckedChangeListener{_,enabled->
            modePrefs.edit().putBoolean("professional",enabled).apply()
            applyInterfaceMode(enabled)
        }
        findViewById<MaterialButton>(R.id.btnProfessional).setOnClickListener { ProfessionalDialog.show(this) }
        findViewById<MaterialButton>(R.id.btnCalibration).setOnClickListener {
            if(androidx.core.content.ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_phase_location_required)
                    .setMessage(R.string.sg_gravity_model)
                    .setPositiveButton(R.string.sg_dialog_continue){_,_->requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),1002)}
                    .setNeutralButton(R.string.sg_cal_0){_,_->openCalibration()}
                    .setNegativeButton(R.string.sg_dialog_cancel,null).show()
            }else openCalibration()
        }
        findViewById<MaterialButton>(R.id.btnModel).setOnClickListener {
            val actions=if(modeSwitch.isChecked) listOf(1,2,0,3) else listOf(1,2)
            val labels=mapOf(0 to getString(R.string.sg_dialog_ai_import),
                1 to ("PhaseNet ETHZ — "+getString(R.string.sg_dialog_download)),
                2 to getString(R.string.sg_dialog_ai_title),3 to "PhaseNet — self-test")
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_dialog_ai_title)
                .setItems(actions.map{labels.getValue(it)}.toTypedArray()) { _, index ->
                    when(actions[index]){
                        0 -> modelPicker.launch(arrayOf("*/*"))
                        2 -> showPhaseDiagnostics()
                        3 -> stationTask(R.string.sg_dialog_ai_title) { NeuralPicker.selfTest(applicationContext) }
                        1 -> androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_dialog_ai_download)
                            .setMessage(R.string.sg_dialog_ai_warning)
                            .setNegativeButton(R.string.sg_dialog_cancel,null)
                            .setPositiveButton(R.string.sg_dialog_download){_,_->stationTask(R.string.sg_dialog_ai_title){NeuralPicker.download(applicationContext)}}.show()
                    }
                }.setNegativeButton(R.string.sg_dialog_close,null).show()
        }
        findViewById<MaterialButton>(R.id.btnCatalog).setOnClickListener { button ->
            val sources=CatalogClient.Source.values()
            val panel=android.widget.LinearLayout(this).apply{
                orientation=android.widget.LinearLayout.VERTICAL
                val p=(16*resources.displayMetrics.density).toInt()
                setPadding(p,p,p,p)
            }
            val scroll=android.widget.ScrollView(this).apply{addView(panel)}
            val dialog=androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.sg_dialog_catalog_title).setView(scroll)
                .setNegativeButton(R.string.sg_dialog_close,null).create()
            val action:(Int)->Unit=action@{ index ->
            when(index-sources.size) {
                6 -> { if(live==null) live=EmscLive(this) { liveStatus=it }; live?.start(); return@action }
                7 -> { live?.stop(); return@action }
                8 -> { Toast.makeText(this,liveStatus ?: getString(R.string.sg_live_0),Toast.LENGTH_LONG).show(); return@action }
                0 -> { showCombined(button); return@action }
                1 -> { CatalogSync.enable(this); Toast.makeText(this,getString(R.string.sg_input_21),Toast.LENGTH_SHORT).show(); return@action }
                2 -> { CatalogSync.disable(this); Toast.makeText(this,getString(R.string.sg_input_22),Toast.LENGTH_SHORT).show(); return@action }
                3 -> { Thread { val report=runCatching { CatalogStore(applicationContext).use { it.statusReport()+"\nRapoarte locale (24 h): "+it.recent().size } }.getOrElse { getString(R.string.sg_feedback_17) }; runOnUiThread { if(!isDestroyed && !isFinishing) androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_11).setMessage(report.ifBlank { "Nicio sincronizare" }).setPositiveButton(R.string.sg_dialog_close,null).show() } }.start(); return@action }
                4 -> { Thread { val report=runCatching { CatalogStore(applicationContext).use { store -> store.recent().take(50).joinToString("\n\n") { e -> "${e.source} | ${java.time.Instant.ofEpochMilli(e.utcMillis)} | ${e.magnitude ?: getString(R.string.sg_feedback_16)} | ${e.place}" } } }.getOrElse { getString(R.string.sg_feedback_17) }; runOnUiThread { if(!isDestroyed && !isFinishing) androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_12).setMessage(report.ifBlank { getString(R.string.sg_feedback_18) }).setPositiveButton(R.string.sg_dialog_close,null).show() } }.start(); return@action }
            }; val source=sources[index]; val local=lastLocal
            button.isEnabled = false
            Thread {
                val result = runCatching { CatalogSync.fetch(applicationContext,source) }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    button.isEnabled = true
                    val message = result.fold({ events ->
                        if (events.isEmpty()) getString(R.string.sg_dynamic_13, source.name) else events.take(30).joinToString("\n\n") { e ->
                            "${java.time.Instant.ofEpochMilli(e.utcMillis)} | ${e.magnitudeType ?: getString(R.string.sg_feedback_19)} ${e.magnitude ?: getString(R.string.sg_feedback_16)} | ${e.place} | ${e.source}"
                        }
                    }, { "Catalog indisponibil: ${it.message ?: "eroare"}" })
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle(getString(R.string.sg_dynamic_14, source.name)).setMessage(message + result.getOrNull()?.let { events -> local?.let { l -> "\n\n" + getString(R.string.sg_dynamic_15) + "\n" + Correlation.candidates(l,events).take(10).joinToString("\n") { m -> "${m.event.id}: %.1f km, %.1f s".format(m.distanceKm,m.delaySeconds) }.ifEmpty{getString(R.string.sg_feedback_20)} } ?: "" } .orEmpty()).setPositiveButton(R.string.sg_dialog_close, null).show()
                }
            }.start()
            }
            fun section(title:Int){
                panel.addView(android.widget.TextView(this).apply{
                    text=getString(title);textSize=16f
                    setTextColor(androidx.core.content.ContextCompat.getColor(this@MainActivity,R.color.sg_cyan))
                    setPadding(0,16.dp(),0,8.dp())
                })
            }
            fun item(label:String,index:Int){
                panel.addView(MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply{
                    text=label;isAllCaps=false;minHeight=48.dp()
                    gravity=android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                    setOnClickListener{dialog.dismiss();action(index)}
                },android.widget.LinearLayout.LayoutParams(-1,-2))
            }
            item(getString(R.string.sg_menu_24),sources.size)
            item(getString(R.string.sg_menu_28),sources.size+4)
            if(modeSwitch.isChecked){
                section(R.string.sg_catalog)
                sources.forEachIndexed{i,source->item(source.name,i)}
                section(R.string.sg_menu_27)
                item(getString(R.string.sg_menu_27),sources.size+3)
                section(R.string.sg_menu_32)
                for(i in 6..8)item(getString(intArrayOf(R.string.sg_menu_30,R.string.sg_menu_31,R.string.sg_menu_32)[i-6]),sources.size+i)
            }
            item(getString(R.string.sg_menu_25),sources.size+1)
            item(getString(R.string.sg_menu_26),sources.size+2)
            dialog.show()
        }
        findViewById<MaterialButton>(R.id.btnExport).setOnClickListener {
            val file = java.io.File(filesDir,"events").listFiles()?.filter { it.extension == "csv" && !it.name.endsWith(".review.csv") && !it.name.endsWith(".phase-scores.csv") }?.maxByOrNull { it.lastModified() }
            if (file == null) Toast.makeText(this,getString(R.string.sg_input_23),Toast.LENGTH_SHORT).show()
            else {
                androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_13)
                    .setItems(arrayOf(getString(R.string.sg_menu_36), getString(R.string.sg_menu_37), getString(R.string.sg_menu_38), getString(R.string.sg_menu_39), getString(R.string.sg_menu_40))) { _, choice ->
                        when(choice) {
                            0 -> shareResearchFiles(listOf(file))
                            1 -> annotateRecording(file)
                            3 -> stationTask {
                                require(file.length() in 1L..20_000_000L)
                                val bytes=file.readBytes()
                                val metadata=RecordingCatalogEvidence.metadata(bytes.toString(Charsets.UTF_8)) ?: error(getString(R.string.sg_feedback_21))
                                val events=CatalogStore(applicationContext).use { it.around(metadata.utc) }
                                val report=RecordingCatalogEvidence.report(TrainingRecord.digest(bytes),metadata,events,System.currentTimeMillis())
                                val target=java.io.File(file.parentFile,file.name+".catalog.txt")
                                val tmp=java.io.File.createTempFile("evidence-", ".tmp",file.parentFile)
                                try { tmp.writeText(report); check(tmp.renameTo(target)) } finally { tmp.delete() }
                                report.take(4000)+"\n" + getString(R.string.sg_dynamic_16)
                            }
                            4 -> {
                                val evidence=java.io.File(file.parentFile,file.name+".catalog.txt")
                                if(evidence.isFile) shareResearchFiles(listOf(file,evidence))
                                else Toast.makeText(this,getString(R.string.sg_input_24),Toast.LENGTH_SHORT).show()
                            }
                            2 -> {
                                val annotation = java.io.File(file.parentFile, file.name + ".label.txt")
                                if (annotation.isFile) shareResearchFiles(listOf(file, annotation))
                                else Toast.makeText(this,getString(R.string.sg_input_25),Toast.LENGTH_SHORT).show()
                            }
                        }
                    }.show()
            }
        }
        tvMetrics = findViewById(R.id.tvMetrics)
        tvStatus = findViewById(R.id.tvStatus)
        tvAccel = findViewById(R.id.tvAccel)
        tvBaro = findViewById(R.id.tvBaro)
        tvLast = findViewById(R.id.tvLastEvent)
        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)

        btnStart.setOnClickListener {
            if (!hasPermissions()) {
                ActivityCompat.requestPermissions(this, requiredPerms.toTypedArray(), 1001)
            } else {
                startSeismo()
            }
        }
        btnStop.setOnClickListener { stopSeismo(); findViewById<android.widget.TextView>(R.id.bandPower).setText(R.string.sg_band_unavailable); findViewById<android.widget.TextView>(R.id.energyMetrics).text=""; spectralHistory.clear(); spectrum.update(null,Double.NaN); welchSpectrum.update(null,Double.NaN) }

        val filter = IntentFilter().apply {
            addAction(SeismoService.BROADCAST_ACCEL)
            addAction(SeismoService.BROADCAST_BARO)
            addAction(SeismoService.BROADCAST_QUAKE)
            addAction("research_regional_result")
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(receiver, filter)
        val onboarding=getSharedPreferences("onboarding",MODE_PRIVATE)
        fun showQuickStart(){
            val labels=intArrayOf(R.string.sg_catalog,R.string.sg_calibration,R.string.sg_model,R.string.btn_start)
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_interface_quick_start)
                .setItems(labels.map{getString(it)}.toTypedArray()){_,index->
                    onboarding.edit().putBoolean("seen",true).apply()
                    when(index){
                        0->nav.selectedItemId=R.id.navCatalog
                        1->{nav.selectedItemId=R.id.navSettings;findViewById<MaterialButton>(R.id.btnCalibration).performClick()}
                        2->{nav.selectedItemId=R.id.navSettings;findViewById<MaterialButton>(R.id.btnModel).performClick()}
                        3->{nav.selectedItemId=R.id.navMonitor;btnStart.performClick()}
                    }
                }.setNegativeButton(R.string.sg_dialog_close){_,_->onboarding.edit().putBoolean("seen",true).apply()}.show()
        }
        findViewById<android.widget.LinearLayout>(R.id.pageSettings).addView(MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply{
            setText(R.string.sg_interface_quick_start)
            isAllCaps=false
            setOnClickListener{showQuickStart()}
        },android.widget.LinearLayout.LayoutParams(-1,-2))
        if(savedInstanceState==null && !onboarding.getBoolean("seen",false)) showQuickStart()

    }

    private fun showCombined(button: android.view.View) {
        button.isEnabled=false
        Thread {
            val report=runCatching {
                CatalogStore(applicationContext).use { store ->
                    val status=CatalogClient.Source.values().map { source ->
                        runCatching { CatalogSync.fetch(applicationContext,source) }.fold({ "${source.name}: ${it.size} rapoarte" }, { "${source.name}: indisponibil" })
                    }
                    val groups=CatalogAssociation.groups(store.recent())
                    status.joinToString("\n")+"\n\n" + getString(R.string.sg_dynamic_17) + "\n"+groups.take(30).joinToString("\n\n") { g -> g.joinToString("\n") { e -> "${e.source}: ${java.time.Instant.ofEpochMilli(e.utcMillis)} | ${e.magnitude ?: getString(R.string.sg_feedback_16)} ${e.magnitudeType.orEmpty()} | ${e.place}" } }
                }
            }
            runOnUiThread {
                if(isDestroyed || isFinishing) return@runOnUiThread
                button.isEnabled=true
                androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.sg_advanced_14).setMessage(report.getOrElse { "Eroare cache: ${it.message}" }).setPositiveButton(R.string.sg_dialog_close,null).show()
            }
        }.start()
    }

    private fun hasPermissions(): Boolean {
        return requiredPerms.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun startSeismo() {
        val svc = Intent(this, SeismoService::class.java)
        svc.action = SeismoService.ACTION_START
        researchExtras?.let { svc.putExtras(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svc)
        } else {
            startService(svc)
        }
        tvStatus.text = getString(R.string.status_active)
        tvStatus.setBackgroundColor(resources.getColor(android.R.color.holo_green_light))
        Toast.makeText(this, getString(R.string.sg_input_26), Toast.LENGTH_LONG).show()
    }

    private fun stopSeismo() {
        val svc = Intent(this, SeismoService::class.java)
        stopService(svc)
        tvStatus.text = getString(R.string.status_inactive)
        tvStatus.setBackgroundColor(resources.getColor(android.R.color.darker_gray))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if(requestCode==1002){
            if(!isFinishing && !isDestroyed) openCalibration()
            return
        }
        if (requestCode == 1001 && grantResults.isNotEmpty() && hasPermissions()) {
            startSeismo()
        } else {
            Toast.makeText(this, getString(R.string.permission_needed), Toast.LENGTH_LONG).show()
        }
    }

    override fun onStop() {
        lanDiscovery?.stop()
        lanDiscovery=null
        live?.stop()
        super.onStop()
    }

    override fun onDestroy() {
        live?.close()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(receiver)
        super.onDestroy()
    }
}