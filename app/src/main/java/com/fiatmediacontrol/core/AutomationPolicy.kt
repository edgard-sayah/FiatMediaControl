package com.fiatmediacontrol.core

data class TriggerState(
    val connected: Boolean = false,
    val suppressed: Boolean = false,
    val generation: Long = 0,
    val lastStartMs: Long = -1
)
enum class TriggerAction { NONE, START, STOP }
data class TriggerDecision(val state: TriggerState, val action: TriggerAction)

/** One start per ACL connection edge, persisted by the receiver before starting a service. */
object TriggerPolicy {
    fun event(state: TriggerState, connected: Boolean, eligible: Boolean, stopOnLoss: Boolean,
              nowMs: Long): TriggerDecision {
        if (connected == state.connected) return TriggerDecision(
            if (connected) state else state.copy(suppressed = false),
            if (!connected && stopOnLoss) TriggerAction.STOP else TriggerAction.NONE)
        val next = state.copy(connected = connected, generation = state.generation + 1,
            suppressed = if (connected) state.suppressed else false)
        if (!connected) return TriggerDecision(next, if (stopOnLoss) TriggerAction.STOP else TriggerAction.NONE)
        val cooled = state.lastStartMs < 0 || nowMs - state.lastStartMs >= 30_000
        return if (eligible && !state.suppressed && cooled)
            TriggerDecision(next.copy(lastStartMs = nowMs), TriggerAction.START)
        else TriggerDecision(next, TriggerAction.NONE)
    }
    fun canConsume(state: TriggerState, generation: Long) =
        state.connected && !state.suppressed && state.generation == generation
}

