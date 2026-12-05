package com.travja.tactus.library

import com.travja.tactus.playback.MetronomeController.Companion.MAX_BPM
import com.travja.tactus.playback.MetronomeController.Companion.MIN_BPM
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * A shareable or backup file of presets and setlists: the whole library, or one setlist
 * with the presets it uses. Ids are kept, so importing a newer copy of something you
 * already have updates it instead of duplicating it.
 */
@Serializable
data class LibraryFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val name: String = "",
    val presets: List<Preset> = emptyList(),
    val setlists: List<Setlist> = emptyList(),
) {
    val library: Library get() = Library(presets, setlists)

    /** e.g. "3 presets and 1 setlist". */
    val contents: String
        get() = listOfNotNull(
            counted(presets.size, "preset").takeIf { presets.isNotEmpty() || setlists.isEmpty() },
            counted(setlists.size, "setlist").takeIf { setlists.isNotEmpty() },
        ).joinToString(" and ")

    companion object {
        const val FORMAT = "tactus-library"
        const val VERSION = 1
        const val EXTENSION = ".tactus.json"
        const val MIME = "application/json"

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            prettyPrint = true
            encodeDefaults = true
        }

        fun of(library: Library, name: String) = LibraryFile(name = name, presets = library.presets, setlists = library.setlists)

        /** One setlist and only the presets it uses. */
        fun of(library: Library, setlist: Setlist) = LibraryFile(
            name = setlist.name,
            presets = setlist.presetIds.distinct().mapNotNull(library::preset),
            setlists = listOf(setlist),
        )

        fun encode(file: LibraryFile): String = json.encodeToString(serializer(), file)

        /** Parse a file, or explain in plain words why it can't be used. */
        fun decode(text: String): Result<LibraryFile> {
            val file = try {
                json.decodeFromString(serializer(), text)
            } catch (e: Exception) {
                return Result.failure(ImportException("This isn't a Tactus library file."))
            }
            if (file.format != FORMAT) return Result.failure(ImportException("This isn't a Tactus library file."))
            if (file.version > VERSION) {
                return Result.failure(ImportException("This file is from a newer version of Tactus. Update the app to import it."))
            }
            if (file.presets.isEmpty() && file.setlists.isEmpty()) {
                return Result.failure(ImportException("This file has no presets or setlists in it."))
            }
            return Result.success(file.cleaned())
        }

        /** A file name safe for any app, e.g. "Sunday service.tactus.json". */
        fun fileName(title: String): String {
            val safe = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "").trim().take(60)
            return safe.ifEmpty { "Tactus" } + EXTENSION
        }

        fun backupName(today: LocalDate = LocalDate.now()) = "Tactus backup $today"

        private fun counted(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
    }

    /** Normalize rhythms, drop setlist entries that point at presets the file doesn't have. */
    private fun cleaned(): LibraryFile {
        val ps = presets.distinctBy { it.id }.map { p ->
            p.copy(
                bpm = p.bpm.coerceIn(MIN_BPM, MAX_BPM),
                rhythm = p.rhythm.normalized(),
                sounds = p.sounds.upgraded(),
                practice = p.practice.normalized(MIN_BPM, MAX_BPM),
            )
        }
        val ids = ps.map { it.id }.toSet()
        val ss = setlists.distinctBy { it.id }.map { s -> s.copy(presetIds = s.presetIds.filter { it in ids }) }
        return copy(presets = ps, setlists = ss)
    }
}

class ImportException(message: String) : Exception(message)

/** What importing a file will do, for the confirmation dialog. */
data class ImportPreview(val newPresets: Int, val updatedPresets: Int, val newSetlists: Int, val updatedSetlists: Int)

fun Library.previewImport(incoming: Library) = ImportPreview(
    newPresets = incoming.presets.count { preset(it.id) == null },
    updatedPresets = incoming.presets.count { preset(it.id) != null },
    newSetlists = incoming.setlists.count { setlist(it.id) == null },
    updatedSetlists = incoming.setlists.count { setlist(it.id) != null },
)

/**
 * Add everything in [incoming]. Items with ids you already have are replaced by the
 * incoming copy, staying where they were in your list; new items go at the end.
 */
fun Library.merge(incoming: Library): Library {
    val inPresets = incoming.presets.associateBy { it.id }
    val inSetlists = incoming.setlists.associateBy { it.id }
    val myPresetIds = presets.map { it.id }.toSet()
    val mySetlistIds = setlists.map { it.id }.toSet()
    return Library(
        presets = presets.map { inPresets[it.id] ?: it } + incoming.presets.filter { it.id !in myPresetIds },
        setlists = setlists.map { inSetlists[it.id] ?: it } + incoming.setlists.filter { it.id !in mySetlistIds },
    )
}
