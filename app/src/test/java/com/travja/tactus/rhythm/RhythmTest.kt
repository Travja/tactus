package com.travja.tactus.rhythm

import com.travja.tactus.audio.Accent.MUTE
import com.travja.tactus.audio.Accent.NORMAL
import com.travja.tactus.audio.Accent.SOFT
import com.travja.tactus.audio.Accent.STRONG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RhythmTest {
    @Test fun `default groupings`() {
        assertEquals(listOf(1, 1, 1, 1), Groupings.default(4, 4))
        assertEquals(listOf(3, 3), Groupings.default(6, 8))
        assertEquals(listOf(3, 3, 3, 3), Groupings.default(12, 8))
        assertEquals(listOf(2, 2, 3), Groupings.default(7, 8))
        assertEquals(listOf(2, 3), Groupings.default(5, 8))
        assertEquals(listOf(1, 1, 1), Groupings.default(3, 8))
    }

    @Test fun `grouping options include alternatives`() {
        val opts = Groupings.options(7, 8)
        assertEquals(listOf(2, 2, 3), opts[0])
        assertTrue(listOf(3, 2, 2) in opts)
        assertTrue(listOf(2, 3, 2) in opts)
        assertTrue(List(7) { 1 } in opts)
    }

    @Test fun `six eight is two dotted-quarter beats`() {
        val r = Rhythm.of(6, 8)
        assertEquals("♩.", r.tempoNoteLabel)
        assertEquals(listOf(1.0, 1.0), r.pulses().map { it.duration })
    }

    @Test fun `six eight with eighths is two beats of three`() {
        val r = Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3))
        val p = r.pulses()
        assertEquals(6, p.size)
        p.forEach { assertEquals(1.0 / 3, it.duration, 1e-12) }
        assertEquals(listOf(STRONG, SOFT, SOFT, NORMAL, SOFT, SOFT), p.map { it.accent })
        assertEquals(listOf(0, 0, 0, 1, 1, 1), p.map { it.beatIndex })
        assertEquals("8ths", r.subdivisionLabel(Subdivision.PerBeat(3)))
        assertEquals("Duplets", r.subdivisionLabel(Subdivision.PerBeat(2)))
        assertEquals("16ths", r.subdivisionLabel(Subdivision.PerBeat(6)))
    }

    @Test fun `six eight counted in eighths`() {
        val r = Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3)).withTempoPerUnit(true)
        assertEquals("♪", r.tempoNoteLabel)
        r.pulses().forEach { assertEquals(1.0, it.duration, 1e-12) }
    }

    @Test fun `four four triplets`() {
        val r = Rhythm.of(4, 4).withSubdivision(Subdivision.PerBeat(3))
        assertEquals("Triplets", r.subdivisionLabel(Subdivision.PerBeat(3)))
        assertEquals("8ths", r.subdivisionLabel(Subdivision.PerBeat(2)))
        assertEquals("16ths", r.subdivisionLabel(Subdivision.PerBeat(4)))
        assertEquals(12, r.pulses().size)
        assertEquals(4.0, r.pulses().sumOf { it.duration }, 1e-12)
        assertFalse(r.canToggleTempoUnit)
    }

    @Test fun `seven eight counts eighths with uneven beats`() {
        val r = Rhythm.of(7, 8)
        assertTrue(r.tempoPerUnit)
        assertEquals("♪", r.tempoNoteLabel)
        assertEquals(listOf(2.0, 2.0, 3.0), r.pulses().map { it.duration })
        val each = r.withSubdivision(Subdivision.PerUnit)
        assertEquals(7, each.pulses().size)
        assertEquals(listOf(STRONG, SOFT, NORMAL, SOFT, NORMAL, SOFT, SOFT), each.pulses().map { it.accent })
    }

    @Test fun `switching to uneven grouping converts subdivisions`() {
        val r = Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3)).withTimeSignature(listOf(2, 2, 3), 8)
        assertEquals(Subdivision.PerUnit, r.subdivision)
        val back = r.withTimeSignature(listOf(3, 3), 8)
        assertEquals(Subdivision.PerBeat(3), back.subdivision)
    }

    @Test fun `accent edits persist until the structure changes`() {
        val r = Rhythm.of(4, 4).withAccent(2, MUTE)
        assertEquals(listOf(STRONG, NORMAL, MUTE, NORMAL), r.pulses().map { it.accent })
        assertEquals(MUTE, r.withTempoPerUnit(true).pulses()[2].accent)
        assertNull(r.withSubdivision(Subdivision.PerBeat(2)).accents)
    }

    @Test fun `note names`() {
        assertEquals("♩", Notation.noteName(4, 1))
        assertEquals("♩.", Notation.noteName(8, 3))
        assertEquals("♪.", Notation.noteName(16, 3))
        assertEquals("dotted half", Notation.noteName(8, 6))
        assertEquals("half", Notation.noteName(4, 2))
        assertEquals("dotted 16th", Notation.noteName(32, 3))
        assertEquals("5×♪", Notation.noteName(8, 5))
    }

}
