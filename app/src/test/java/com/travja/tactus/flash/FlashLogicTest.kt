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
    private val countIn = beat.copy(isCountIn = true, isBeatStart = true)

    @Test fun `modes pick the right pulses`() {
        assertFalse(FlashLogic.matches(FlashMode.OFF, downbeat))
        assertTrue(FlashLogic.matches(FlashMode.MEASURE, downbeat))
        assertFalse(FlashLogic.matches(FlashMode.MEASURE, beat))
        assertTrue(FlashLogic.matches(FlashMode.BEAT, beat))
        assertFalse(FlashLogic.matches(FlashMode.BEAT, sub))
        assertTrue(FlashLogic.matches(FlashMode.ALL, sub))
    }

    @Test fun `muted pulses never flash, count-ins always do`() {
        FlashMode.entries.forEach { assertFalse(FlashLogic.matches(it, mutedBeat)) }
        assertTrue(FlashLogic.matches(FlashMode.MEASURE, countIn))
        assertFalse(FlashLogic.matches(FlashMode.OFF, countIn))
    }

    @Test fun `flash holds then eases out over its length`() {
        // 200 ms flash on a 1 s pulse: full for 80 ms, then fades to 0 at 200 ms.
        assertEquals(1f, FlashLogic.strength(0.0, 1.0, 0.2), 1e-6f)
        assertEquals(1f, FlashLogic.strength(0.079, 1.0, 0.2), 1e-6f)
        assertEquals(0.25f, FlashLogic.strength(0.14, 1.0, 0.2), 1e-6f)
        assertEquals(0f, FlashLogic.strength(0.2, 1.0, 0.2), 1e-6f)
        assertEquals(0f, FlashLogic.strength(-0.01, 1.0, 0.2), 1e-6f)
    }

    @Test fun `fast pulses get shorter flashes`() {
        // 0.1 s pulses: a 200 ms flash is cut to 70 ms.
        assertEquals(0f, FlashLogic.strength(0.07, 0.1, 0.2), 1e-6f)
        assertTrue(FlashLogic.strength(0.06, 0.1, 0.2) > 0f)
    }
}
