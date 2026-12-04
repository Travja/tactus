package com.travja.tactus.audio

import com.travja.tactus.sound.SoundSet
import com.travja.tactus.sound.SoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

private fun sounds(settings: SoundSettings = SoundSettings()) = SoundSet.build(settings, 48_000)

class SequencerTest {
    private val rate = 48_000

    /** Renders [frames] frames in awkward chunk sizes and returns every pulse event. */
    private fun run(seq: Sequencer, frames: Int, chunk: Int = 192): List<PulseEvent> {
        val events = mutableListOf<PulseEvent>()
        seq.onPulse = { events += it }
        seq.reset()
        val buf = FloatArray(chunk)
        var done = 0
        while (done < frames) {
            val n = minOf(chunk, frames - done)
            seq.render(buf, n)
            done += n
        }
        return events
    }

    @Test fun `quarter notes at 120 land exactly every half second`() {
        val seq = Sequencer(rate, sounds()).apply { bpm = 120.0 }
        val events = run(seq, frames = rate * 60) // one minute
        assertEquals(120, events.size)
        events.forEachIndexed { i, e -> assertEquals(i * 24_000L, e.frame) }
    }

    @Test fun `no drift with tempos that do not divide the sample rate`() {
        val seq = Sequencer(rate, sounds()).apply { bpm = 137.0 }
        val events = run(seq, frames = rate * 600, chunk = 251) // ten minutes
        val framesPerBeat = rate * 60.0 / 137.0
        events.forEachIndexed { i, e ->
            assertEquals("pulse $i", ceil(i * framesPerBeat - 1e-6).toLong(), e.frame)
        }
    }

    @Test fun `triplet subdivisions are evenly spaced`() {
        val third = 1.0 / 3
        val pattern = Pattern(List(6) { i ->
            Pulse(third, if (i % 3 == 0) Accent.NORMAL else Accent.SOFT, i % 3 == 0, i == 0)
        })
        val seq = Sequencer(rate, sounds()).apply { bpm = 60.0; this.pattern = pattern }
        val events = run(seq, frames = rate * 10)
        assertEquals(30, events.size)
        events.forEachIndexed { i, e -> assertEquals(i * 16_000L, e.frame) }
        assertEquals((0 until 30).map { it % 6 }, events.map { it.index })
    }

    @Test fun `tempo change takes effect at the next pulse`() {
        val seq = Sequencer(rate, sounds()).apply { bpm = 120.0 }
        val events = mutableListOf<PulseEvent>()
        seq.onPulse = { events += it; if (events.size == 2) seq.bpm = 60.0 }
        seq.reset()
        val buf = FloatArray(rate * 4)
        seq.render(buf, buf.size)
        // Pulse 0 at 0, pulse 1 at 24000 (120 bpm); the change is read when pulse 1 is scheduled.
        assertEquals(listOf(0L, 24_000L, 72_000L, 120_000L, 168_000L), events.map { it.frame })
    }

    @Test fun `layer volume scales the output and zero volume is silent`() {
        fun peak(settings: SoundSettings): Float {
            val seq = Sequencer(rate, sounds(settings)).apply { bpm = 60.0 }
            seq.reset()
            val buf = FloatArray(rate / 2)
            seq.render(buf, buf.size)
            return buf.maxOf { kotlin.math.abs(it) }
        }
        val base = SoundSettings()
        val full = peak(base.copy(accent = base.accent.copy(volume = 1f)))
        val half = peak(base.copy(accent = base.accent.copy(volume = 0.5f)))
        assertEquals(full * 0.25f, half, 1e-4f)
        assertEquals(0f, peak(base.copy(accent = base.accent.copy(volume = 0f))))
    }

    @Test fun `output contains audio at each click and silence between`() {
        val seq = Sequencer(rate, sounds()).apply { bpm = 120.0 }
        seq.reset()
        val buf = FloatArray(rate)
        seq.render(buf, buf.size)
        assertTrue(buf.slice(0 until 1000).any { it != 0f })
        assertTrue(buf.slice(10_000 until 23_999).all { it == 0f })
        assertTrue(buf.slice(24_000 until 25_000).any { it != 0f })
    }
}

class SequencerPatternSwitchTest {
    private val rate = 48_000

    @Test fun `structural change waits for the next beat and keeps the beat count`() {
        val quarters = Pattern.simple(4)
        val eighths = Pattern(List(8) { i ->
            Pulse(0.5, Accent.NORMAL, i % 2 == 0, i == 0, beatIndex = i / 2)
        })
        val seq = Sequencer(rate, sounds()).apply { bpm = 60.0; pattern = eighths }
        val events = mutableListOf<PulseEvent>()
        seq.onPulse = { e ->
            events += e
            if (events.size == 4) seq.pattern = quarters // just played beat 1's off-beat
        }
        seq.reset()
        val buf = FloatArray(rate * 4)
        seq.render(buf, buf.size)
        // Eighths at 0, .5, 1, 1.5 s, then quarters from beat 2 (index 2) at 2 s and 3 s.
        assertEquals(listOf(0L, 24_000L, 48_000L, 72_000L, 96_000L, 144_000L), events.map { it.frame })
        assertEquals(listOf(0, 1, 2, 3, 2, 3), events.map { it.index })
    }
}

class SequencerLookaheadTest {
    private val rate = 48_000

    private fun render(lookahead: Int, sub: Int): Pair<FloatArray, List<PulseEvent>> {
        val pattern = Pattern(List(4 * sub) { i ->
            Pulse(1.0 / sub, if (i == 0) Accent.STRONG else Accent.SOFT, i % sub == 0, i == 0, beatIndex = i / sub)
        })
        val seq = Sequencer(rate, SoundSet.build(SoundSettings(), rate), lookaheadFrames = lookahead)
        seq.bpm = 133.0
        seq.pattern = pattern
        val events = mutableListOf<PulseEvent>()
        seq.onPulse = { events += it }
        seq.reset()
        val out = FloatArray(rate * 5)
        val chunk = 192
        var done = 0
        while (done < out.size) {
            val buf = FloatArray(chunk)
            val n = minOf(chunk, out.size - done)
            seq.render(buf, n)
            System.arraycopy(buf, 0, out, done, n)
            done += n
        }
        return out to events
    }

    @Test fun `lookahead changes when pulses are reported, not what you hear`() {
        val (plain, plainEvents) = render(lookahead = 0, sub = 4)
        val (ahead, aheadEvents) = render(lookahead = 9_600, sub = 4)
        assertTrue(plain.contentEquals(ahead))
        // The lookahead version has reported pulses up to 0.2 s past the end.
        assertEquals(plainEvents, aheadEvents.take(plainEvents.size))
        assertTrue(aheadEvents.size > plainEvents.size)
        assertTrue(aheadEvents.last().frame < rate * 5 + 9_600)
    }
}
