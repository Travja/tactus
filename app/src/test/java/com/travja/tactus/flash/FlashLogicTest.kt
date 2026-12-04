package com.travja.tactus.flash

import com.travja.tactus.audio.Accent
import com.travja.tactus.audio.Pulse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashLogicTest {
    private val downbeat = Pulse(1.0, Accent.STRONG, isBeatStart = true, isMeasureStart = true)
    private val beat = Pulse(1.0, Accent.NORMAL, isBeatStart = true, isMeasureStart = false)
    private val sub = Pulse(0.5, Accent.SOFT, isBeatStart = false, isMeasureStart = false)
    private val mutedBeat = beat.copy(accent = Accent.MUTE)

    @Test fun `modes pick the right pulses`() {
        assertFalse(FlashLogic.matches(FlashMode.OFF, downbeat))
        assertTrue(FlashLogic.matches(FlashMode.MEASURE, downbeat))
        assertFalse(FlashLogic.matches(FlashMode.MEASURE, beat))
        assertTrue(FlashLogic.matches(FlashMode.BEAT, beat))
        assertFalse(FlashLogic.matches(FlashMode.BEAT, sub))
        assertTrue(FlashLogic.matches(FlashMode.ALL, sub))
    }

    @Test fun `muted pulses never flash`() {
        FlashMode.entries.forEach { assertFalse(FlashLogic.matches(it, mutedBeat)) }
    }

    @Test fun `flash fades over at most 90 ms`() {
        assertEquals(1f, FlashLogic.strength(0.0, 0.5), 1e-6f)
        assertEquals(0.5f, FlashLogic.strength(0.045, 0.5), 1e-6f)
        assertEquals(0f, FlashLogic.strength(0.09, 0.5), 1e-6f)
        assertEquals(0f, FlashLogic.strength(-0.01, 0.5), 1e-6f)
    }

    @Test fun `fast pulses get shorter flashes`() {
        // 0.1 s pulses: flash lasts 50 ms.
        assertEquals(0f, FlashLogic.strength(0.05, 0.1), 1e-6f)
        assertEquals(0.5f, FlashLogic.strength(0.025, 0.1), 1e-6f)
    }
}
