package com.fiatmediacontrol.data

import android.content.Context
import android.provider.Settings
import com.fiatmediacontrol.core.TriggerState
import com.fiatmediacontrol.core.CommandPolicy
import com.fiatmediacontrol.core.MediaAction
import com.fiatmediacontrol.core.WheelButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Preferences(private val context: Context) {
    val store = context.getSharedPreferences("fiat", Context.MODE_PRIVATE)
    var adapter: String
        get() = store.getString("adapter", "")!!
        set(value) { store.edit().putString("adapter", value).apply() }
    val reconnect get() = store.getBoolean("reconnect", true)
    val background get() = store.getBoolean("background", true)
    val logging get() = store.getBoolean("logging", true)
    val insecure get() = store.getBoolean("insecure", false)
    val filter get() = store.getString("filter", "06284000")!!
    val commands get() = store.getString("commands", CommandPolicy.DEFAULT)!!
    val repeat get() = store.getBoolean("repeat", true)
    val delay get() = store.getInt("delay", 400).toLong()
    val interval get() = store.getInt("interval", 150).toLong()
    val triggerDevice get() = store.getString("trigger_device", "")!!
    val stopOnTriggerLoss get() = store.getBoolean("stop_on_trigger_loss", false)
    val boot get() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    fun triggerState(): TriggerState = if (store.getInt("trigger_boot", -2) != boot) TriggerState() else TriggerState(
        store.getBoolean("trigger_connected", false), store.getBoolean("trigger_suppressed", false),
        store.getLong("trigger_generation", 0), store.getLong("trigger_last_start", -1))
    fun saveTriggerState(state: TriggerState) { store.edit()
        .putInt("trigger_boot", boot).putBoolean("trigger_connected", state.connected)
        .putBoolean("trigger_suppressed", state.suppressed).putLong("trigger_generation", state.generation)
        .putLong("trigger_last_start", state.lastStartMs).commit() }
    fun suppressTrigger() = saveTriggerState(triggerState().copy(suppressed = true))
    fun automationStatus(message: String) {
        store.edit().putString("automation_status", message).apply()
        Diagnostics.add("TRIGGER", message)
    }
    val automationStatus get() = store.getString("automation_status", "Automatic connection is off")!!
    fun mappings() = WheelButton.entries.associateWith { button ->
        runCatching { MediaAction.valueOf(store.getString("map_${button.name}", button.defaultAction.name)!!) }
            .getOrDefault(button.defaultAction)
    }
}

data class MonitorState(
    val running: Boolean = false,
    val bluetooth: String = "Disconnected",
    val can: String = "Not monitoring",
    val safety: String = "Silent monitoring has not been checked",
    val lastFrame: String = "—",
    val lastButton: String = "—",
    val frames: Long = 0,
    val errors: Long = 0,
    val media: String = "Start music, then try a test control"
)

object AppState {
    @Volatile var value = MonitorState()
        private set
    @Synchronized fun update(transform: (MonitorState) -> MonitorState) { value = transform(value) }
    fun error(category: String, message: String) {
        update { it.copy(errors = it.errors + 1) }
        Diagnostics.add(category, "ERROR: $message")
    }
}

/** Bounded, in-memory diagnostics. Export is explicit; no network or external storage permission. */
object Diagnostics {
    @Volatile var enabled = true
    private val lines = ArrayDeque<String>()
    private val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    @Synchronized fun add(category: String, text: String) {
        if (!enabled) return
        lines.addLast("${date.format(Date())} [$category] $text")
        while (lines.size > 2000) lines.removeFirst()
    }
    @Synchronized fun text() = lines.joinToString("\n")
    @Synchronized fun clear() { lines.clear() }
}
