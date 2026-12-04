package com.fiatmediacontrol.core

/** Deliberately a constrained editor, never an arbitrary ELM terminal. */
object CommandPolicy {
    const val DEFAULT = "ATZ\nATI\nATE0\nATL1\nATH1\nATS1\nATCAF0\nATPBE00A\nATM0\nATTPB\nATCRA06284000\nATMA"
    fun identifier(value: String): String {
        val id = value.trim().uppercase().removePrefix("0X")
        require(id.matches(Regex("[0-9A-F]{8}")) && id.toLong(16) <= 0x1FFFFFFF) {
            "CAN filter must be eight hex digits in the 29-bit range."
        }
        return id
    }
    fun startup(text: String, filter: String): List<String> {
        val id = identifier(filter)
        val commands = text.lines().filter { it.isNotBlank() }.map { it.trim().uppercase() }
        val expected = DEFAULT.lines()
        require(commands.size == expected.size) { "Keep the 12 startup commands, one command per line." }
        commands.forEachIndexed { index, command ->
            val valid = when (index) {
                3 -> command == "ATL0" || command == "ATL1"
                5 -> command == "ATS0" || command == "ATS1"
                10 -> command == "ATCRA$id"
                else -> command == expected[index]
            }
            require(valid) { "Unsupported command at line ${index + 1}. Only ATL0/1, ATS0/1 and the CAN filter may change." }
        }
        return commands
    }
    fun isAllowedWireCommand(command: String): Boolean =
        command in DEFAULT.lines() || command in setOf("ATL0", "ATS0", "ATCSM1") ||
            (command.startsWith("ATCRA") && runCatching { identifier(command.removePrefix("ATCRA")) }.isSuccess)
}
