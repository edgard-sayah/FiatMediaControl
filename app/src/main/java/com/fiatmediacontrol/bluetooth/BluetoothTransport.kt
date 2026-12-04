package com.fiatmediacontrol.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import com.fiatmediacontrol.core.ElmLink
import com.fiatmediacontrol.core.SerialToken
import com.fiatmediacontrol.core.StreamDecoder
import java.io.IOException
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** SPP uses its own RFCOMM socket; it does not acquire or alter the Bluetooth audio route. */
class BluetoothTransport : ElmLink {
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var failure: IOException? = null
    @Volatile private var closed = false
    @Volatile var connected = false
        private set
    private val incoming = LinkedBlockingQueue<SerialToken>(2048)

    @SuppressLint("MissingPermission")
    fun connect(adapter: BluetoothAdapter, address: String, insecure: Boolean) {
        if (closed) throw IOException("Connection cancelled")
        if (!adapter.isEnabled) throw IOException("Bluetooth is switched off")
        val device = adapter.getRemoteDevice(address)
        val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        val candidate = if (insecure) device.createInsecureRfcommSocketToServiceRecord(uuid)
            else device.createRfcommSocketToServiceRecord(uuid)
        socket = candidate
        if (closed) { candidate.close(); throw IOException("Connection cancelled") }
        val timer = Executors.newSingleThreadScheduledExecutor()
        val timeout = timer.schedule({ runCatching { candidate.close() } }, 12, TimeUnit.SECONDS)
        try {
            candidate.connect()
            if (closed) throw IOException("Connection cancelled")
            connected = true
        } finally { timeout.cancel(false); timer.shutdownNow() }
        Thread({
            val decoder = StreamDecoder()
            val bytes = ByteArray(1024)
            try {
                while (!closed) {
                    val count = candidate.inputStream.read(bytes)
                    if (count < 0) throw IOException("Bluetooth connection closed by adapter")
                    for (token in decoder.feed(String(bytes, 0, count, Charsets.US_ASCII))) {
                        if (!incoming.offer(token)) throw IOException("Bluetooth receive queue overflow; monitoring stopped")
                    }
                }
            } catch (e: IOException) { failure = e }
            finally { connected = false; runCatching { candidate.close() } }
        }, "Fiat-SPP-reader").apply { isDaemon = true; start() }
    }

    override fun writeAscii(text: String) {
        if (closed) throw IOException("Bluetooth socket closed")
        val current = socket ?: throw IOException("Bluetooth socket unavailable")
        current.outputStream.write(text.toByteArray(Charsets.US_ASCII))
        current.outputStream.flush()
    }

    override fun nextToken(timeoutMs: Long): SerialToken? {
        failure?.let { throw it }
        if (closed) throw IOException("Bluetooth socket closed")
        return incoming.poll(timeoutMs, TimeUnit.MILLISECONDS).also { failure?.let { throw it } }
    }

    fun close() {
        closed = true
        connected = false
        runCatching { socket?.close() }
        socket = null
    }
}
