package com.example

import com.example.beeper.BeepAudioPlayer
import com.example.beeper.BeepTone
import com.example.beeper.BeeperController
import com.example.beeper.BeeperSettings
import com.example.service.BeeperForegroundService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `default interval is 5 minutes`() {
        val settings = BeeperSettings()
        assertEquals(300, settings.intervalSeconds)
        assertEquals("05:00", BeeperForegroundService.formatMinSec(settings.intervalSeconds))
        assertEquals("5 min", BeeperForegroundService.formatIntervalShort(settings.intervalSeconds))
    }

    @Test
    fun `beeper controller transitions cleanly between active, beep, and stopped`() {
        val controller = BeeperController()
        assertFalse(controller.status.value.isRunning)
        assertEquals(300, controller.status.value.intervalSeconds)

        controller.markStarted(intervalSeconds = 300, nextBeepEpochMillis = 10_000L)
        assertTrue(controller.status.value.isRunning)
        assertEquals(300, controller.status.value.remainingSeconds)

        controller.updateCountdown(remainingSeconds = 125, nextBeepEpochMillis = 10_000L, intervalSeconds = 300)
        assertEquals(125, controller.status.value.remainingSeconds)

        controller.markBeepTriggered(nowEpochMillis = 10_000L, nextBeepEpochMillis = 310_000L, intervalSeconds = 300)
        assertEquals(1, controller.status.value.beepsPlayed)
        assertTrue(controller.status.value.isBeepingNow)

        controller.clearBeepingIndicator()
        assertFalse(controller.status.value.isBeepingNow)

        controller.markStopped(intervalSeconds = 300)
        assertFalse(controller.status.value.isRunning)
        assertEquals(0, controller.status.value.beepsPlayed)
        assertEquals(300, controller.status.value.remainingSeconds)
    }

    @Test
    fun `all beep tones synthesize non-empty PCM samples`() {
        BeepTone.entries.forEach { tone ->
            val samples = BeepAudioPlayer.synthesizeTonePcm(tone, 0.8f)
            assertTrue("Expected non-empty samples for $tone", samples.isNotEmpty())
            assertTrue("Expected non-zero amplitude for $tone", samples.any { it != 0.toShort() })
        }
    }

    @Test
    fun `time formatter produces mm ss strings`() {
        assertEquals("05:00", BeeperForegroundService.formatMinSec(300))
        assertEquals("00:09", BeeperForegroundService.formatMinSec(9))
        assertEquals("00:00", BeeperForegroundService.formatMinSec(-1))
    }

    @Test
    fun `tone lookup falls back to classic beep`() {
        assertEquals(BeepTone.SOFT_CHIME, BeepTone.fromId("soft_chime"))
        assertEquals(BeepTone.CLASSIC_BEEP, BeepTone.fromId("unknown_id"))
        assertEquals(BeepTone.CLASSIC_BEEP, BeepTone.fromId(null))
    }

    @Test
    fun `wav builder creates valid RIFF WAVE header and payload`() {
        val samples = BeepAudioPlayer.synthesizeTonePcm(
            tone = BeepTone.CLASSIC_BEEP,
            volume = 1.0f,
            trailingSilenceMs = 200,
        )
        val wav = BeepAudioPlayer.buildWavBytes(samples, BeepAudioPlayer.SAMPLE_RATE)
        assertEquals('R'.code.toByte(), wav[0])
        assertEquals('I'.code.toByte(), wav[1])
        assertEquals('F'.code.toByte(), wav[2])
        assertEquals('F'.code.toByte(), wav[3])
        assertEquals('W'.code.toByte(), wav[8])
        assertEquals('A'.code.toByte(), wav[9])
        assertEquals('V'.code.toByte(), wav[10])
        assertEquals('E'.code.toByte(), wav[11])
        assertEquals(44 + samples.size * 2, wav.size)
    }
}
