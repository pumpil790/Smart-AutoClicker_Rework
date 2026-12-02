/*
 * Copyright (C) 2026 Kevin Buzeau
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.core.domain.model.condition

import java.util.Locale
import kotlin.math.sqrt

/** Default CIE Lab Euclidean distance threshold (OpenCV 8U Lab scale 0..255). */
const val DEFAULT_COLOR_TOLERANCE_LAB: Float = 18.0f

/** Comparison source for [ScreenCondition.TextListCheck]. */
enum class TextListCompareMode {
    /** Compare against entries in a `.txt` wordlist file. */
    IN_FILE_LIST,
    /** Compare against a runtime string variable. */
    EQUALS_STRING_VAR,
}

/** Matching algorithm for [ScreenCondition.TextListCheck] and wordlist deduplication. */
enum class TextMatchType {
    /** Exact match after UTF-8 normalization (lowercase, ё->е, whitespace collapse, edge punctuation stripped). */
    EXACT_NORMALIZED,
    /** Fuzzy codepoint Damerau-Levenshtein similarity / substring matching using threshold %. */
    FUZZY_SUBSTRING,
    /** Full-string fuzzy codepoint Damerau-Levenshtein similarity (including space-collapsed check), no sliding window. */
    FUZZY_FULL,
}

/** Mean CIE Lab color (OpenCV 8U scale: L, a, b in 0..255). */
data class LabColor(
    val l: Float,
    val a: Float,
    val b: Float,
) {
    /** Euclidean distance ΔLab between two colors in OpenCV 8U Lab space. */
    fun distanceTo(other: LabColor): Float {
        val dl = l - other.l
        val da = a - other.a
        val db = b - other.b
        return sqrt(dl * dl + da * da + db * db)
    }

    /** Formats as `"L,a,b"` with 1 decimal place using [Locale.US]. */
    fun format(): String = String.format(Locale.US, "%.1f,%.1f,%.1f", l, a, b)

    companion object {
        fun fromFloatArray(values: FloatArray?): LabColor? {
            if (values == null || values.size < 3) return null
            val l = values[0]
            val a = values[1]
            val b = values[2]
            if (!l.isFinite() || !a.isFinite() || !b.isFinite()) return null
            return LabColor(l, a, b)
        }
    }
}

/** Parsed wordlist line or string variable value with an optional CIE Lab color fingerprint. */
data class ParsedWordlistEntry(
    val text: String,
    val lab: LabColor?,
)

/**
 * Parses a wordlist entry line.
 * Supports both legacy plain entries (`"Нежное платье"`) and Lab-tagged entries
 * (`"Интересный вариант|70.6,135.4,141.0"`).
 */
fun parseWordlistEntry(rawLine: String): ParsedWordlistEntry {
    val trimmed = rawLine.trim()
    if (trimmed.isEmpty()) return ParsedWordlistEntry("", null)

    val pipeIndex = trimmed.lastIndexOf('|')
    if (pipeIndex <= 0) {
        return ParsedWordlistEntry(trimmed, null)
    }

    val textPart = trimmed.substring(0, pipeIndex).trim()
    val labPart = trimmed.substring(pipeIndex + 1).trim()
    val parts = labPart.split(',')
    if (parts.size != 3) {
        return ParsedWordlistEntry(trimmed, null)
    }

    val l = parts[0].trim().toFloatOrNull()
    val a = parts[1].trim().toFloatOrNull()
    val b = parts[2].trim().toFloatOrNull()
    if (l == null || a == null || b == null || !l.isFinite() || !a.isFinite() || !b.isFinite()) {
        return ParsedWordlistEntry(textPart, null)
    }

    return ParsedWordlistEntry(textPart, LabColor(l, a, b))
}

/** Formats a wordlist entry, appending `"|L,a,b"` when [lab] is non-null. */
fun formatWordlistEntry(text: String, lab: LabColor?): String =
    if (lab == null) text else "$text|${lab.format()}"
