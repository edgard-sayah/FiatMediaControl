package com.fiatmediacontrol.core

import org.junit.Assert.*
import org.junit.Test

class ButtonTrackerTest {
    private fun bytes(first: Int = 0, second: Int = 0) = listOf(first, second, 0, 160, 231, 254, 63, 32)
    @Test fun nextFiresOnceUntilRelease() {
        val tracker = ButtonTracker()
        assertEquals(MediaAction.NEXT, tracker.accept(bytes(8), 0).single().action)
        for (time in 1L..5000L) assertTrue(tracker.accept(bytes(8), time).isEmpty())
        assertTrue(tracker.accept(bytes(), 5001).isEmpty())
        assertEquals(MediaAction.NEXT, tracker.accept(bytes(8), 5002).single().action)
    }
    @Test fun previousPlayPauseAndMuteNeverRepeat() {
        listOf(16, 4, 32).forEach { mask ->
            val tracker = ButtonTracker()
            assertEquals(1, tracker.accept(bytes(mask), 0).size)
            assertTrue(tracker.accept(bytes(mask), 99999).isEmpty())
        }
    }
    @Test fun volumeRepeatsAtConfiguredBoundaries() {
        val tracker = ButtonTracker()
        assertEquals(MediaAction.VOLUME_UP, tracker.accept(bytes(128), 0).single().action)
        assertTrue(tracker.accept(bytes(128), 399).isEmpty())
        assertEquals(1, tracker.accept(bytes(128), 400).size)
        assertTrue(tracker.accept(bytes(128), 549).isEmpty())
        assertEquals(1, tracker.accept(bytes(128), 550).size)
        assertEquals(1, tracker.accept(bytes(128), 10000).size) // Never catch up with a burst.
    }
    @Test fun releaseCancelsRepeat() {
        val tracker = ButtonTracker()
        tracker.accept(bytes(64), 0)
        tracker.accept(bytes(), 200)
        assertTrue(tracker.accept(bytes(), 400).isEmpty())
        assertEquals(1, tracker.accept(bytes(64), 450).size)
        assertTrue(tracker.accept(bytes(64), 600).isEmpty())
    }
    @Test fun repetitionCanBeDisabled() {
        val tracker = ButtonTracker(repeatVolume = false)
        tracker.accept(bytes(128), 0)
        assertTrue(tracker.accept(bytes(128), 5000).isEmpty())
    }
    @Test fun mappedTrackActionDoesNotRepeatOnVolumeButton() {
        val tracker = ButtonTracker(mapOf(WheelButton.VOLUME_UP to MediaAction.NEXT))
        assertEquals(MediaAction.NEXT, tracker.accept(bytes(128), 0).single().action)
        assertTrue(tracker.accept(bytes(128), 400).isEmpty())
    }
    @Test fun secondByteMappingsAndSimultaneousPresses() {
        val tracker = ButtonTracker(mapOf(WheelButton.RIGHT_MIDDLE to MediaAction.PLAY_PAUSE, WheelButton.NEXT to MediaAction.NEXT))
        assertEquals(2, tracker.accept(bytes(8, 128), 0).size)
        assertTrue(tracker.accept(bytes(8, 128), 500).isEmpty())
        tracker.accept(bytes(8), 600)
        assertEquals(MediaAction.PLAY_PAUSE, tracker.accept(bytes(8, 128), 700).single().action)
    }
    @Test fun disabledButtonsProduceNoActions() {
        assertTrue(ButtonTracker().accept(bytes(0, 192), 0).isEmpty())
    }
    @Test fun malformedPayloadDoesNotReleaseHeldButton() {
        val tracker = ButtonTracker()
        tracker.accept(bytes(8), 0)
        assertTrue(tracker.accept(listOf(0), 1).isEmpty())
        assertTrue(tracker.accept(bytes(8), 2).isEmpty())
    }
    @Test fun resetClearsHeldButtons() {
        val tracker = ButtonTracker()
        tracker.accept(bytes(16), 0)
        tracker.reset()
        assertEquals(1, tracker.accept(bytes(16), 1).size)
    }
    @Test fun reconnectRequiresReleaseBeforeNewActions() {
        val tracker = ButtonTracker(requireInitialRelease = true)
        assertTrue(tracker.accept(bytes(8), 0).isEmpty())
        assertTrue(tracker.accept(bytes(8), 1000).isEmpty())
        tracker.accept(bytes(), 1001)
        assertEquals(MediaAction.NEXT, tracker.accept(bytes(8), 1002).single().action)
        tracker.reset()
        assertTrue(tracker.accept(bytes(8), 1003).isEmpty())
    }
    @Test fun customTiming() {
        val tracker = ButtonTracker(repeatDelay = 600, repeatInterval = 200)
        tracker.accept(bytes(64), 0)
        assertTrue(tracker.accept(bytes(64), 599).isEmpty())
        assertEquals(1, tracker.accept(bytes(64), 600).size)
        assertTrue(tracker.accept(bytes(64), 799).isEmpty())
        assertEquals(1, tracker.accept(bytes(64), 800).size)
    }
}
