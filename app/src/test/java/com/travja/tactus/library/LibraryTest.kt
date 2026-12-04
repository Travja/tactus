package com.travja.tactus.library

import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.settings.SavedSettings
import com.travja.tactus.settings.SettingsCodec
import com.travja.tactus.sound.SoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    private fun preset(id: String, bpm: Int = 120, rhythm: Rhythm = Rhythm.of(4, 4)) =
        Preset(id, "Song $id", bpm, rhythm, SoundSettings(), PracticeSettings())

    @Test fun `summary describes tempo, meter and subdivision`() {
        assertEquals("♩ = 120 · 4/4 · Beat", preset("a").summary)
        val compound = preset("b", 72, Rhythm.of(6, 8).withSubdivision(Subdivision.PerBeat(3)))
        assertEquals("♩. = 72 · 6/8 (3+3) · 8ths", compound.summary)
    }

    @Test fun `matches detects edits`() {
        val p = preset("a")
        assertTrue(p.matches(120, Rhythm.of(4, 4), SoundSettings(), PracticeSettings()))
        assertFalse(p.matches(121, Rhythm.of(4, 4), SoundSettings(), PracticeSettings()))
        assertFalse(p.matches(120, Rhythm.of(3, 4), SoundSettings(), PracticeSettings()))
    }

    @Test fun `deleting a preset removes it from setlists`() {
        val lib = Library()
            .addPreset(preset("a")).addPreset(preset("b"))
            .addSetlist(Setlist("s", "Set", listOf("a", "b", "a")))
            .deletePreset("a")
        assertNull(lib.preset("a"))
        assertEquals(listOf("b"), lib.setlist("s")!!.presetIds)
    }

    @Test fun `songs skip missing presets`() {
        val lib = Library().addPreset(preset("a")).addSetlist(Setlist("s", "Set", listOf("a", "gone", "a")))
        assertEquals(listOf("a", "a"), lib.songs(lib.setlist("s")!!).map { it.id })
    }

    @Test fun `setlist songs can be added, moved and removed`() {
        var s = Setlist("s", "Set").withSongAdded("a").withSongAdded("b").withSongAdded("c")
        s = s.withSongMoved(2, 0)
        assertEquals(listOf("c", "a", "b"), s.presetIds)
        assertEquals(s, s.withSongMoved(0, 5))
        assertEquals(listOf("c", "b"), s.withSongRemoved(1).presetIds)
    }

    @Test fun `library is saved with the settings`() {
        val lib = Library().addPreset(preset("a")).addSetlist(Setlist("s", "Set", listOf("a")))
        val saved = SavedSettings(library = lib, loadedPresetId = "a", setlistPosition = SetlistPosition("s", 0))
        assertEquals(saved, SettingsCodec.decode(SettingsCodec.encode(saved)))
    }
}
