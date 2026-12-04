package com.fiatmediacontrol.core

import org.junit.Assert.*
import org.junit.Test
import java.util.ArrayDeque

class ElmProtocolTest {
    private class FakeLink(val silent: String = "?", val failCommand: String = "", val missingPrompt: Boolean = false,
                           val initiallyIdle: Boolean = false) : ElmLink {
        val writes = mutableListOf<String>()
        val tokens = ArrayDeque<SerialToken>()
        override fun writeAscii(text: String) {
            writes.add(text)
            if (initiallyIdle && text == " " && writes.size == 1) return
            val command = text.trim()
            if (command == "ATMA") return
            val response = when {
                command == failCommand && command.isNotEmpty() -> "?"
                text == " " -> "STOPPED"
                command == "ATCSM1" -> silent
                command == "ATZ" || command == "ATI" -> "ELM327 v1.5"
                else -> "OK"
            }
            if (text != " ") tokens.add(SerialToken.Line(command)) // Echo is legal before ATE0.
            tokens.add(SerialToken.Line(response))
            if (!missingPrompt) tokens.add(SerialToken.Prompt)
        }
        override fun nextToken(timeoutMs: Long): SerialToken? = tokens.poll()
    }
    private fun commands() = CommandPolicy.startup(CommandPolicy.DEFAULT, "06284000")
    @Test fun startupUsesExactCommandsAndCarriageReturns() {
        val link = FakeLink()
        val elm = ElmProtocol(link, {}, 20)
        elm.synchronize()
        assertEquals(SilentSupport.UNSUPPORTED, elm.initialize(commands()))
        assertFalse(link.writes.contains("ATMA\r")) // Monitoring is a separate, non-prompt command.
        elm.startMonitoring()
        assertEquals(listOf(" ") + commands().dropLast(1).map { "$it\r" } + listOf("ATCSM1\r", "ATMA\r"), link.writes)
        assertTrue(link.writes.contains("ATPBE00A\r"))
        assertFalse(link.writes.any { it.contains("ATPB600A") || it.contains(';') })
    }
    @Test fun okIsOnlyReportedSupportNotElectricalVerification() {
        val elm = ElmProtocol(FakeLink("OK"), {}, 20)
        elm.synchronize()
        assertEquals(SilentSupport.REPORTED_ONLY, elm.initialize(commands()))
    }
    @Test fun failedInitializationNeverStartsMonitorOrSendsNextCommand() {
        val link = FakeLink(failCommand = "ATPBE00A")
        val elm = ElmProtocol(link, {}, 20)
        elm.synchronize()
        assertThrows(ElmFailure::class.java) { elm.initialize(commands()) }
        assertEquals("ATPBE00A\r", link.writes.last())
    }
    @Test fun missingPromptPreventsAllStartupCommands() {
        val link = FakeLink(missingPrompt = true)
        val elm = ElmProtocol(link, {}, 10)
        assertThrows(ElmFailure::class.java) { elm.synchronize() }
        assertEquals(listOf(" ", "ATI\r"), link.writes)
    }
    @Test fun idleAdapterSynchronizesWithLocalIdentityQuery() {
        val link = FakeLink(initiallyIdle = true)
        val elm = ElmProtocol(link, {}, 10)
        elm.synchronize()
        assertEquals(listOf(" ", "ATI\r"), link.writes)
        assertEquals(SilentSupport.UNSUPPORTED, elm.initialize(commands()))
    }
    @Test fun cannotBlindlyWriteDuringMonitoring() {
        val link = FakeLink()
        val elm = ElmProtocol(link, {}, 20)
        elm.synchronize(); elm.initialize(commands()); elm.startMonitoring()
        val count = link.writes.size
        assertThrows(IllegalStateException::class.java) { elm.startMonitoring() }
        assertEquals(count, link.writes.size)
    }
    @Test fun recoveryRequiresAnObservedPrompt() {
        val link = FakeLink()
        val elm = ElmProtocol(link, {}, 20)
        elm.synchronize(); elm.initialize(commands()); elm.startMonitoring()
        link.tokens.add(SerialToken.Line("BUFFER FULL"))
        elm.next(1)
        assertThrows(IllegalStateException::class.java) { elm.startMonitoring() }
        link.tokens.add(SerialToken.Prompt)
        elm.next(1); elm.startMonitoring()
        assertEquals(2, link.writes.count { it == "ATMA\r" })
    }
    @Test fun stopUsesSpaceNeverBareCarriageReturn() {
        val link = FakeLink()
        val elm = ElmProtocol(link, {}, 20)
        elm.synchronize(); elm.initialize(commands()); elm.startMonitoring(); elm.stopMonitoring()
        assertEquals(" ", link.writes.last())
        assertFalse(link.writes.contains("\r"))
    }
    @Test fun unexpectedSilentResponseIsFatal() {
        val elm = ElmProtocol(FakeLink("CAN ERROR"), {}, 20)
        elm.synchronize()
        assertThrows(ElmFailure::class.java) { elm.initialize(commands()) }
    }
    @Test fun constrainedEditorRejectsDangerousOrChangedCommands() {
        listOf("0100", "ATSH06284000", "ATCSM0", "ATPB600A", "ATSP0", "ATMA;0100", "ATFCSD300000").forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) {
                CommandPolicy.startup(CommandPolicy.DEFAULT.replace("ATPBE00A", bad), "06284000")
            }
            assertFalse(bad, CommandPolicy.isAllowedWireCommand(bad))
        }
    }
    @Test fun constrainedEditorAllowsSpacingOutputAndFilterChanges() {
        val custom = CommandPolicy.DEFAULT.replace("ATL1", "ATL0").replace("ATS1", "ATS0").replace("06284000", "06284001")
        assertEquals(12, CommandPolicy.startup(custom, "06284001").size)
    }
    @Test fun invalidFiltersAndMismatchedFilterRejected() {
        listOf("000000000", "FFFFFFFF", "0628400", "0628400G", "06284000\r0100").forEach {
            assertThrows(IllegalArgumentException::class.java) { CommandPolicy.identifier(it) }
        }
        assertThrows(IllegalArgumentException::class.java) { CommandPolicy.startup(CommandPolicy.DEFAULT, "06284001") }
    }
}
