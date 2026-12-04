package com.fiatmediacontrol.core

sealed class SerialToken {
    data class Line(val text: String) : SerialToken()
    data object Prompt : SerialToken()
    data object Overflow : SerialToken()
}

/** One decoder per socket. A prompt is a delimiter even without CR/LF. */
class StreamDecoder(private val maxLine: Int = 512) {
    private val pending = StringBuilder()
    private var dropping = false
    fun feed(chunk: String): List<SerialToken> = buildList {
        for (c in chunk) {
            if (c == '\r' || c == '\n' || c == '>') {
                if (!dropping && pending.isNotEmpty()) add(SerialToken.Line(pending.toString()))
                pending.setLength(0)
                dropping = false
                if (c == '>') add(SerialToken.Prompt)
            } else if (!dropping) {
                if (pending.length >= maxLine) {
                    pending.setLength(0)
                    dropping = true
                    add(SerialToken.Overflow)
                } else pending.append(c)
            }
        }
    }
}

sealed class CanResult {
    data class Frame(val id: String, val payload: List<Int>, val raw: String) : CanResult()
    data class Fault(val reason: String) : CanResult()
    data object Ignored : CanResult()
}

class CanParser(filter: String = "06284000") {
    private val identifier = CommandPolicy.identifier(filter)
    fun parse(line: String): CanResult {
        val s = line.trim().uppercase()
        if (s.isEmpty() || s == ">" || s.startsWith("AT") || s == "OK" ||
            s.startsWith("ELM327") || s == "SEARCHING...") return CanResult.Ignored
        if (listOf("STOPPED", "BUFFER FULL", "CAN ERROR", "BUS ERROR", "DATA ERROR",
                "RX ERROR", "UNABLE TO CONNECT", "BUS INIT", "NO DATA", "LV RESET").any { s.contains(it) } ||
            s == "?" || s.contains("RTR")) return CanResult.Fault(s)
        val hex = s.filterNot { it == ' ' || it == '\t' }
        if (!hex.matches(Regex("[0-9A-F]+"))) return CanResult.Fault("Invalid response: $s")
        // This capture format is 4 header bytes + exactly 8 payload bytes, without DLC.
        if (hex.length != 24) return CanResult.Fault("Invalid frame length: ${hex.length} hex digits")
        val id = hex.take(8)
        if (id.toLong(16) > 0x1FFFFFFF) return CanResult.Fault("Not a 29-bit CAN identifier")
        if (id != identifier) return CanResult.Ignored
        return CanResult.Frame(id, hex.drop(8).chunked(2).map { it.toInt(16) }, s)
    }
}
