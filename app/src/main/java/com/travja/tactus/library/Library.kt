package com.travja.tactus.library

import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.sound.SoundSettings
import kotlinx.serialization.Serializable
import java.util.UUID

/** A named snapshot of a song's settings. Flash settings stay global (they're per-phone calibration). */
@Serializable
data class Preset(
    val id: String,
    val name: String,
    val bpm: Int,
    val rhythm: Rhythm,
    val sounds: SoundSettings,
    val practice: PracticeSettings,
) {
    /** e.g. "♩ = 120 · 4/4 · 8ths" or "♩. = 72 · 6/8 (3+3) · Beat". */
    val summary: String
        get() {
            val grouping = if (rhythm.groups.all { it == 1 }) "" else " (${rhythm.groupingLabel})"
            return "${rhythm.tempoNoteLabel} = $bpm · ${rhythm.timeSignatureLabel}$grouping · " +
                rhythm.subdivisionLabel(rhythm.subdivision)
        }

    fun matches(bpm: Int, rhythm: Rhythm, sounds: SoundSettings, practice: PracticeSettings) =
        this.bpm == bpm && this.rhythm == rhythm && this.sounds == sounds && this.practice == practice
}

/** An ordered list of presets, by id. A preset can appear more than once. */
@Serializable
data class Setlist(
    val id: String,
    val name: String,
    val presetIds: List<String> = emptyList(),
)

/** Which setlist is being played through, and which song is up. */
@Serializable
data class SetlistPosition(val setlistId: String, val index: Int)

/** All presets and setlists. Immutable: every change returns a new library. */
@Serializable
data class Library(
    val presets: List<Preset> = emptyList(),
    val setlists: List<Setlist> = emptyList(),
) {
    fun preset(id: String?): Preset? = presets.firstOrNull { it.id == id }
    fun setlist(id: String?): Setlist? = setlists.firstOrNull { it.id == id }

    /** The presets in a setlist, skipping any that no longer exist. */
    fun songs(setlist: Setlist): List<Preset> = setlist.presetIds.mapNotNull(::preset)

    fun addPreset(p: Preset) = copy(presets = presets + p)

    fun updatePreset(p: Preset) = copy(presets = presets.map { if (it.id == p.id) p else it })

    /** Delete a preset and remove it from every setlist. */
    fun deletePreset(id: String) = copy(
        presets = presets.filterNot { it.id == id },
        setlists = setlists.map { s -> s.copy(presetIds = s.presetIds.filterNot { it == id }) },
    )

    fun addSetlist(s: Setlist) = copy(setlists = setlists + s)

    fun updateSetlist(id: String, f: (Setlist) -> Setlist) =
        copy(setlists = setlists.map { if (it.id == id) f(it) else it })

    fun deleteSetlist(id: String) = copy(setlists = setlists.filterNot { it.id == id })

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}

fun Setlist.withSongAdded(presetId: String) = copy(presetIds = presetIds + presetId)

fun Setlist.withSongRemoved(index: Int) =
    copy(presetIds = presetIds.filterIndexed { i, _ -> i != index })

/** Move the song at [from] to [to]; out-of-range moves are ignored. */
fun Setlist.withSongMoved(from: Int, to: Int): Setlist {
    if (from !in presetIds.indices || to !in presetIds.indices || from == to) return this
    val list = presetIds.toMutableList()
    list.add(to, list.removeAt(from))
    return copy(presetIds = list)
}
