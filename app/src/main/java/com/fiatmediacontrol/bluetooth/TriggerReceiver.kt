package com.fiatmediacontrol.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.bluetooth.BluetoothDevice
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.fiatmediacontrol.R
import com.fiatmediacontrol.core.*
import com.fiatmediacontrol.data.*
import com.fiatmediacontrol.service.MediaControlService
import com.fiatmediacontrol.ui.MainActivity

/** ACL broadcasts are protected system broadcasts and exempt from implicit-broadcast limits. */
class TriggerReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED && intent.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        if (Build.VERSION.SDK_INT >= 31 && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val prefs = Preferences(context)
        Diagnostics.enabled = prefs.logging
        if (prefs.triggerDevice.isEmpty()) return
        try {
            val device = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            if (device == null || !device.address.equals(prefs.triggerDevice, true)) return
            // A dual-mode device's LE disconnect must not terminate a Classic audio session.
            if (intent.getIntExtra(BluetoothDevice.EXTRA_TRANSPORT, BluetoothDevice.TRANSPORT_BREDR) != BluetoothDevice.TRANSPORT_BREDR) return
            if (prefs.triggerDevice.equals(prefs.adapter, true)) return
            val connected = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED
            val eligible = prefs.background && prefs.adapter.isNotBlank()
            val previous = prefs.triggerState()
            val decision = TriggerPolicy.event(previous, connected, eligible,
                prefs.stopOnTriggerLoss, SystemClock.elapsedRealtime())
            prefs.saveTriggerState(decision.state)
            when (decision.action) {
                TriggerAction.STOP -> {
                    prefs.automationStatus("Trigger disconnected; stopping ELM session")
                    context.stopService(Intent(context, MediaControlService::class.java))
                }
                TriggerAction.START -> {
                    if (!TriggerAuthorization.authorized(context, prefs.triggerDevice)) {
                        notifyBlocked(context, "Authorize the trigger in Settings before background auto-connect")
                        return
                    }
                    prefs.automationStatus("Trigger connected; starting ELM service")
                    try {
                        context.startForegroundService(Intent(context, MediaControlService::class.java)
                            .setAction(MediaControlService.AUTO_CONNECT)
                            .putExtra("trigger", prefs.triggerDevice).putExtra("generation", decision.state.generation))
                    } catch (e: RuntimeException) {
                        notifyBlocked(context, "Android blocked auto-connect: ${e.javaClass.simpleName}. Open the app to connect.")
                    }
                }
                TriggerAction.NONE -> {
                    if (connected && !previous.connected) prefs.automationStatus(
                        if (!eligible) "Trigger connected; select an ELM adapter and enable background operation"
                        else "Trigger start suppressed (manual stop or 30 s cooldown). Connect manually or reconnect the trigger after 30 s.")
                    else Diagnostics.add("TRIGGER", "Ignored duplicate Bluetooth event")
                }
            }
        } catch (e: RuntimeException) { prefs.automationStatus("Bluetooth trigger failed: ${e.message}") }
    }
    companion object {
        @SuppressLint("MissingPermission")
        fun notifyBlocked(context: Context, message: String) {
            Preferences(context).automationStatus(message)
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("trigger", "Automatic connection", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            manager.notify(2, Notification.Builder(context, "trigger").setSmallIcon(R.drawable.ic_fiat)
                .setContentTitle("Fiat Media Control • action needed").setContentText(message)
                .setStyle(Notification.BigTextStyle().bigText(message)).setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
