package com.fiatmediacontrol.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import com.fiatmediacontrol.core.*
import com.fiatmediacontrol.data.*
import com.fiatmediacontrol.media.NativeMediaController
import com.fiatmediacontrol.service.MediaControlService
import com.fiatmediacontrol.bluetooth.TriggerAuthorization
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val bg = Color.rgb(16, 21, 25)
    private val surface = Color.rgb(27, 35, 41)
    private val accent = Color.rgb(118, 229, 204)
    private val muted = Color.rgb(171, 186, 196)
    private lateinit var prefs: Preferences
    private lateinit var content: LinearLayout
    private lateinit var media: NativeMediaController
    private val handler = Handler(Looper.getMainLooper())
    private var page = "Drive"
    private var status: TextView? = null
    private var canStatus: TextView? = null
    private var safety: TextView? = null
    private var last: TextView? = null
    private var counts: TextView? = null
    private var mediaStatus: TextView? = null
    private var connect: Button? = null
    private var logText: TextView? = null
    private var adapterSpinner: Spinner? = null
    private var pendingExport = ""
    private var automationStatus: TextView? = null
    private val refresh = object : Runnable {
        override fun run() { updateStatus(); handler.postDelayed(this, 500) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Preferences(this)
        Diagnostics.enabled = prefs.logging
        media = NativeMediaController(this)
        page = savedInstanceState?.getString("page") ?: "Drive"
        render()
    }
    override fun onSaveInstanceState(outState: Bundle) { outState.putString("page", page); super.onSaveInstanceState(outState) }
    override fun onResume() { super.onResume(); handler.post(refresh) }
    override fun onPause() { handler.removeCallbacks(refresh); super.onPause() }
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !prefs.background && AppState.value.running) {
            startService(Intent(this, MediaControlService::class.java).setAction(MediaControlService.DISCONNECT))
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun label(text: String, size: Float = 16f, color: Int = Color.WHITE) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); setPadding(0, dp(5), 0, dp(5))
    }
    private fun button(title: String, action: () -> Unit) = Button(this).apply {
        text = title; isAllCaps = false; minHeight = dp(48)
        setOnClickListener { action() }
    }
    private fun box(parent: LinearLayout, title: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(14))
        background = GradientDrawable().apply { setColor(surface); cornerRadius = dp(18).toFloat() }
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        addView(label(title.uppercase(), 12f, accent).apply { letterSpacing = .12f })
    }
    private fun row(parent: LinearLayout, vararg children: View) {
        parent.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            children.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }) }
        })
    }
    private fun input(parent: LinearLayout, title: String, value: String, multiline: Boolean = false): EditText {
        parent.addView(label(title, 14f, muted))
        return EditText(this).apply {
            setText(value); textSize = 16f; setTextColor(Color.WHITE)
            isSingleLine = !multiline
            if (multiline) { minLines = 12; gravity = Gravity.TOP; typeface = Typeface.MONOSPACE }
            parent.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
    }
    private fun toggle(parent: LinearLayout, title: String, checked: Boolean): Switch = Switch(this).apply {
        text = title; isChecked = checked; minHeight = dp(56); setTextColor(Color.WHITE)
        parent.addView(this, LinearLayout.LayoutParams(-1, -2))
    }
    private fun spinner(items: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
        minimumHeight = dp(52)
    }

    private fun render() {
        status = null; canStatus = null; safety = null; last = null; counts = null
        connect = null; mediaStatus = null; logText = null; adapterSpinner = null
        automationStatus = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(bg)
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(20) + bars.left, dp(12) + bars.top, dp(20) + bars.right, dp(8) + bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(dp(20), dp(12) + insets.systemWindowInsetTop, dp(20), dp(8) + insets.systemWindowInsetBottom)
            }
            insets
        }
        root.addView(label("FIAT  /  500", 12f, accent).apply { letterSpacing = .24f })
        root.addView(label("Fiat Media Control", 27f).apply { typeface = Typeface.DEFAULT_BOLD })
        root.addView(label("Your wheel. Your music.", 14f, muted))
        row(root, *listOf("Drive", "Settings", "Diagnostics").map { name ->
            button(name) { page = name; render() }.apply { if (page == name) setTextColor(accent) }
        }.toTypedArray())
        val scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(16), 0, dp(16)) }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        root.requestApplyInsets()
        when (page) { "Settings" -> settings(); "Diagnostics" -> diagnostics(); else -> drive() }
        updateStatus()
    }

    private fun drive() {
        box(content, "Connection").apply {
            status = label("Disconnected", 22f).also { addView(it) }
            addView(label("Pair OBDII in Android Bluetooth settings first.", 14f, muted))
            adapterSpinner = spinner(listOf("Loading paired devices…")).also { addView(it) }
            row(this, button("Refresh paired") { loadDevices() }, button("Bluetooth settings") {
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            })
            connect = button("Connect") { toggleConnection() }.also { addView(it) }
            canStatus = label("Not monitoring", 15f, accent).also { addView(it) }
        }
        box(content, "Adapter safety").apply {
            safety = label("", 14f, Color.rgb(255, 203, 123)).also { addView(it) }
        }
        box(content, "Automatic connection").apply {
            automationStatus = label("", 14f, muted).also { addView(it) }
        }
        box(content, "Live input").apply {
            last = label("", 15f).also { it.typeface = Typeface.MONOSPACE; it.setTextIsSelectable(true); addView(it) }
            counts = label("", 14f, muted).also { addView(it) }
        }
        box(content, "Test media controls").apply {
            addView(label("Start music in your player first. These work independently of the adapter.", 14f, muted))
            row(this, button("Previous") { media.dispatch(MediaAction.PREVIOUS) }, button("Play / pause") { media.dispatch(MediaAction.PLAY_PAUSE) })
            row(this, button("Next") { media.dispatch(MediaAction.NEXT) }, button("Mute") { media.dispatch(MediaAction.MUTE) })
            mediaStatus = label("", 13f, muted).also { addView(it) }
        }
        loadDevices()
    }

    private fun hasBluetoothPermission() = Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    @SuppressLint("MissingPermission")
    private fun loadDevices() {
        val view = adapterSpinner ?: return
        if (!hasBluetoothPermission()) {
            view.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Nearby devices access required"))
            return
        }
        try {
            val adapter = getSystemService(BluetoothManager::class.java).adapter
            val devices = adapter?.bondedDevices.orEmpty().filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
                .sortedBy { it.name ?: it.address }
            val choices = mutableListOf("" to "Select a paired adapter…")
            devices.forEach { choices.add(it.address to "${it.name ?: "Bluetooth device"} · ${it.address}") }
            if (prefs.adapter.isNotBlank() && choices.none { it.first == prefs.adapter })
                choices.add(prefs.adapter to "Saved adapter · ${prefs.adapter}")
            view.onItemSelectedListener = null
            view.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, choices.map { it.second })
            view.setSelection(choices.indexOfFirst { it.first == prefs.adapter }.coerceAtLeast(0))
            view.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, selected: View?, position: Int, id: Long) {
                    if (!AppState.value.running) prefs.adapter = choices[position].first
                }
            }
        } catch (e: RuntimeException) { toast("Cannot list paired devices: ${e.message}") }
    }
    private fun toggleConnection() {
        if (AppState.value.running) {
            startService(Intent(this, MediaControlService::class.java).setAction(MediaControlService.DISCONNECT)); return
        }
        if (!hasBluetoothPermission()) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 10); return
        }
        if (prefs.adapter.isEmpty()) { toast("Choose your paired OBDII adapter first"); return }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.store.getBoolean("notificationAsked", false)) {
            prefs.store.edit().putBoolean("notificationAsked", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
            return
        }
        try { startForegroundService(Intent(this, MediaControlService::class.java).setAction(MediaControlService.CONNECT)) }
        catch (e: RuntimeException) { AppState.error("SERVICE", "${e.message}"); toast("Service could not start: ${e.message}") }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 10) {
            loadDevices()
            toast(if (hasBluetoothPermission()) "Select OBDII, then connect" else "Allow Nearby devices in app settings to connect")
        } else if (requestCode == 11) toggleConnection()
    }
    @SuppressLint("MissingPermission")
    private fun triggerChoices(): List<Pair<String, String>> {
        val choices = mutableListOf("" to "Disabled")
        if (hasBluetoothPermission()) runCatching {
            getSystemService(BluetoothManager::class.java).adapter?.bondedDevices.orEmpty()
                .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }.sortedBy { it.name ?: it.address }
                .forEach { choices.add(it.address to "${it.name ?: "Bluetooth device"} · ${it.address}") }
        }
        if (prefs.triggerDevice.isNotBlank() && choices.none { it.first == prefs.triggerDevice })
            choices.add(prefs.triggerDevice to "Saved trigger · ${prefs.triggerDevice} (not currently listed)")
        return choices
    }

    private fun settings() {
        content.addView(label("Disconnect before editing. Changes apply to the next connection.", 14f, muted))
        val connection = box(content, "Connection & background")
        val reconnect = toggle(connection, "Reconnect after Bluetooth loss", prefs.reconnect)
        val background = toggle(connection, "Keep working in the background", prefs.background)
        val insecure = toggle(connection, "Insecure RFCOMM (clone compatibility)", prefs.insecure)
        connection.addView(label("Try insecure SPP if a paired clone fails to connect. Audio routing remains managed by Android. Background mode uses a foreground notification and a CPU wake lock while connected.", 13f, muted))
        val logging = toggle(connection, "Diagnostic logging", prefs.logging)
        val automatic = box(content, "Bluetooth trigger")
        val choices = triggerChoices()
        automatic.addView(label("Auto-connect trigger device", 14f, muted))
        val trigger = spinner(choices.map { it.second }).also {
            it.setSelection(choices.indexOfFirst { choice -> choice.first == prefs.triggerDevice }.coerceAtLeast(0))
            automatic.addView(it)
        }
        val stopOnLoss = toggle(automatic, "Disconnect ELM when trigger disconnects", prefs.stopOnTriggerLoss)
        automatic.addView(label("Choose D300 or another paired Classic device, different from the ELM. Save settings, then authorize background triggering once through Android. Background operation must be enabled. Force-stop and OEM restrictions can prevent events; the app reports blocked starts instead of retrying in a loop.", 13f, muted))
        automatic.addView(button("Authorize background trigger") {
            if (!hasBluetoothPermission()) { requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 10); return@button }
            val selected = choices[trigger.selectedItemPosition].first
            if (selected.isBlank() || selected != prefs.triggerDevice) { toast("Select a trigger and save settings first"); return@button }
            try { TriggerAuthorization.request(this, selected) { prefs.automationStatus(it); toast(it); updateStatus() } }
            catch (e: RuntimeException) { toast("Authorization unavailable: ${e.message}") }
        })
        automationStatus = label("", 13f, muted).also { automatic.addView(it) }
        val repetition = box(content, "Volume repetition")
        val repeat = toggle(repetition, "Repeat volume while held", prefs.repeat)
        val delay = input(repetition, "Initial delay (ms, 200–2000)", prefs.delay.toString())
        val interval = input(repetition, "Repeat interval (ms, 80–1000)", prefs.interval.toString())
        delay.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        interval.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        row(repetition, button("Test volume −") { media.dispatch(MediaAction.VOLUME_DOWN) }, button("Test volume +") { media.dispatch(MediaAction.VOLUME_UP) })
        val mappings = box(content, "Button mappings")
        mappings.addView(label("Only volume up/down are vehicle-confirmed. Voice and right middle default to disabled; the voice button can be assigned a media action.", 13f, muted))
        val chosen = prefs.mappings()
        val mappingViews = WheelButton.entries.associateWith { b ->
            mappings.addView(label(b.label, 14f, muted))
            spinner(MediaAction.entries.map { it.label }).also { it.setSelection(MediaAction.entries.indexOf(chosen[b])); mappings.addView(it) }
        }
        val protocol = box(content, "ELM startup")
        val filter = input(protocol, "29-bit CAN filter", prefs.filter)
        protocol.addView(label("Preserve the confirmed sequence. Only line endings (ATL0/1), spaces (ATS0/1), and filter may change. The filter field replaces ATCRA on save. ATCSM1 is automatically checked before ATMA. Arbitrary commands and diagnostic requests are blocked.", 13f, muted))
        val commands = input(protocol, "One command per line", prefs.commands, true)
        protocol.addView(button("Restore confirmed startup") { filter.setText("06284000"); commands.setText(CommandPolicy.DEFAULT) })
        content.addView(button("Save settings") {
            if (AppState.value.running) { toast("Disconnect before saving settings"); return@button }
            try {
                val id = CommandPolicy.identifier(filter.text.toString())
                val updated = commands.text.toString().lines().joinToString("\n") {
                    if (it.trim().uppercase().startsWith("ATCRA")) "ATCRA$id" else it
                }
                CommandPolicy.startup(updated, id)
                val delayValue = delay.text.toString().toIntOrNull() ?: 0
                val intervalValue = interval.text.toString().toIntOrNull() ?: 0
                require(delayValue in 200..2000 && intervalValue in 80..1000) { "Repeat values are outside the displayed ranges" }
                val selectedTrigger = choices[trigger.selectedItemPosition].first
                require(selectedTrigger.isBlank() || !selectedTrigger.equals(prefs.adapter, true)) { "Trigger device must be different from the ELM adapter" }
                require(selectedTrigger.isBlank() || background.isChecked) { "Enable background operation to use a Bluetooth trigger" }
                if (selectedTrigger != prefs.triggerDevice) {
                    runCatching { TriggerAuthorization.revoke(this, prefs.triggerDevice) }
                        .onFailure { Diagnostics.add("TRIGGER", "Old companion association removal failed: ${it.message}") }
                    prefs.saveTriggerState(TriggerState())
                    prefs.automationStatus(if (selectedTrigger.isBlank()) "Automatic connection is off" else "Trigger saved; authorize background triggering, then reconnect the trigger")
                }
                prefs.store.edit().apply {
                    putBoolean("reconnect", reconnect.isChecked); putBoolean("background", background.isChecked)
                    putBoolean("insecure", insecure.isChecked); putBoolean("logging", logging.isChecked)
                    putBoolean("repeat", repeat.isChecked); putInt("delay", delayValue); putInt("interval", intervalValue)
                    putString("filter", id); putString("commands", updated)
                    putString("trigger_device", selectedTrigger); putBoolean("stop_on_trigger_loss", stopOnLoss.isChecked)
                    mappingViews.forEach { (key, value) -> putString("map_${key.name}", MediaAction.entries[value.selectedItemPosition].name) }
                }.apply()
                Diagnostics.enabled = logging.isChecked
                toast("Settings saved")
            } catch (e: IllegalArgumentException) { toast(e.message ?: "Invalid settings") }
        })
    }

    private fun diagnosticReport(): String {
        val state = AppState.value
        return "Fiat Media Control 1.1.0\nAndroid API ${Build.VERSION.SDK_INT}\n" +
            "${state.bluetooth}\n${state.can}\n${state.safety}\n${prefs.automationStatus}\nFrames=${state.frames}; errors=${state.errors}\n\n" + Diagnostics.text()
    }
    private fun diagnostics() {
        box(content, "Session diagnostics").apply {
            addView(label("Last 2,000 log entries stay in memory until the app process ends. Logs may contain vehicle frames; export only when you choose.", 14f, muted))
            row(this, button("Copy") {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Fiat diagnostics", diagnosticReport()))
                toast("Diagnostics copied")
            }, button("Export") {
                pendingExport = diagnosticReport()
                val name = "FiatMediaControl-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt"
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    type = "text/plain"; addCategory(Intent.CATEGORY_OPENABLE); putExtra(Intent.EXTRA_TITLE, name)
                }, 20)
            }, button("Clear") { Diagnostics.clear(); updateStatus() })
            logText = label("", 12f, muted).also { it.typeface = Typeface.MONOSPACE; it.setTextIsSelectable(true); addView(it) }
        }
    }
    @Deprecated("Platform callback retained to avoid an AndroidX dependency")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == TriggerAuthorization.REQUEST) {
            prefs.automationStatus(if (TriggerAuthorization.authorized(this, prefs.triggerDevice)) "Background trigger authorized; reconnect the trigger to test" else "Background trigger authorization was not completed")
            updateStatus()
        }
        if (requestCode == 20 && resultCode == RESULT_OK) {
            try {
                val uri = data?.data ?: return
                contentResolver.openOutputStream(uri)?.use { it.write(pendingExport.toByteArray()) }
                    ?: error("Unable to open export destination")
                toast("Diagnostics exported")
            } catch (e: Exception) { toast("Export failed: ${e.message}") }
        }
    }
    private fun TextView?.showText(value: String) {
        if (this != null && text.toString() != value) text = value
    }
    private fun updateStatus() {
        val s = AppState.value
        status.showText(s.bluetooth)
        canStatus.showText(s.can)
        safety.showText("${s.safety}\nUnverified adapters are intended for parked testing. Permanent driving use requires electrically compatible listen-only hardware.")
        automationStatus.showText("${prefs.automationStatus}\n${if (prefs.triggerDevice.isBlank()) "No trigger selected" else "Trigger: ${prefs.triggerDevice} · authorization: ${TriggerAuthorization.authorized(this, prefs.triggerDevice)}"}")
        connect.showText(if (s.running) "Disconnect" else if (!hasBluetoothPermission()) "Allow Nearby devices" else "Connect")
        adapterSpinner?.isEnabled = !s.running
        last.showText("${s.lastFrame}\n\n${s.lastButton}")
        counts.showText("${s.frames} frames received    •    ${s.errors} errors")
        mediaStatus.showText(s.media)
        logText?.let {
            // Display a recent window; copy/export includes the full bounded log.
            val log = diagnosticReport().lines().takeLast(150).joinToString("\n")
            if (it.text.toString() != log) it.text = log
        }
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
