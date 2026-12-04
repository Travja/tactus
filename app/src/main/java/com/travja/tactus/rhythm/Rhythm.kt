package com.travja.tactus.rhythm

import com.travja.tactus.audio.Accent
import com.travja.tactus.audio.Pulse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How each beat is divided into clicks. */
@Serializable
sealed interface Subdivision {
    /** [clicks] evenly spaced clicks per beat (1 = beat only, 3 = triplets in 4/4, ...). */
    @Serializable @SerialName("perBeat")
    data class PerBeat(val clicks: Int) : Subdivision {
        init { require(clicks in 1..MAX_CLICKS) }
    }

    /** One click per bottom-number note, e.g. every eighth in 7/8. */
    @Serializable @SerialName("perUnit")
    data object PerUnit : Subdivision

    companion object {
        const val MAX_CLICKS = 6
    }
}

/**
 * Everything that defines one measure's rhythm.
 *
 * @param groups length of each beat in [unit] notes: 4/4 is [1,1,1,1], 6/8 is [3,3], 7/8 is [2,2,3].
 * @param unit the time signature's bottom number.
 * @param tempoPerUnit when true the BPM counts [unit] notes instead of whole beats.
 *   Always true when beats are uneven (7/8), since the beat has no single length then.
 * @param accents per-pulse accent overrides, or null for the defaults.
 *   Reset whenever the pulse structure changes.
 */
@Serializable
data class Rhythm(
    val groups: List<Int>,
    val unit: Int,
    val subdivision: Subdivision = Subdivision.PerBeat(1),
    val tempoPerUnit: Boolean = false,
    val accents: List<Accent>? = null,
) {
    init {
        require(groups.isNotEmpty() && groups.all { it > 0 }) { "Invalid grouping $groups" }
        require(unit in UNITS) { "Invalid unit $unit" }
    }

    val numerator: Int get() = groups.sum()
    val evenBeats: Boolean get() = groups.all { it == groups[0] }

    /** Length, in [unit] notes, of the note value the BPM counts. */
    val tempoUnits: Int get() = if (tempoPerUnit || !evenBeats) 1 else groups[0]

    /** Whether offering the "count the beat vs count the small note" toggle makes sense. */
    val canToggleTempoUnit: Boolean get() = evenBeats && groups[0] > 1

    private fun clicksIn(beatLength: Int): Int = when (val s = subdivision) {
        is Subdivision.PerBeat -> s.clicks
        Subdivision.PerUnit -> beatLength
    }

    val pulseCount: Int get() = groups.sumOf { clicksIn(it) }

    fun defaultAccents(): List<Accent> = buildList {
        groups.forEachIndexed { beat, len ->
            repeat(clicksIn(len)) { c ->
                add(
                    when {
                        beat == 0 && c == 0 -> Accent.STRONG
                        c == 0 -> Accent.NORMAL
                        else -> Accent.SOFT
                    }
                )
            }
        }
    }

    fun effectiveAccents(): List<Accent> = accents ?: defaultAccents()

    /** The measure as pulses for the sequencer, with durations in tempo beats. */
    fun pulses(): List<Pulse> {
        val acc = effectiveAccents()
        var k = 0
        return buildList {
            groups.forEachIndexed { beat, len ->
                val clicks = clicksIn(len)
                val duration = len.toDouble() / clicks / tempoUnits
                repeat(clicks) { c ->
                    add(Pulse(duration, acc[k++], isBeatStart = c == 0, isMeasureStart = k == 1, beatIndex = beat))
                }
            }
        }
    }

    /** Beat index of each pulse, for drawing the pulse grid grouped by beat. */
    fun pulseBeats(): List<Int> = groups.flatMapIndexed { beat, len -> List(clicksIn(len)) { beat } }

    fun withAccent(index: Int, accent: Accent): Rhythm =
        copy(accents = effectiveAccents().toMutableList().also { it[index] = accent })

    fun withTimeSignature(groups: List<Int>, unit: Int): Rhythm =
        copy(groups = groups, unit = unit, accents = null).normalized()

    fun withSubdivision(s: Subdivision): Rhythm = copy(subdivision = s, accents = null).normalized()

    fun withTempoPerUnit(perUnit: Boolean): Rhythm = copy(tempoPerUnit = perUnit).normalized()

    /** Fix up combinations that do not make sense for the current grouping. */
    fun normalized(): Rhythm {
        var r = this
        if (!r.evenBeats) {
            r = r.copy(tempoPerUnit = true)
            val s = r.subdivision
            if (s is Subdivision.PerBeat && s.clicks > 1) r = r.copy(subdivision = Subdivision.PerUnit)
        } else {
            if (r.subdivision == Subdivision.PerUnit) {
                r = r.copy(subdivision = Subdivision.PerBeat(r.groups[0].coerceAtMost(Subdivision.MAX_CLICKS)))
            }
            if (r.groups[0] == 1) r = r.copy(tempoPerUnit = false)
        }
        if (r.accents != null && r.accents!!.size != r.pulseCount) r = r.copy(accents = null)
        return r
    }

    /** Subdivisions worth offering for this grouping. */
    fun subdivisionOptions(): List<Subdivision> =
        if (evenBeats) (1..Subdivision.MAX_CLICKS).map { Subdivision.PerBeat(it) }
        else listOf(Subdivision.PerBeat(1), Subdivision.PerUnit)

    fun subdivisionLabel(s: Subdivision): String = when (s) {
        Subdivision.PerUnit -> "Each ${Notation.symbol(unit)}"
        is Subdivision.PerBeat -> Notation.subdivisionName(s.clicks, groups[0], unit)
    }

    val timeSignatureLabel: String get() = "$numerator/$unit"

    val groupingLabel: String get() = Notation.groupingLabel(groups)

    /** The note the BPM counts, e.g. "♩." in 6/8. */
    val tempoNoteLabel: String get() = Notation.noteName(unit, tempoUnits)

    companion object {
        val UNITS = listOf(1, 2, 4, 8, 16, 32)

        fun of(numerator: Int, unit: Int): Rhythm =
            Rhythm(Groupings.default(numerator, unit), unit).normalized()
    }
}
