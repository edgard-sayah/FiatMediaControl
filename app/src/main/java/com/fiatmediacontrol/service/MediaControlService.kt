package com.fiatmediacontrol.service

import android.app.*
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import com.fiatmediacontrol.R
import com.fiatmediacontrol.bluetooth.BluetoothTransport
import com.fiatmediacontrol.bluetooth.TriggerReceiver
import com.fiatmediacontrol.core.*
import com.fiatmediacontrol.data.*
import com.fiatmediacontrol.media.NativeMediaController
import com.fiatmediacontrol.ui.MainActivity
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class MediaControlService : Service() {
    companion object {
        const val CONNECT = "connect"
        const val DISCONNECT = "disconnect"
        const val AUTO_CONNECT = "auto_connect"
        // Covers a new Service instance arriving while a stopped instance closes its socket.
        private val sessionOwned = AtomicBoolean(false)
    }
    @Volatile private var running = false
    @Volatile private var transport: BluetoothTransport? = null
    private var worker: Thread? = null
    private val main = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeAdapter = ""
    private var ownsSession = false
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            DISCONNECT -> { Preferences(this).suppressTrigger(); requestStop(); stopSelf() }
            CONNECT, AUTO_CONNECT -> {
                // startForeground must acknowledge every startForegroundService, even stale ones.
                try {
                    showForeground()
                    val prefs = Preferences(this)
                    if (intent.action == AUTO_CONNECT && (!prefs.background ||
                        intent.getStringExtra("trigger") != prefs.triggerDevice ||
                        !TriggerPolicy.canConsume(prefs.triggerState(), intent.getLongExtra("generation", -1)))) {
                        if (!running) stopSelf()
                        return START_NOT_STICKY
                    }
                    if (running || worker != null) return START_NOT_STICKY
                    if (!sessionOwned.compareAndSet(false, true)) {
                        Diagnostics.add("SERVICE", "Previous session still closing; duplicate start ignored")
                        stopSelf()
                        return START_NOT_STICKY
                    }
                    ownsSession = true
                    activeAdapter = prefs.adapter
                    running = true
                    AppState.update { it.copy(running = true, frames = 0, errors = 0, lastFrame = "—", lastButton = "—") }
                    worker = Thread({ runConnection() }, "Fiat-ELM-session").also { it.start() }
                } catch (e: RuntimeException) {
                    if (ownsSession && worker?.isAlive != true) { sessionOwned.set(false); ownsSession = false }
                    AppState.error("SERVICE", "Cannot start foreground service: ${e.message}")
                    if (intent.action == AUTO_CONNECT) TriggerReceiver.notifyBlocked(this, "Automatic service start failed: ${e.javaClass.simpleName}. Open the app to connect.")
                    AppState.update { it.copy(running = false, bluetooth = "Service start failed") }
                    stopSelf()
                }
            }
        }
        // Process death does not invent a new Bluetooth connection edge.
        return START_NOT_STICKY
    }

    private fun showForeground() {
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel("monitor", "CAN connection", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, MediaControlService::class.java).setAction(DISCONNECT), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "monitor")
            .setSmallIcon(R.drawable.ic_fiat).setContentTitle("Fiat Media Control")
            .setContentText("Adapter session active • tap for status")
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Disconnect", stop).build()).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(1, notification)
    }

    private fun runConnection() {
        val prefs = Preferences(this)
        Diagnostics.enabled = prefs.logging
        var attempt = 0
        try {
            val commands = CommandPolicy.startup(prefs.commands, prefs.filter)
            val adapter = getSystemService(BluetoothManager::class.java).adapter
                ?: throw IllegalStateException("This device has no Bluetooth adapter")
            require(activeAdapter.isNotEmpty()) { "Choose a paired Bluetooth adapter first" }
            while (running) {
                val link = BluetoothTransport()
                transport = link
                var elm: ElmProtocol? = null
                var phase = "BLUETOOTH"
                var retry = false
                try {
                    AppState.update { it.copy(bluetooth = "Connecting (12 s timeout)…", can = "Not monitoring") }
                    Diagnostics.add("BLUETOOTH", "Connecting using ${if (prefs.insecure) "insecure" else "secure"} standard SPP")
                    link.connect(adapter, activeAdapter, prefs.insecure)
                    holdCpu()
                    AppState.update { it.copy(bluetooth = "Connected · SPP", can = "Initializing ELM…") }
                    phase = "ELM"
                    elm = ElmProtocol(link, { Diagnostics.add("ELM", it) })
                    elm.synchronize()
                    val support = elm.initialize(commands)
                    val safety = when (support) {
                        SilentSupport.UNSUPPORTED -> "UNSUPPORTED: ATCSM1 returned ?. Electrical silence is unverified."
                        SilentSupport.REPORTED_ONLY -> "ATCSM1 reported OK. Electrical silence is still unverified on a clone."
                    }
                    Diagnostics.add("SAFETY", safety)
                    AppState.update { it.copy(safety = safety) }
                    if (!running) break
                    AppState.update { it.copy(can = "Monitoring · waiting for first frame") }
                    elm.startMonitoring()
                    phase = "CAN"
                    attempt = 0
                    monitor(elm, prefs)
                } catch (e: Exception) {
                    if (running) {
                        AppState.error(phase, e.message ?: e.javaClass.simpleName)
                        // Protocol faults must be reviewed. Only physical transport failures reconnect.
                        retry = e is IOException && e !is ElmFailure && prefs.reconnect
                        AppState.update { it.copy(can = "$phase failure: ${e.message}") }
                    }
                } finally {
                    runCatching { elm?.stopMonitoring() }.onFailure { Diagnostics.add("ELM", "Stop not confirmed: ${it.message}") }
                    link.close()
                    releaseCpu()
                    transport = null
                }
                if (!running || !retry) break
                attempt++
                val seconds = minOf(30, 1 shl minOf(attempt, 5))
                AppState.update { it.copy(bluetooth = "Connection lost · retry in ${seconds}s") }
                Diagnostics.add("BLUETOOTH", "Reconnect attempt $attempt in ${seconds}s")
                repeat(seconds * 10) { if (running) Thread.sleep(100) }
            }
        } catch (e: Exception) {
            AppState.error("CONFIG", e.message ?: "Invalid configuration")
            AppState.update { it.copy(can = "Configuration failure: ${e.message}") }
        } finally {
            running = false
            releaseCpu()
            AppState.update { it.copy(running = false, bluetooth = "Disconnected",
                can = if (it.can.startsWith("Monitoring") || it.can.startsWith("Waiting")) "Stopped" else it.can) }
            main.post {
                worker = null
                stopSelf()
                sessionOwned.set(false)
                ownsSession = false
            }
        }
    }

    private fun monitor(elm: ElmProtocol, prefs: Preferences) {
        val parser = CanParser(prefs.filter)
        val tracker = ButtonTracker(prefs.mappings(), prefs.repeat, prefs.delay, prefs.interval, requireInitialRelease = true)
        val media = NativeMediaController(this)
        var recoveries = 0
        var invalid = 0
        var needRecovery = false
        var recoveryDeadline = 0L
        var lastFrame = SystemClock.elapsedRealtime()
        var lastWake = lastFrame
        while (running) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastWake > 9 * 60_000) { holdCpu(); lastWake = now }
            if (needRecovery && now > recoveryDeadline) throw ElmFailure("Monitor stopped without a prompt; no restart sent")
            when (val token = elm.next(500)) {
                is SerialToken.Line -> {
                    Diagnostics.add("CAN", "RX ${token.text}")
                    when (val result = parser.parse(token.text)) {
                        is CanResult.Frame -> {
                            if (needRecovery) continue
                            invalid = 0
                            lastFrame = now
                            val buttons = tracker.pressed(result.payload)
                            AppState.update { it.copy(frames = it.frames + 1, lastFrame = result.raw,
                                lastButton = if (buttons.isEmpty()) "Released" else buttons.joinToString { b -> b.label },
                                can = "Monitoring · receiving ${prefs.filter}") }
                            tracker.accept(result.payload, now).forEach { media.dispatch(it.action) }
                        }
                        is CanResult.Fault -> {
                            AppState.error("CAN", result.reason)
                            if (result.reason == "STOPPED" || result.reason == "BUFFER FULL") {
                                if (!needRecovery) recoveryDeadline = now + 6000
                                needRecovery = true
                                AppState.update { it.copy(can = "${result.reason} · waiting for prompt") }
                            } else if (result.reason.contains("ERROR") || result.reason.contains("RTR") ||
                                result.reason == "?" || ++invalid >= 5) {
                                throw ElmFailure("CAN monitoring halted: ${result.reason}")
                            }
                        }
                        CanResult.Ignored -> Unit
                    }
                }
                SerialToken.Prompt -> {
                    if (!needRecovery) throw ElmFailure("Unexpected monitor prompt; review diagnostics")
                    if (++recoveries > 3) throw ElmFailure("Monitor restart limit reached; review adapter configuration")
                    Diagnostics.add("ELM", "Confirmed prompt; controlled ATMA restart $recoveries/3")
                    Thread.sleep(500)
                    if (!running) break
                    // Keep pressed state across restarts: held track buttons must not fire twice.
                    elm.startMonitoring()
                    needRecovery = false
                    AppState.update { it.copy(can = "Monitoring · recovered ($recoveries/3)") }
                }
                SerialToken.Overflow -> throw ElmFailure("CAN line overflow; monitoring halted")
                null -> if (!needRecovery && now - lastFrame > 5000) {
                    AppState.update { it.copy(can = "Monitoring · no matching frames for ${(now - lastFrame) / 1000}s") }
                }
            }
        }
        tracker.reset()
    }

    private fun holdCpu() {
        releaseCpu()
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FiatMediaControl:SPP")
            .apply { acquire(10 * 60_000L) }
    }
    private fun releaseCpu() { wakeLock?.let { if (it.isHeld) it.release() }; wakeLock = null }
    private fun requestStop() {
        running = false
        val link = transport
        if (link?.connected == false) link.close()
        // Give the worker time to send a stop space; closing also unblocks stalled I/O.
        main.postDelayed({ link?.close() }, 1500)
    }
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Preferences(this).background) { requestStop(); stopSelf() }
        super.onTaskRemoved(rootIntent)
    }
    override fun onDestroy() { requestStop(); super.onDestroy() }
}
