package com.fiatmediacontrol.core

import java.io.IOException

interface ElmLink {
    fun writeAscii(text: String)
    /** null means no token before timeout; transport failures throw IOException. */
    fun nextToken(timeoutMs: Long): SerialToken?
}

open class ElmFailure(message: String) : IOException(message)
class ElmPromptTimeout : ElmFailure("Timed out waiting for ELM prompt; no further commands sent")
enum class SilentSupport { UNSUPPORTED, REPORTED_ONLY }

/** Every write is guarded; the only non-command byte is a space to stop monitoring. */
class ElmProtocol(private val link: ElmLink, private val log: (String) -> Unit,
                  private val timeoutMs: Long = 6000) {
    private var atPrompt = false
    private fun write(command: String) {
        check(atPrompt) { "ELM is not at a known prompt" }
        require(CommandPolicy.isAllowedWireCommand(command)) { "Command blocked" }
        atPrompt = false
        log("TX $command")
        link.writeAscii("$command\r")
    }
    private fun untilPrompt(waitMs: Long = timeoutMs): List<String> {
        val deadline = System.nanoTime() + waitMs * 1_000_000
        val lines = mutableListOf<String>()
        while (System.nanoTime() < deadline) {
            val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
            when (val token = link.nextToken(left)) {
                is SerialToken.Line -> { log("RX ${token.text}"); lines.add(token.text.trim().uppercase()) }
                SerialToken.Prompt -> { atPrompt = true; log("RX >"); return lines }
                SerialToken.Overflow -> throw ElmFailure("ELM response exceeded line limit")
                null -> Unit
            }
            if (lines.size > 128) throw ElmFailure("ELM did not stop at a prompt")
        }
        throw ElmPromptTimeout()
    }
    fun synchronize() {
        // A space interrupts an existing ATMA; CR alone could repeat a previous request.
        log("TX [space: synchronize / stop]")
        link.writeAscii(" ")
        try {
            untilPrompt(minOf(1000, timeoutMs))
        } catch (_: ElmPromptTimeout) {
            // An idle command interpreter buffers spaces instead of answering. ATI is a
            // local identity query, safe even if the adapter was still monitoring. Never
            // send a bare CR here: it could repeat somebody else's diagnostic request.
            log("TX ATI [initial prompt synchronization only]")
            link.writeAscii("ATI\r")
            untilPrompt()
        }
    }
    fun initialize(commands: List<String>): SilentSupport {
        commands.dropLast(1).forEach { command ->
            write(command)
            val lines = untilPrompt().filter { it.isNotBlank() && it.replace(" ", "") != command }
            val valid = if (command == "ATZ" || command == "ATI")
                lines.isNotEmpty() && lines.all { it.startsWith("ELM327") }
            else lines == listOf("OK")
            if (!valid) throw ElmFailure("$command rejected or unexpected response: ${lines.joinToString(" / ")}")
        }
        write("ATCSM1")
        val response = untilPrompt().filter { it.isNotBlank() && it.replace(" ", "") != "ATCSM1" }
        return when (response) {
            listOf("?") -> SilentSupport.UNSUPPORTED
            listOf("OK") -> SilentSupport.REPORTED_ONLY
            else -> throw ElmFailure("Silent-mode check returned an invalid response: $response")
        }
    }
    fun startMonitoring() { write("ATMA") }
    fun next(timeout: Long): SerialToken? = link.nextToken(timeout).also {
        if (it == SerialToken.Prompt) atPrompt = true
    }
    fun stopMonitoring() {
        if (!atPrompt) {
            log("TX [space: stop]")
            link.writeAscii(" ")
            untilPrompt()
        }
    }
}
