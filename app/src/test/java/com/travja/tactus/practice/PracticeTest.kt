package com.travja.tactus.practice

import com.travja.tactus.audio.Pattern
import com.travja.tactus.audio.PracticeProgram
import com.travja.tactus.audio.PulseEvent
import com.travja.tactus.audio.Sequencer
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.sound.SoundSet
import com.travja.tactus.sound.SoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

class PracticeTest {
    private val rate = 48_000

    private fun run(program: PracticeProgram, pattern: Pattern, seconds: Int): List<PulseEvent> {
        val seq = Sequencer(rate, SoundSet.build(SoundSettings(), rate))
        seq.pattern = pattern
        seq.practice = program
        val events = mutableListOf<PulseEvent>()
        seq.onPulse = { events += it }
        seq.reset()
        val buf = FloatArray(997)
        repeat(rate * seconds / buf.size) { seq.render(buf, buf.size) }
        return events
    }

    @Test fun `count-in, runs and tempo steps happen in order on exact frames`() {
        // 60 -> 70 BPM in one step, 2 runs per tempo, 1 measure of 2 beats, 2-count count-in.
        val events = run(PracticeProgram(60.0, 70.0, 10.0, 2, 1, 2), Pattern.simple(2), seconds = 30)

        // Each run is 2 count-in clicks then 2 beats. Two runs at 60, then runs at 70 forever.
        val expectedBpm = List(8) { 60.0 } + List(8) { 70.0 } + List(8) { 70.0 }
        assertEquals(expectedBpm, events.take(24).map { it.bpm })
        assertEquals(List(6) { listOf(1, 2, 0, 0) }.flatten(), events.take(24).map { it.practice!!.countIn })
        assertEquals(List(6) { listOf(0, 0, 1, 1) }.flatten(), events.take(24).map { it.practice!!.measure })
        assertEquals(listOf(1, 1, 1, 1, 2, 2, 2, 2), events.take(8).map { it.practice!!.run })
        assertEquals(listOf(-1, -1, 0, 1), events.take(4).map { it.index })
        assertTrue(events.take(4).all { it.pulse.isCountIn == (it.index == -1) })

        // Frames: 8 beats at 60 BPM (48000 frames each), then beats at 70 BPM.
        val per70 = rate * 60.0 / 70
        val expectedFrames = List(8) { it * 48_000L } + List(16) { ceil(8 * 48_000 + it * per70 - 1e-6).toLong() }
        assertEquals(expectedFrames, events.take(24).map { it.frame })
    }

    @Test fun `goal is reached after the runs at the goal tempo, then it keeps going`() {
        val events = run(PracticeProgram(60.0, 70.0, 10.0, 2, 1, 2), Pattern.simple(2), seconds = 30)
        // Runs at 70 are events 8..15; the flag shows from the next count-in on.
        assertFalse(events.take(16).any { it.practice!!.goalReached })
        assertTrue(events.drop(16).all { it.practice!!.goalReached })
        assertTrue(events.drop(16).all { it.bpm == 70.0 })
    }

    @Test fun `no count-in when set to zero`() {
        val events = run(PracticeProgram(100.0, 110.0, 5.0, 1, 2, 0), Pattern.simple(3), seconds = 10)
        assertTrue(events.none { it.pulse.isCountIn })
        // 2 measures of 3 beats per tempo: 100, 105, 110.
        assertEquals(List(6) { 100.0 } + List(6) { 105.0 } + List(6) { 110.0 }, events.take(18).map { it.bpm })
    }

    @Test fun `settings list tempos and estimate duration`() {
        val s = PracticeSettings(startBpm = 80, goalBpm = 120, stepBpm = 15, runsPerTempo = 2, phraseMeasures = 4, countInBeats = 4)
        assertEquals(listOf(80, 95, 110, 120), s.tempos())
        val expected = listOf(80, 95, 110, 120).sumOf { 2 * (4 + 16) * 60.0 / it }
        assertEquals(expected, s.secondsToGoal(Rhythm.of(4, 4)), 1e-9)
        assertEquals(listOf(100), PracticeSettings(startBpm = 100, goalBpm = 100).tempos())
    }

    @Test fun `normalizing keeps the goal at or above the start`() {
        val s = PracticeSettings(startBpm = 130, goalBpm = 120, stepBpm = 0, runsPerTempo = 0).normalized(20, 400)
        assertEquals(130, s.goalBpm)
        assertEquals(1, s.stepBpm)
        assertEquals(1, s.runsPerTempo)
    }
}
