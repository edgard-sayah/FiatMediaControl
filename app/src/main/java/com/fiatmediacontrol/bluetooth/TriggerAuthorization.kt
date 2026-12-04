package com.fiatmediacontrol.bluetooth

import android.app.Activity
import android.companion.*
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.os.Handler
import android.os.Looper

object TriggerAuthorization {
    const val REQUEST = 40
    fun authorized(context: Context, address: String): Boolean = runCatching {
        val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 33) manager.myAssociations.any { it.deviceMacAddress?.toString().equals(address, true) }
        else @Suppress("DEPRECATION") manager.associations.any { it.equals(address, true) }
    }.getOrDefault(false)

    /** The system chooser grants association; no reflection, location access, or continuous scan. */
    fun request(activity: Activity, address: String, result: (String) -> Unit) {
        val manager = activity.getSystemService(CompanionDeviceManager::class.java)
            ?: return result("Companion setup unavailable on this device")
        if (authorized(activity, address)) { result("Background trigger already authorized"); return }
        val request = AssociationRequest.Builder().addDeviceFilter(
            BluetoothDeviceFilter.Builder().setAddress(address).build()).setSingleDevice(true).build()
        val callback = object : CompanionDeviceManager.Callback() {
            @Deprecated("Required callback for Android 8–12")
            override fun onDeviceFound(chooserLauncher: IntentSender) = launch(chooserLauncher)
            override fun onAssociationPending(intentSender: IntentSender) = launch(intentSender)
            private fun launch(sender: IntentSender) {
                try { activity.startIntentSenderForResult(sender, REQUEST, null, 0, 0, 0) }
                catch (e: Exception) { result("Companion authorization failed: ${e.message}") }
            }
            override fun onAssociationCreated(associationInfo: AssociationInfo) { result("Background trigger authorized") }
            override fun onFailure(error: CharSequence?) { result("Companion authorization failed: $error") }
        }
        @Suppress("DEPRECATION")
        manager.associate(request, callback, Handler(Looper.getMainLooper()))
    }
    fun revoke(context: Context, address: String) {
        if (address.isBlank()) return
        val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 33) manager.myAssociations
            .filter { it.deviceMacAddress?.toString().equals(address, true) }.forEach { manager.disassociate(it.id) }
        else if (authorized(context, address)) { @Suppress("DEPRECATION") manager.disassociate(address) }
    }
}
