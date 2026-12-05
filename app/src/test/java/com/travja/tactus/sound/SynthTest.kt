package com.travja.tactus.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SynthTest {
    @Test fun `every sound at every pitch is clean and normalized`() {
        for (type in SoundType.entries) for (pitch in Pitch.entries) {
            val name = "$type/$pitch"
            val s = Synth.render(type, pitch, 48_000)
            assertTrue("$name too short", s.size > 48_000 * 0.02)
            val maxSeconds = if (type == SoundType.COWBELL) 0.7 else 0.3 // a real bell rings; lower pitch plays it slower
            assertTrue("$name too long", s.size <= 48_000 * maxSeconds)
            assertTrue("$name has NaN", s.all { it.isFinite() })
            assertEquals("$name peak", 0.9f * Synth.loudnessTrim(type), s.maxOf { abs(it) }, 1e-4f)
            assertEquals("$name starts silent (no pop)", 0f, s[0], 0f)
            assertTrue("$name ends quietly", s.takeLast(10).all { abs(it) < 0.05f })
        }
    }

    @Test fun `rendering is deterministic`() {
        val a = Synth.render(SoundType.HIHAT, Pitch.MID, 48_000)
        val b = Synth.render(SoundType.HIHAT, Pitch.MID, 48_000)
        assertTrue(a.contentEquals(b))
    }
}
