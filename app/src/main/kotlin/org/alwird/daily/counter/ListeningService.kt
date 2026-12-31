package org.alwird.daily.counter

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRouting
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.alwird.daily.MainActivity
import org.alwird.daily.R
import org.alwird.daily.data.Settings
import org.alwird.daily.ui.digits
import org.alwird.daily.wird
import org.alwird.engine.DhikrListener
import org.alwird.engine.ListenerConfig
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Holds the microphone while a session is listening. It starts only from a tap in the app, always
 * shows a notification, releases the microphone when paused and stops when the session ends.
 */
class ListeningService : LifecycleService() {
    private var worker: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lowBattery = false

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val low = level <= 10 && !plugged
            if (low != lowBattery) { lowBattery = low; refresh() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(this, battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wird:listening")
        lifecycleScope.launch {
            var last: List<Any?>? = null
            wird.session.session.collect { s ->
                if (s == null || s.finished || s.mic == Mic.OFF || s.mic == Mic.FAILED) { shutDown(); return@collect }
                val key = listOf(s.current.dhikr.id, s.current.done, s.mic, s.message)
                if (key != last) { last = key; refresh() }
                when (s.mic) {
                    Mic.STARTING -> if (worker?.isActive != true) listen()
                    Mic.PAUSED -> stopWorker()
                    else -> Unit
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val controller = wird.session
        when (intent?.action) {
            ACTION_PAUSE -> controller.pause()
            ACTION_RESUME -> controller.resume()
            ACTION_END -> { controller.finish(); return START_NOT_STICKY }
            else -> if (!enterForeground()) return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private fun enterForeground(): Boolean {
        if (!granted()) {
            wird.session.setMic(Mic.FAILED, "لم يُمنح إذن الميكروفون.")
            stopSelf()
            return false
        }
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
            true
        } catch (e: RuntimeException) {
            // SecurityException or ForegroundServiceStartNotAllowedException: the system refused.
            wird.session.setMic(Mic.FAILED, "منع النظام تشغيل الميكروفون الآن. افتح التطبيق وحاول مجدداً.")
            stopSelf()
            false
        }
    }

    private fun granted() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("WakelockTimeout", "MissingPermission")
    private fun listen() {
        worker = lifecycleScope.launch(Dispatchers.Default) {
            val controller = wird.session
            wakeLock?.let { if (!it.isHeld) it.acquire() }
            var record: AudioRecord? = null
            var routing: AudioRouting.OnRoutingChangedListener? = null
            val audio = getSystemService(AudioManager::class.java)
            var devicesChanged = false
            val devices = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { devicesChanged = true }
                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { devicesChanged = true }
            }
            val main = Handler(Looper.getMainLooper())
            try {
                val model = try { wird.model.get() } catch (e: Exception) {
                    controller.setMic(Mic.FAILED, "تعذر تحميل محرك الصوت. يمكنك المتابعة بالعدّ اليدوي.")
                    return@launch
                }
                audio.registerAudioDeviceCallback(devices, main)
                var config: Pair<Long, ListenerConfig>? = null
                var listener: DhikrListener? = null
                val pcm = ShortArray(CHUNK)
                val samples = FloatArray(CHUNK)
                var failures = 0
                while (isActive) {
                    if (!granted()) { controller.setMic(Mic.FAILED, "أُلغي إذن الميكروفون. تقدّمك محفوظ."); break }
                    val inCall = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION || audio.mode == AudioManager.MODE_RINGTONE
                    if (inCall) {
                        record?.release(); record = null
                        if (controller.session.value?.mic != Mic.INTERRUPTED) controller.setMic(Mic.INTERRUPTED, "توقف الاستماع أثناء المكالمة وسيعود بعدها.")
                        delay(700); continue
                    }
                    if (devicesChanged) { devicesChanged = false; record?.release(); record = null; delay(350) }
                    val mic = record ?: open()?.also { r ->
                        record = r
                        routing = AudioRouting.OnRoutingChangedListener { controller.setSource(name(it.routedDevice)) }
                        r.addOnRoutingChangedListener(routing, main)
                    }
                    if (mic == null) {
                        if (++failures > 3) controller.setMic(Mic.INTERRUPTED, "الميكروفون مشغول أو غير متصل. سيعود الاستماع تلقائياً.")
                        delay(900); continue
                    }
                    val n = mic.read(pcm, 0, CHUNK)
                    if (n <= 0) { mic.release(); record = null; failures++; delay(300); continue }
                    failures = 0
                    val silenced = Build.VERSION.SDK_INT >= 29 && mic.activeRecordingConfiguration?.isClientSilenced == true
                    val now = controller.session.value ?: break
                    if (silenced) {
                        if (now.mic != Mic.INTERRUPTED) controller.setMic(Mic.INTERRUPTED, "تطبيق آخر يستخدم الميكروفون الآن.")
                        continue
                    }
                    if (now.mic == Mic.PAUSED || now.mic == Mic.OFF || now.finished) break
                    if (now.mic != Mic.LISTENING) controller.setMic(Mic.LISTENING, source = name(mic.routedDevice))

                    var energy = 0.0
                    for (i in 0 until n) { samples[i] = pcm[i] / 32768f; energy += samples[i] * samples[i] }
                    controller.level.value = ((20 * log10(sqrt(energy / n) + 1e-6) + 60) / 50).toFloat().coerceIn(0f, 1f)

                    val wanted = controller.listenerConfig() ?: break
                    if (wanted != config) {
                        config?.let { (id, _) -> listener?.finish()?.size?.let { if (it > 0) controller.add(it, voice = true, expected = id) } }
                        config = wanted
                        listener = DhikrListener(model, wanted.second)
                    }
                    val hits = listener!!.accept(samples, n)
                    val soon = listener.tentative
                    if (hits.isNotEmpty()) controller.add(hits.size, voice = true, expected = wanted.first, tentative = soon)
                    else if (soon != now.tentative) controller.setTentative(soon)
                }
                // Paused or ended: count what was already said before the microphone closed.
                config?.let { (id, _) -> listener?.finish()?.size?.let { if (it > 0) controller.add(it, voice = true, expected = id) } }
            } finally {
                routing?.let { record?.removeOnRoutingChangedListener(it) }
                record?.release()
                audio.unregisterAudioDeviceCallback(devices)
                wakeLock?.let { if (it.isHeld) it.release() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun open(): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return null
        for (source in intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) {
            val r = try {
                // Four seconds of room, so a slow moment never drops speech.
                AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, RATE * 2 * 4))
            } catch (e: IllegalArgumentException) { continue }
            if (r.state == AudioRecord.STATE_INITIALIZED) {
                preferredInput()?.let { r.preferredDevice = it }
                r.startRecording()
                if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) return r
            }
            r.release()
        }
        return null
    }

    /** A plugged-in or paired microphone is preferred over the built-in one. */
    private fun preferredInput(): AudioDeviceInfo? {
        val inputs = getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_INPUTS)
        val order = intArrayOf(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_WIRED_HEADSET, TYPE_BLE_HEADSET)
        return order.toList().firstNotNullOfOrNull { type -> inputs.firstOrNull { it.type == type } }
    }

    private fun name(d: AudioDeviceInfo?): String = when (d?.type) {
        null, AudioDeviceInfo.TYPE_BUILTIN_MIC -> "ميكروفون الهاتف"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "سماعة سلكية"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "ميكروفون USB"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO, TYPE_BLE_HEADSET -> "سماعة بلوتوث"
        else -> d.productName?.toString() ?: "ميكروفون خارجي"
    }

    private fun stopWorker() { worker = null }

    private fun shutDown() {
        worker = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterReceiver(battery)
        wakeLock?.let { if (it.isHeld) it.release() }
        val s = wird.session.session.value
        if (s != null && !s.finished && s.mic != Mic.OFF && s.mic != Mic.FAILED) wird.session.setMic(Mic.FAILED, "أوقف النظام الاستماع. تقدّمك محفوظ.")
        super.onDestroy()
    }

    private fun refresh() {
        val s = wird.session.session.value ?: return
        if (s.finished || s.mic == Mic.OFF || s.mic == Mic.FAILED) return
        getSystemService(android.app.NotificationManager::class.java).notify(NOTIFICATION, notification())
    }

    private fun notification(): Notification {
        val s = wird.session.session.value
        val set: Settings = wird.settings.value
        fun action(name: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, ListeningService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            this, 9, Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN, "counter").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, Alerts.CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setColor(getColor(R.color.emerald)).setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (s == null) return b.setContentTitle(getString(R.string.app_name)).build()
        val c = s.current
        val percent = (s.fraction * 100).toInt()
        val status = when {
            s.message != null -> s.message
            lowBattery -> "البطارية منخفضة، تقدّمك محفوظ أولاً بأول"
            s.mic == Mic.PAUSED -> "متوقف مؤقتاً"
            else -> "يستمع الآن"
        }
        b.setContentTitle(c.dhikr.text)
            .setContentText("${digits(c.done, set)} من ${digits(c.target, set)}، المتبقي ${digits(s.remaining, set)} (${digits(percent, set)}٪)")
            .setSubText(status)
            .setProgress(100, percent, false)
        if (s.mic == Mic.PAUSED) b.addAction(0, "استئناف", action(ACTION_RESUME, 1)) else b.addAction(0, "إيقاف مؤقت", action(ACTION_PAUSE, 2))
        b.addAction(0, "إنهاء الجلسة", action(ACTION_END, 3))
        return b.build()
    }

    companion object {
        const val ACTION_PAUSE = "pause"
        const val ACTION_RESUME = "resume"
        const val ACTION_END = "end"
        private const val NOTIFICATION = 7
        private const val RATE = 16000
        private const val CHUNK = 1600
        private const val TYPE_BLE_HEADSET = 26
    }
}
