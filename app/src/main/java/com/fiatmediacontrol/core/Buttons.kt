package com.fiatmediacontrol.core

enum class MediaAction(val label: String) {
    NONE("Disabled"), VOLUME_UP("Volume up"), VOLUME_DOWN("Volume down"),
    PREVIOUS("Previous track"), NEXT("Next track"), PLAY_PAUSE("Play / pause"), MUTE("Toggle mute")
}

enum class WheelButton(val label: String, val byteIndex: Int, val mask: Int, val defaultAction: MediaAction) {
    VOLUME_UP("Volume up · confirmed", 0, 0x80, MediaAction.VOLUME_UP),
    VOLUME_DOWN("Volume down · confirmed", 0, 0x40, MediaAction.VOLUME_DOWN),
    PREVIOUS("Previous track", 0, 0x10, MediaAction.PREVIOUS),
    NEXT("Next track", 0, 0x08, MediaAction.NEXT),
    LEFT_MIDDLE("Left middle", 0, 0x04, MediaAction.PLAY_PAUSE),
    RIGHT_MIDDLE("Right middle", 1, 0x80, MediaAction.NONE),
    MUTE("Mute", 0, 0x20, MediaAction.MUTE),
    VOICE("Voice button", 1, 0x40, MediaAction.NONE)
}

data class ButtonEvent(val button: WheelButton, val action: MediaAction)

/** Repeats require fresh matching frames; missing traffic can never keep raising volume. */
class ButtonTracker(
    private val mappings: Map<WheelButton, MediaAction> = WheelButton.entries.associateWith { it.defaultAction },
    private val repeatVolume: Boolean = true,
    private val repeatDelay: Long = 400,
    private val repeatInterval: Long = 150,
    private val requireInitialRelease: Boolean = false
) {
    private var armed = !requireInitialRelease
    private val active = mutableSetOf<WheelButton>()
    private val nextRepeat = mutableMapOf<WheelButton, Long>()
    fun reset() { active.clear(); nextRepeat.clear(); armed = !requireInitialRelease }
    fun pressed(payload: List<Int>): Set<WheelButton> =
        if (payload.size != 8) emptySet() else WheelButton.entries.filter {
            payload[it.byteIndex] and it.mask != 0
        }.toSet()

    fun accept(payload: List<Int>, now: Long): List<ButtonEvent> {
        if (payload.size != 8) return emptyList()
        if (!armed) {
            if (payload[0] == 0 && payload[1] == 0) armed = true
            return emptyList()
        }
        val down = pressed(payload)
        val events = mutableListOf<ButtonEvent>()
        for (button in WheelButton.entries) {
            if (button !in down) { active.remove(button); nextRepeat.remove(button); continue }
            val action = mappings[button] ?: MediaAction.NONE
            val isVolume = action == MediaAction.VOLUME_UP || action == MediaAction.VOLUME_DOWN
            if (active.add(button)) {
                nextRepeat[button] = now + repeatDelay
                if (action != MediaAction.NONE) events.add(ButtonEvent(button, action))
            } else if (repeatVolume && isVolume && now >= (nextRepeat[button] ?: Long.MAX_VALUE)) {
                nextRepeat[button] = now + repeatInterval
                events.add(ButtonEvent(button, action))
            }
        }
        return events
    }
}
