package com.seismoguard.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager

class SeismoService : Service(), SensorEventListener {

    companion object {
        const val ACTION_START = "START"
        const val ACTION_STOP = "STOP"
        const val ACTION_CAPTURE_COMPARISON = "CAPTURE_COMPARISON"
        const val BROADCAST_ACCEL = "accel_update"
        const val BROADCAST_BARO = "baro_update"
        const val BROADCAST_QUAKE = "quake_detected"
        const val CHANNEL_ID = "seismoguard_channel"
    }

    private lateinit var sensorManager: SensorManager
    private var accelSensor: Sensor? = null
    private var pressureSensor: Sensor? = null
    private lateinit var detector: SeismoDetector
    private lateinit var baroFilter: BarometerFilter
    private lateinit var locationSync: LocationTimeSync
    @Volatile private var running = false
    private var researchMonitor:ResearchMonitor? = null
    private var researchConfig:ResearchServiceConfig? = null
    private var researchTrust:TrustedStations? = null
    private fun startResearch(intent:Intent?) {
        val cfg=ResearchServiceConfig.read(intent) ?: return
        runCatching {
            val trust=TrustedStations(this)
            researchTrust=trust
            val detector=RegionalOnset(cfg.bounds,15000,4,cfg.model.pKmS, cfg.model.onsetSigmaSeconds)
            val pipeline=RegionalResearchPipeline(detector,cfg.model,60000)
            val session=ResearchRelaySession(ResearchRelayClient(cfg.endpoint,cfg.token),trust,pipeline)
            researchMonitor=ResearchMonitor(session,cfg.latitude,cfg.longitude,{ result ->
                LocalBroadcastManager.getInstance(this).sendBroadcast(Intent("research_regional_result")
                    .putExtra("station_count",result.candidate.stations.size)
                    .putExtra("experimental",true)
                    .putExtra("remaining_seconds",result.estimate?.remainingSeconds ?: Double.NaN))
            },{ android.util.Log.w("SeismoResearch","Research exchange failed") },cfg.calibrationExpiresUtcMs)
            researchConfig=cfg
        }.onFailure { researchTrust?.close();researchTrust=null }
    }
    private fun offerResearch(nanos:Long,ratio:Double) {
        val cfg=researchConfig ?: return
        if(System.currentTimeMillis()>=cfg.calibrationExpiresUtcMs)return
        val estimate=locationSync.gnssTiming()?.estimate(nanos) ?: return
        val loc=locationSync.getCurrentLocation(30_000_000_000L) ?: return
        if(!loc.hasAccuracy() || !loc.accuracy.isFinite() || loc.accuracy<=0f || loc.accuracy>50f || SystemClock.elapsedRealtimeNanos()-loc.elapsedRealtimeNanos !in 0L..30_000_000_000L)return
        runCatching {
            researchMonitor?.offer(SignedResearchOnset.Observation(
                CollectiveGeometry.Station(StationIdentity.id(),loc.latitude,loc.longitude,
                    estimate.utcMs.toLong(),cfg.clockUncertaintyMs),ratio))
        }
    }
    private var comparisonCapture: ComparisonCapture? = null
    private var comparisonStartNs = 0L
    private var comparisonOrientation = CaptureOrientation()
    private fun clockRead():ClockAnchor {
        val a=SystemClock.elapsedRealtimeNanos()
        val utc=System.currentTimeMillis()
        val b=SystemClock.elapsedRealtimeNanos()
        return ClockAnchor(a+(b-a)/2,utc,b-a)
    }
    private var calibrationProfile: CalibrationProfile.Profile? = null
    private var lastSample = -1L
    private val streamingOnset = StreamingEnergyOnset()
    private val livePhaseWindow=LivePhaseWindow()
    private val phaseExecutor=java.util.concurrent.Executors.newSingleThreadExecutor()
    private val phaseBusy=java.util.concurrent.atomic.AtomicBoolean(false)
    private var liveDeclination:Double?=null
    private var liveDeclinationAt=-1L
    private fun livePhase(sample:MotionSample?) {
        val blocked=when {
            !NeuralPicker.installed(this) -> "MODEL_MISSING"
            calibrationProfile==null -> "CALIBRATION_REQUIRED"
            sample==null -> "SENSOR_CONTEXT_REQUIRED"
            !detector.isStationary() -> "KEEP_STATIONARY"
            else -> null
        }
        if(blocked!=null){NeuralPicker.liveStatus=blocked;livePhaseWindow.reset();return}
        if(sample==null)return
        val now=SystemClock.elapsedRealtime()
        if(liveDeclinationAt<0 || now-liveDeclinationAt>=if(liveDeclination==null) 5000L else 60000L){
            val loc=locationSync.getCurrentLocation(60_000_000_000L, requireAltitude=true)
            val previousDeclination=liveDeclination
            liveDeclination=loc?.takeIf { now-it.elapsedRealtimeNanos/1_000_000L in 0L..60000L && it.hasAltitude() && it.altitude.isFinite() && it.latitude.isFinite() && it.longitude.isFinite() }?.let {
                android.hardware.GeomagneticField(it.latitude.toFloat(),it.longitude.toFloat(),it.altitude.toFloat(),System.currentTimeMillis()).declination.toDouble()
            }
            liveDeclinationAt=now
            if(previousDeclination==null || liveDeclination==null || kotlin.math.abs(previousDeclination-liveDeclination!!)>0.1) livePhaseWindow.reset()
        }
        val d=liveDeclination?.let { Math.toRadians(it) } ?: run { livePhaseWindow.reset();NeuralPicker.liveStatus="LOCATION_REQUIRED";return }
        val corrected=MotionSample(sample.nanos,sample.x,
            (sample.y*kotlin.math.cos(d)-sample.z*kotlin.math.sin(d)).toFloat(),
            (sample.z*kotlin.math.cos(d)+sample.y*kotlin.math.sin(d)).toFloat())
        val snapshot=livePhaseWindow.append(corrected) ?: run { if(!phaseBusy.get()) NeuralPicker.liveStatus="COLLECTING";return }
        if(!phaseBusy.compareAndSet(false,true))return
        NeuralPicker.liveStatus="PROCESSING"
        try {
            phaseExecutor.execute {
                try {
                    val started=SystemClock.elapsedRealtimeNanos()
                    val window=LivePhaseWindow.prepare(snapshot)
                    if(window!=null && NeuralPicker.installed(this)){
                        val scores=NeuralPicker.infer(this,window)
                        val finished=SystemClock.elapsedRealtimeNanos()
                        if(running) NeuralPicker.liveStatus=if(scores!=null) "ANALYZED" else "MODEL_MISSING"
                        scores?.forEach { score ->
                            android.util.Log.i("SeismoPhase","UNVALIDATED_MODEL_SCORE phase=${score.phase} score=${score.score} elapsed_ns=${score.elapsedNs} inference_ms=${(finished-started)/1e6} observation_age_ms=${(finished-score.elapsedNs)/1e6}")
                        }
                    } else if(running) NeuralPicker.liveStatus="WINDOW_REJECTED"
                } catch(e:Exception){if(running) NeuralPicker.liveStatus="INFERENCE_ERROR";android.util.Log.w("SeismoPhase","Inference unavailable")}
                catch(e:LinkageError){if(running) NeuralPicker.liveStatus="RUNTIME_ERROR";android.util.Log.w("SeismoPhase","Runtime unavailable")}
                finally{phaseBusy.set(false);if(!running) NeuralPicker.liveStatus="STOPPED"}
            }
        } catch(e:java.util.concurrent.RejectedExecutionException){phaseBusy.set(false)}
    }
    private val liveGyro = java.util.ArrayDeque<MotionSample>()
    private var lastUi = -1L
    private var lastNotification = -1L
    private var lastBaroUi = -1L
    private val waveform = Waveform(4000)
    private val context = SensorContext()
    private val compensatedRows = java.util.TreeMap<Long, MotionSample>()
    private var recordingDeclination: Double? = null
    private data class ContextRow(val rotation:SensorContext.Reading?,val gyro:SensorContext.Reading?,val gravity:SensorContext.Reading?,val linear:MotionSample?){
        private fun fields(r:SensorContext.Reading?,count:Int):String =
            if(r==null || r.values.size!=count) ",".repeat(count) else r.nanos.toString()+","+r.values.joinToString(",")
        fun csv()=fields(rotation,9)+","+fields(gyro,3)+","+fields(gravity,3)+","+(linear?.let{"${it.x},${it.y},${it.z}"} ?: ",,")
    }
    private val contextRows = java.util.TreeMap<Long, ContextRow>()
    private val recorder = EventRecorder()
    private var recordingEvent: EarthquakeEvent? = null
    private var recordingTiming: StationTiming? = null
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        baroFilter = BarometerFilter()
        locationSync = LocationTimeSync(this)
        detector = SeismoDetector { peakAccel, timestamp ->
            handleQuakeDetected(peakAccel, timestamp)
        }
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CAPTURE_COMPARISON -> {
                if(running && comparisonCapture==null){
                    val anchor=clockRead()
                    comparisonStartNs=anchor.elapsedNs
                    ComparisonWindowStore.clear()
                    comparisonOrientation=CaptureOrientation()
                    comparisonCapture=ComparisonCapture(anchor,15000)
                }
                if(!running)stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        // Porneste foreground cu notificare
        if (running) return START_NOT_STICKY
        val notif = buildNotification(getString(R.string.sg_service_0))
        startForeground(1, notif)

        val prefs = getSharedPreferences("instrument_calibration", Context.MODE_PRIVATE)
        calibrationProfile = runCatching { CalibrationProfile.parse(prefs.getString("bias",null),prefs.getString("gain",null),prefs.getString("gravity",null),prefs.getString("residual",null),prefs.getLong("utc",0),prefs.getInt("samples",0)) }.getOrNull()
        val sensor = accelSensor
        if (sensor == null || !sensorManager.registerListener(this, sensor, 10000, 0)) {
            LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(BROADCAST_ACCEL).putExtra("error", getString(R.string.sg_live_10)))
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY
        }
        running = true
        startResearch(intent)
        listOf(Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GRAVITY).forEach { type ->
            sensorManager.getDefaultSensor(type)?.let { sensorManager.registerListener(this, it, 10000, 0) }
        }
        pressureSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        return START_NOT_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!running) return
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE || event.values.size < 3 || event.values.any { !it.isFinite() }) {
                    context.invalidate("rotation"); return
                }
                val matrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(matrix,event.values)
                context.update("rotation",event.timestamp,matrix)
            }
            Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GRAVITY -> {
                val kind = if(event.sensor.type == Sensor.TYPE_GYROSCOPE) "gyro" else "gravity"
                if(event.values.size < 3 || event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) context.invalidate(kind)
                else context.update(kind,event.timestamp,event.values.copyOf(3))
                if (kind == "gyro") {
                    if (event.values.size < 3 || event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                        event.timestamp < 0 || event.values.take(3).any { !it.isFinite() }) liveGyro.clear()
                    else {
                        if (liveGyro.isNotEmpty() && event.timestamp <= liveGyro.peekLast().nanos) liveGyro.clear()
                        liveGyro.addLast(MotionSample(event.timestamp,event.values[0],event.values[1],event.values[2]))
                        while (liveGyro.size > 2000 || (liveGyro.isNotEmpty() && event.timestamp-liveGyro.peekFirst().nanos > 1_000_000_000L)) liveGyro.removeFirst()
                    }
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size < 3) return
                val sample = MotionSample(event.timestamp,event.values[0],event.values[1],event.values[2])
                if (sample.nanos < 0 || !sample.x.isFinite() || !sample.y.isFinite() || !sample.z.isFinite() || sample.nanos <= lastSample) return
                if (lastSample >= 0 && sample.nanos-lastSample > 500_000_000L) {
                    recorder.finish()?.let { saveRecording(it) }; waveform.clear()
                    compensatedRows.clear(); contextRows.clear()
                }
                lastSample = sample.nanos
                // Experimental telemetry only: an energy onset is not a confirmed P phase.
                streamingOnset.accept(sample)?.let { pick ->
                    val liveWindow = (waveform.snapshot().takeLast(2000) + sample).filter { it.nanos <= pick.nanos && pick.nanos-it.nanos <= 500_000_000L }
                    val evidence = LiveOnsetEvidence.assess(pick, liveWindow)
                    if(evidence!=null && detector.isStationary()) offerResearch(pick.nanos,pick.ratio)
                    val gyroWindow = liveGyro.filter { it.nanos >= (liveWindow.firstOrNull()?.nanos ?: pick.nanos) && it.nanos <= pick.nanos }
                    val motion = MotionDiagnostics.assess(liveWindow, gyroWindow)
                    android.util.Log.i("SeismoGuardOnset", "MOTION_CONTEXT gyro_count=${gyroWindow.size} gyro_rms=${motion?.gyroRms} gyro_peak=${motion?.gyroPeak}")
                    android.util.Log.i("SeismoGuardOnset", "UNREVIEWED_ENERGY_ONSET elapsed_ns=${pick.nanos} ratio=${pick.ratio} rectilinearity=${evidence?.rectilinearity} variance=${evidence?.variance} hz=${evidence?.sampleRateHz} gap_ms=${evidence?.largestGapMs} samples=${evidence?.sampleCount}")
                }
                val compensated = LinearMotion.compensate(sample,context.at("gravity",sample.nanos),context.at("rotation",sample.nanos),calibrationProfile?.calibration)
                livePhase(compensated)
                if (compensated != null) compensatedRows[sample.nanos] = compensated
                while(compensatedRows.size > 20000) compensatedRows.pollFirstEntry()
                contextRows[sample.nanos] = ContextRow(context.at("rotation",sample.nanos),context.at("gyro",sample.nanos),context.at("gravity",sample.nanos),compensated)
                while(contextRows.size > 20000) contextRows.pollFirstEntry()
                comparisonCapture?.let { capture ->
                    if(sample.nanos>=comparisonStartNs){
                        if(!comparisonOrientation.accept(context.at("rotation",sample.nanos)?.values,context.at("gyro",sample.nanos)?.values) || !capture.append(sample)){
                            comparisonCapture=null
                            ComparisonWindowStore.clear()
                        } else if(sample.nanos-comparisonStartNs>=20_000_000_000L){
                            comparisonCapture=null
                            runCatching{capture.finish(clockRead())}.onSuccess{w->
                                val rotation=comparisonOrientation.snapshot()
                                val profile=calibrationProfile
                                ComparisonWindowStore.publish(w.copy(rotation=rotation,calibration=profile?.calibration?.let{GeographicMotion.Calibration(it.bias.copyOf(),it.gain.copyOf())}))
                            }
                        }
                    }
                }
                waveform.add(sample)
                recorder.add(sample)?.let { saveRecording(it) }
                val linear = detector.onAccelerometer(event.values[0], event.values[1], event.values[2], event.timestamp)
                if (!linear.isFinite() || (lastUi >= 0 && event.timestamp-lastUi < 1_000_000_000L)) return
                lastUi=event.timestamp
                val intent = Intent(BROADCAST_ACCEL)
                intent.putExtra("accel", linear)
                val uiSamples=waveform.snapshot().takeLast(250)
                intent.putExtra("waveform",FloatArray(uiSamples.size*3).also { values -> uiSamples.forEachIndexed { i,s -> values[i*3]=s.x; values[i*3+1]=s.y; values[i*3+2]=s.z } })
                intent.putExtra("waveformNanos",LongArray(uiSamples.size) { uiSamples[it].nanos })
                intent.putExtra("psdTime",event.timestamp)
                detector.analysis.metrics()?.let { m ->
                    intent.putExtra("hz", m.hz)
                    intent.putExtra("rms", m.rms)
                    m.spectrum?.let { s -> intent.putExtra("psd",s.density.toDoubleArray()); intent.putExtra("psdBinHz",s.binHz) }
                    m.welch?.let { s -> intent.putExtra("welchPsd",s.density.toDoubleArray()); intent.putExtra("welchBinHz",s.binHz); intent.putExtra("welchSegments",m.welchSegments) }
                    m.ratio?.let { intent.putExtra("ratio", it) }
                    m.dominantHz?.let { intent.putExtra("dominant", it) }
                    m.noiseRms?.let { intent.putExtra("baselineRms",it) }
                    m.energyContrastDb?.let { intent.putExtra("energyContrastDb",it) }
                }
                intent.putExtra("stationary", detector.getStationarySec())
                intent.putExtra("isStationary", detector.isStationary())
                LocalBroadcastManager.getInstance(this).sendBroadcast(intent)

                // Notification cadence is independent of acquisition and event alerts.
                if(lastNotification >= 0 && event.timestamp-lastNotification < 10_000_000_000L) return
                lastNotification=event.timestamp
                val notif = buildNotification(getString(R.string.sg_service_12, linear, detector.getStationarySec(), (if (baroFilter.baseline == null) getString(R.string.sg_live_9) else baroFilter.getStatusString())))
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(1, notif)
            }
            Sensor.TYPE_PRESSURE -> {
                if (event.values.isEmpty() || !event.values[0].isFinite() || event.values[0] <= 0) return
                baroFilter.onPressureChanged(event.values[0])
                if(lastBaroUi >= 0 && event.timestamp-lastBaroUi < 1_000_000_000L) return
                lastBaroUi=event.timestamp
                val intent = Intent(BROADCAST_BARO)
                intent.putExtra("baro", (if (baroFilter.baseline == null) getString(R.string.sg_live_9) else baroFilter.getStatusString()))
                intent.putExtra("delta", baroFilter.lastDelta)
                LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
            }
        }
    }

    private fun handleQuakeDetected(peakAccel: Float, timestamp: Long) {
        val loc = locationSync.getCurrentLocation()
        val anchor = locationSync.anchor()
        val utc = anchor.estimate(timestamp) ?: return
        val event = EarthquakeEvent(timestamp, utc, loc?.latitude, loc?.longitude, loc?.accuracy, peakAccel, baroFilter.baseline?.let { baroFilter.lastDelta })
        if (!recorder.start(timestamp, waveform.snapshot())) return
        recordingEvent = event
        recordingDeclination = loc?.takeIf { it.hasAltitude() && it.altitude.isFinite() }?.let {
            android.hardware.GeomagneticField(it.latitude.toFloat(),it.longitude.toFloat(),it.altitude.toFloat(),utc).declination.toDouble()
        }
        recordingTiming = locationSync.gnssTiming()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(2, buildAlertNotification(event))
        val intent = Intent(BROADCAST_QUAKE).putExtra("peak", peakAccel)
            .putExtra("utc", event.approximateUtcMillis)
        if (loc != null) intent.putExtra("lat",loc.latitude).putExtra("lon",loc.longitude).putExtra("location", "%.5f, %.5f (±%.0f m)".format(loc.latitude, loc.longitude, loc.accuracy))
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    private fun saveRecording(recording: EventRecorder.Recording) {
        val event = recordingEvent ?: return
        recordingEvent = null
        val sensorRows = recording.samples.associate { it.nanos to contextRows[it.nanos] }
        val oriented = recording.samples.mapNotNull { compensatedRows[it.nanos] }
        val profile = calibrationProfile
        val declination = recordingDeclination
        recordingDeclination = null
        val timing = recordingTiming
        recordingTiming = null
        io.execute {
            try {
        val quality = RecordingQuality.assess(recording)
        val gyro = recording.samples.mapNotNull { sample ->
            val reading = sensorRows[sample.nanos]?.gyro ?: return@mapNotNull null
            if(reading.values.size!=3)return@mapNotNull null
            MotionSample(sample.nanos,reading.values[0],reading.values[1],reading.values[2])
        }
        val diagnostics = MotionDiagnostics.assess(recording.samples,gyro)
        val features = VibrationFeatures.assess(recording.samples)
        val polarization = Polarization.assess(recording.samples)
        val picks = PhaseCandidates.detect(recording.samples)
        val picksByTime = picks.groupBy { it.nanos }.mapValues { it.value.first() }
        val refined = picks.mapNotNull { OnsetRefinement.refine(recording.samples, it.nanos) }.associateBy { it.nanos }
        val csv = buildString {
            append("sensor_elapsed_ns,raw_x_m_s2,raw_y_m_s2,raw_z_m_s2,trigger_elapsed_ns,trigger_approx_utc_ms,window_complete,station_lat,station_lon,station_accuracy_m,sample_rate_hz,max_gap_ms,jitter_ms,pre_s,post_s,device_rectilinearity,device_axis_x,device_axis_y,device_axis_z,energy_onset_ratio,gnss_location_utc_estimate_ms,gnss_elapsed_uncertainty_component_ms,gnss_anchor_age_s,experimental_refined_onset_variance_ratio,experimental_refined_onset_gain,rotation_elapsed_ns,r00,r01,r02,r10,r11,r12,r20,r21,r22,gyro_elapsed_ns,gyro_x_rad_s,gyro_y_rad_s,gyro_z_rad_s,gravity_elapsed_ns,gravity_x_m_s2,gravity_y_m_s2,gravity_z_m_s2,linear_up_m_s2,linear_magnetic_north_m_s2,linear_magnetic_east_m_s2\n")
            recording.samples.forEach { val estimate=timing?.estimate(it.nanos); append("${it.nanos},${it.x},${it.y},${it.z},${recording.trigger},${event.approximateUtcMillis},${recording.complete},${event.latitude ?: ""},${event.longitude ?: ""},${event.locationAccuracyMeters ?: ""},${quality.hz ?: ""},${quality.largestGapMs ?: ""},${quality.jitterMs ?: ""},${quality.preSeconds},${quality.postSeconds},${polarization?.rectilinearity ?: ""},${polarization?.axisX ?: ""},${polarization?.axisY ?: ""},${polarization?.axisZ ?: ""},${picksByTime[it.nanos]?.ratio ?: ""},${estimate?.utcMs ?: ""},${estimate?.reportedComponentMs ?: ""},${estimate?.anchorAgeSeconds ?: ""},${refined[it.nanos]?.varianceRatio ?: ""},${refined[it.nanos]?.improvement ?: ""},${sensorRows[it.nanos]?.csv() ?: ",".repeat(20)}\n") }
        }
                val dir = java.io.File(filesDir,"events").apply { mkdirs() }
                val file = java.io.File(dir,"${event.approximateUtcMillis}_${if (recording.complete) "window" else "partial"}_${java.util.UUID.randomUUID()}.csv")
                val tmp = java.io.File(dir,file.name+".tmp")
                java.io.FileOutputStream(tmp).use { out -> out.write(csv.toByteArray(Charsets.UTF_8)); out.fd.sync() }
                check(tmp.renameTo(file))
                // Local review queue: measured energy onsets are never P_REVIEWED.
                val reviewFile = java.io.File(dir,file.name+".review.csv")
                val reviewTmp = java.io.File(dir,reviewFile.name+".tmp")
                val reviewCsv = buildString {
                    append("candidate_elapsed_ns,energy_ratio,gnss_estimated_utc_ms,gnss_reported_component_ms,gnss_anchor_age_s,window_complete,sample_rate_hz,max_gap_ms,station_lat,station_lon,station_accuracy_m,status\n")
                    for (candidate in picks) {
                        val estimate=timing?.estimate(candidate.nanos)
                        append("${candidate.nanos},${candidate.ratio},${estimate?.utcMs ?: ""},${estimate?.reportedComponentMs ?: ""},${estimate?.anchorAgeSeconds ?: ""},${recording.complete},${quality.hz ?: ""},${quality.largestGapMs ?: ""},${event.latitude ?: ""},${event.longitude ?: ""},${event.locationAccuracyMeters ?: ""},UNREVIEWED_ENERGY_ONSET\n")
                    }
                }
                java.io.FileOutputStream(reviewTmp).use { out -> out.write(reviewCsv.toByteArray(Charsets.UTF_8)); out.fd.sync() }
                check(reviewTmp.renameTo(reviewFile))
                var phaseScores:List<NeuralPicker.PhaseScore>? = null
                val report = if (!NeuralPicker.installed(this)) getString(R.string.sg_live_11)
                    else if (!recording.complete || declination == null || profile == null) getString(R.string.sg_service_1)
                    else try {
                        val window = NeuralWindow.prepare(oriented,recording.trigger,declination)
                        if(window == null) getString(R.string.sg_live_12) else {
                            phaseScores=NeuralPicker.infer(this,window)
                            phaseScores?.joinToString("\n") { getString(R.string.sg_engine_2,it.phase,it.score.toString(),it.elapsedNs.toString()) } ?: getString(R.string.sg_live_11)
                        }
                    } catch(e: Exception) { getString(R.string.sg_service_2, e.javaClass.simpleName) }
                    catch(e: LinkageError) { getString(R.string.sg_live_13) }
                java.io.File(dir,file.name+".features.txt").writeText(features?.let { "Descriptive demeaned raw acceleration; not a classifier\nduration_s=${it.durationSeconds}\nnorm_iqr_m_s2=${it.normIqr}\nmax_zero_crossings_per_s=${it.maxCrossingsPerSecond}\nintegrated_norm_m_s=${it.integratedNorm}\nmax_gap_s=${it.maxGapSeconds}" } ?: "Invalid data")
                val diagnosticsFile = java.io.File(dir,file.name+".motion.txt")
                diagnosticsFile.writeText("Diagnostic descriptiv; nu clasifică sursa vibrației.\n" +
                    (diagnostics?.let { "AC RMS m/s²=${it.rms}\nAC peak m/s²=${it.peak}\nGyro coverage=${it.gyroCoverage}\nGyro RMS rad/s=${it.gyroRms ?: "indisponibil"}\nGyro peak rad/s=${it.gyroPeak ?: "indisponibil"}" } ?: "Date invalide"))
                java.io.File(dir,file.name+".calibration.txt").writeText(profile?.let { "utc=${it.utc}\nbias=${it.calibration.bias.joinToString(",")}\ngain=${it.calibration.gain.joinToString(",")}\nresidual=${it.residual}\nMethod: differential gain on Android gravity subtraction; experimental" } ?: "No measured calibration profile")
                phaseScores?.let { scores ->
                    val phaseFile=java.io.File(dir,file.name+".phase-scores.csv")
                    val tmp=java.io.File(dir,phaseFile.name+".tmp")
                    try {
                        val csvScores=buildString {
                            append("phase_candidate,model_score,sensor_elapsed_ns,status\n")
                            scores.forEach { append("${it.phase},${it.score},${it.elapsedNs},UNVALIDATED_MODEL_SCORE\n") }
                        }
                        java.io.FileOutputStream(tmp).use { out->out.write(csvScores.toByteArray(Charsets.UTF_8));out.fd.sync() }
                        check(tmp.renameTo(phaseFile))
                    } finally { tmp.delete() }
                }
                val reportFile = java.io.File(dir,file.name+".neural.txt")
                reportFile.writeText("Analiză experimentală; nu este alertă seismică.\nProfil: ${profile?.utc ?: "absent"}; corecție diferențială a sensibilității.\n$report")
                LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(BROADCAST_ACCEL).putExtra("neural",report))
            } catch (e: Exception) {
                android.util.Log.e("SeismoGuard","Salvare eșuată",e)
                LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(BROADCAST_ACCEL).putExtra("error",getString(R.string.sg_service_3)))
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notif_title), NotificationManager.IMPORTANCE_LOW)
            channel.description = getString(R.string.status_active)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)

            val alertChannel = NotificationChannel("vibration_candidate", getString(R.string.sg_service_4), NotificationManager.IMPORTANCE_DEFAULT)
            alertChannel.enableVibration(false)
            nm.createNotificationChannel(alertChannel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text, text))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    private fun buildAlertNotification(event: EarthquakeEvent): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "vibration_candidate")
            .setContentTitle(getString(R.string.alert_title))
            .setContentText(getString(R.string.alert_text, "%.2f m/s²".format(event.peakAccel)))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running=false
        NeuralPicker.liveStatus="STOPPED"
        livePhaseWindow.reset()
        phaseExecutor.execute { runCatching { NeuralPicker.release() } }
        phaseExecutor.shutdown()
        researchMonitor?.close(); researchMonitor=null
        researchConfig=null
        researchTrust?.close();researchTrust=null
        running = false
        streamingOnset.reset()
        liveGyro.clear()
        comparisonCapture=null
        ComparisonWindowStore.clear()
        sensorManager.unregisterListener(this)
        recorder.finish()?.let { saveRecording(it) }
        io.shutdown()
        super.onDestroy()
    }
}