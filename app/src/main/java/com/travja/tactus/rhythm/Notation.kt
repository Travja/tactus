package com.travja.tactus.rhythm

/** Turning note values into text. */
object Notation {
    private fun isPow2(n: Int) = n > 0 && (n and (n - 1)) == 0

    /** Symbol for a plain note of value 1/[d]. */
    fun symbol(d: Int): String = when (d) {
        1 -> "whole"
        2 -> "half"
        4 -> "♩"
        8 -> "♪"
        16 -> "16th"
        32 -> "32nd"
        else -> "1/$d"
    }

    private fun dotted(sym: String) = if (sym.length == 1) "$sym." else "dotted $sym"

    /** Plural name for notes of value 1/[d]. */
    fun valueName(d: Int): String = when (d) {
        1 -> "Wholes"
        2 -> "Halves"
        4 -> "Quarters"
        8 -> "8ths"
        else -> "${d}ths"
    }

    private fun tupletName(n: Int): String = when (n) {
        2 -> "Duplets"
        3 -> "Triplets"
        4 -> "Quadruplets"
        5 -> "Quintuplets"
        6 -> "Sextuplets"
        7 -> "Septuplets"
        else -> "$n-tuplets"
    }

    /** A note lasting [units] notes of value 1/[unit], e.g. (8, 3) -> "♩." */
    fun noteName(unit: Int, units: Int): String = when {
        isPow2(units) && unit % units == 0 -> symbol(unit / units)
        // A dotted note of value 1/d lasts 3/(2d), so d = 3 * unit / (2 * units).
        units % 3 == 0 && isPow2(units / 3) && (3 * unit) % (2 * units) == 0 ->
            dotted(symbol(3 * unit / (2 * units)))
        else -> "$units×${symbol(unit)}"
    }

    /** Name for [clicks] clicks in a beat of [beatUnits] notes of value 1/[unit]. */
    fun subdivisionName(clicks: Int, beatUnits: Int, unit: Int): String = when {
        clicks == 1 -> "Beat"
        clicks % beatUnits == 0 && isPow2(clicks / beatUnits) -> valueName(unit * clicks / beatUnits)
        else -> tupletName(clicks)
    }

    fun groupingLabel(groups: List<Int>): String =
        if (groups.all { it == 1 }) "${groups.size} beats" else groups.joinToString("+")
}

/** Traditional Italian tempo marking for a tempo. */
fun tempoName(bpm: Int): String = when {
    bpm < 25 -> "Larghissimo"
    bpm < 45 -> "Grave"
    bpm < 60 -> "Largo"
    bpm < 66 -> "Larghetto"
    bpm < 76 -> "Adagio"
    bpm < 108 -> "Andante"
    bpm < 120 -> "Moderato"
    bpm < 156 -> "Allegro"
    bpm < 176 -> "Vivace"
    bpm < 200 -> "Presto"
    else -> "Prestissimo"
}
