package com.travja.tactus.audio

import com.travja.tactus.sound.SoundSet
import com.travja.tactus.sound.SoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SequencerSilenceTest {
    private val rate = 48_000
    private val measureFrames = rate * 2 // 4/4 at 120

    /** Renders [measures] measures; returns the audio and the events. */
    private fun render(
        seq: Sequencer,
        measures: Int,
        reset: Boolean = true,
        beforeMeasure: (Int) -> Unit = {},
    ): Pair<FloatArray, List<PulseEvent>> {
        val events = mutableListOf<PulseEvent>()
        seq.onPulse = { events += it }
        if (reset) seq.reset()
        val out = FloatArray(measures * measureFrames)
        val buf = FloatArray(480)
        var pos = 0
        while (pos < out.size) {
            if (pos % measureFrames == 0) beforeMeasure(pos / measureFrames)
            seq.render(buf, buf.size)
            buf.copyInto(out, pos)
            pos += buf.size
        }
        return out to events
    }

    private fun loud(audio: FloatArray, measure: Int) =
        (measure * measureFrames until (measure + 1) * measureFrames).any { abs(audio[it]) > 0.01f }

    private fun seq() = Sequencer(rate, SoundSet.build(SoundSettings(), rate)).apply { bpm = 120.0 }

    @Test fun `plays then goes silent, repeating`() {
        val s = seq().apply { silence = SilenceProgram(playMeasures = 2, silentMeasures = 1) }
        val (audio, events) = render(s, measures = 6)
        assertEquals(listOf(true, true, false, true, true, false), (0 until 6).map { loud(audio, it) })
        // The count carries on through silent measures, reported as muted and flagged.
        assertEquals(24, events.size)
        val silentMeasure = events.subList(8, 12)
        assertTrue(silentMeasure.all { it.silent && it.pulse.accent == Accent.MUTE })
        assertTrue(events.subList(0, 8).none { it.silent })
        assertEquals((0 until 24).map { it * 24_000L }, events.map { it.frame })
    }

    @Test fun `turning it on mid-play starts with audible measures`() {
        val s = seq()
        val (audio, _) = render(s, measures = 5) { m ->
            if (m == 2) s.silence = SilenceProgram(1, 1)
        }
        assertEquals(listOf(true, true, true, false, true), (0 until 5).map { loud(audio, it) })
    }

    @Test fun `turning it off unmutes at once`() {
        val s = seq().apply { silence = SilenceProgram(1, 3) }
        val (audio, _) = render(s, measures = 4) { m ->
            if (m == 2) s.silence = null
        }
        assertEquals(listOf(true, false, true, true), (0 until 4).map { loud(audio, it) })
    }

    @Test fun `count-ins always sound and every practice run starts audible`() {
        // 1-measure phrase, 1 run per tempo, 4-count count-in at the same tempo (step reaches the goal at once).
        val s = seq().apply {
            practice = PracticeProgram(120.0, 120.0, 5.0, runsPerTempo = 1, phraseMeasures = 2, countInBeats = 4)
            silence = SilenceProgram(1, 1)
        }
        val (audio, events) = render(s, measures = 6)
        // count-in, play, silent, count-in, play, silent
        assertEquals(listOf(true, true, false, true, true, false), (0 until 6).map { loud(audio, it) })
        assertTrue(events.filter { it.pulse.isCountIn }.none { it.silent })
        assertFalse(events.first { it.index == 0 }.silent)
    }
}
