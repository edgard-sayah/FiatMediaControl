package com.fiatmediacontrol.core

import org.junit.Assert.*
import org.junit.Test

class AutomationPolicyTest {
    @Test fun startsOnlyOncePerConnectionEdge() {
        val first = TriggerPolicy.event(TriggerState(), true, true, true, 100)
        assertEquals(TriggerAction.START, first.action)
        assertEquals(TriggerAction.NONE, TriggerPolicy.event(first.state, true, true, true, 90000).action)
    }
    @Test fun disconnectStopsAndInvalidatesQueuedStart() {
        val first = TriggerPolicy.event(TriggerState(), true, true, true, 100)
        val gone = TriggerPolicy.event(first.state, false, true, true, 200)
        assertEquals(TriggerAction.STOP, gone.action)
        assertFalse(TriggerPolicy.canConsume(gone.state, first.state.generation))
    }
    @Test fun disconnectedEventStopsEvenWhenConnectWasNotObserved() {
        assertEquals(TriggerAction.STOP, TriggerPolicy.event(TriggerState(), false, true, true, 100).action)
    }
    @Test fun optionalDisconnectionDoesNotStopSession() {
        assertEquals(TriggerAction.NONE, TriggerPolicy.event(TriggerState(connected = true), false, true, false, 100).action)
    }
    @Test fun manualStopSuppressesDuplicateStartsUntilDisconnect() {
        val stopped = TriggerState(connected = true, suppressed = true, lastStartMs = 0)
        assertEquals(TriggerAction.NONE, TriggerPolicy.event(stopped, true, true, true, 60000).action)
        assertFalse(TriggerPolicy.canConsume(stopped, stopped.generation))
        val disconnected = TriggerPolicy.event(stopped, false, true, true, 60000).state
        assertFalse(disconnected.suppressed)
        assertEquals(TriggerAction.START, TriggerPolicy.event(disconnected, true, true, true, 60001).action)
    }
    @Test fun reconnectFlappingIsRateLimitedWithoutSchedulingRetries() {
        val first = TriggerPolicy.event(TriggerState(), true, true, true, 100).state
        val off = TriggerPolicy.event(first, false, true, true, 200).state
        val flap = TriggerPolicy.event(off, true, true, true, 300)
        assertEquals(TriggerAction.NONE, flap.action)
        assertEquals(TriggerAction.NONE, TriggerPolicy.event(flap.state, true, true, true, 60000).action)
        val offAgain = TriggerPolicy.event(flap.state, false, true, true, 60001).state
        assertEquals(TriggerAction.START, TriggerPolicy.event(offAgain, true, true, true, 60002).action)
    }
    @Test fun disabledBackgroundConsumesEdgeWithoutStarting() {
        val disabled = TriggerPolicy.event(TriggerState(), true, false, false, 0)
        assertEquals(TriggerAction.NONE, disabled.action)
        assertTrue(disabled.state.connected)
    }
    @Test fun staleGenerationsNeverStart() {
        val state = TriggerState(connected = true, generation = 8)
        assertFalse(TriggerPolicy.canConsume(state, 7))
        assertTrue(TriggerPolicy.canConsume(state, 8))
    }
}
