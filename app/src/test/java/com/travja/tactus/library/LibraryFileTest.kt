package com.travja.tactus.library

import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.sound.SoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LibraryFileTest {
    private fun preset(id: String, bpm: Int = 100) = Preset(id, "Song $id", bpm, Rhythm.of(4, 4), SoundSettings(), PracticeSettings())

    private val lib = Library(
        presets = listOf(preset("a"), preset("b"), preset("c")),
        setlists = listOf(Setlist("s", "Gig", listOf("b", "a", "b"))),
    )

    @Test fun `whole library round trips`() {
        val file = LibraryFile.of(lib, "Backup")
        val back = LibraryFile.decode(LibraryFile.encode(file)).getOrThrow()
        assertEquals(lib, back.library)
        assertEquals("Backup", back.name)
        assertEquals("3 presets and 1 setlist", back.contents)
    }

    @Test fun `a shared setlist carries only its presets, once each`() {
        val file = LibraryFile.of(lib, lib.setlist("s")!!)
        assertEquals(listOf("b", "a"), file.presets.map { it.id })
        assertEquals(listOf("b", "a", "b"), file.setlists.single().presetIds)
        assertEquals("Gig", file.name)
    }

    @Test fun `rejects files that aren't Tactus libraries`() {
        assertTrue(LibraryFile.decode("not json").isFailure)
        assertTrue(LibraryFile.decode("""{"format":"something-else","presets":[]}""").isFailure)
        assertTrue(LibraryFile.decode("""{"format":"tactus-library"}""").isFailure) // empty
        val newer = LibraryFile.decode("""{"format":"tactus-library","version":99,"presets":[]}""")
        assertTrue(newer.exceptionOrNull()!!.message!!.contains("newer"))
    }

    @Test fun `ignores unknown fields and drops dangling setlist entries`() {
        val text = LibraryFile.encode(LibraryFile.of(Library(listOf(preset("a")), listOf(Setlist("s", "Set", listOf("a", "zzz")))), "x"))
            .replaceFirst("{", """{"futureField": 1,""")
        val file = LibraryFile.decode(text).getOrThrow()
        assertEquals(listOf("a"), file.setlists.single().presetIds)
    }

    @Test fun `clamps out-of-range tempos`() {
        val text = LibraryFile.encode(LibraryFile.of(Library(listOf(preset("a", bpm = 9000))), "x"))
        assertEquals(400, LibraryFile.decode(text).getOrThrow().presets.single().bpm)
    }

    @Test fun `merge updates matching ids in place and appends new ones`() {
        val incoming = Library(
            presets = listOf(preset("b", bpm = 140), preset("d")),
            setlists = listOf(Setlist("s", "Gig (new order)", listOf("d", "b")), Setlist("t", "Other")),
        )
        val merged = lib.merge(incoming)
        assertEquals(listOf("a", "b", "c", "d"), merged.presets.map { it.id })
        assertEquals(140, merged.preset("b")!!.bpm)
        assertEquals(listOf("s", "t"), merged.setlists.map { it.id })
        assertEquals("Gig (new order)", merged.setlist("s")!!.name)
        assertEquals(ImportPreview(1, 1, 1, 1), lib.previewImport(incoming))
    }

    @Test fun `file names are safe`() {
        assertEquals("ACDC set.tactus.json", LibraryFile.fileName("AC/DC set"))
        assertEquals("Tactus.tactus.json", LibraryFile.fileName("///"))
        assertEquals("Tactus backup 2026-12-04", LibraryFile.backupName(LocalDate.of(2026, 12, 4)))
    }
}
