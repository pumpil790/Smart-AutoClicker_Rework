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
package com.buzbuz.smartautoclicker.core.processing.data.processor.state

import com.buzbuz.smartautoclicker.core.domain.model.action.CaptureText
import com.buzbuz.smartautoclicker.core.domain.model.condition.DEFAULT_COLOR_TOLERANCE_LAB
import com.buzbuz.smartautoclicker.core.domain.model.condition.LabColor
import com.buzbuz.smartautoclicker.core.domain.model.condition.ScreenCondition
import com.buzbuz.smartautoclicker.core.domain.model.condition.TextListCompareMode
import com.buzbuz.smartautoclicker.core.domain.model.condition.TextMatchType
import com.buzbuz.smartautoclicker.core.domain.model.condition.formatWordlistEntry
import com.buzbuz.smartautoclicker.core.domain.model.condition.parseWordlistEntry
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.wordlists.IWordlistRepository
import com.buzbuz.smartautoclicker.core.domain.wordlists.TextMatchingUtils
import java.util.concurrent.ConcurrentHashMap

internal interface IStringVariablesState {
    fun getStringVariable(name: String): String?
    fun setStringVariable(name: String, value: String)
    fun getAllStringVariablesSnapshot(): Map<String, String>
    fun getWordlistEntries(listName: String): List<String>
    fun appendToWordlist(
        listName: String,
        value: String,
        deduplicate: Boolean,
        foldCyrillicHomoglyphs: Boolean = false,
        lab: LabColor? = null,
        colorToleranceLab: Float = DEFAULT_COLOR_TOLERANCE_LAB,
    ): Boolean
}

internal class StringVariablesState(
    private val screenEvents: List<ScreenEvent>,
    private val wordlistRepository: IWordlistRepository? = null,
) : IStringVariablesState {

    private val stringVariables: MutableMap<String, String> = ConcurrentHashMap()
    private val wordlistCache: MutableMap<String, MutableList<String>> = mutableMapOf()

    fun onProcessingStarted() {
        stringVariables.clear()
        wordlistCache.clear()

        // Preload all referenced wordlists into memory once at scenario start
        val referencedLists = buildSet {
            screenEvents.forEach { event ->
                event.conditions.forEach { condition ->
                    if (condition is ScreenCondition.TextListCheck &&
                        condition.compareMode == TextListCompareMode.IN_FILE_LIST
                    ) {
                        add(normalizeKey(condition.targetName))
                    }
                }
                event.actions.forEach { action ->
                    if (action is CaptureText && action.targetType == CaptureText.TargetType.FILE_LIST) {
                        add(normalizeKey(action.targetName))
                    }
                }
            }
        }

        referencedLists.forEach { key ->
            if (key.isNotEmpty()) {
                wordlistCache[key] = wordlistRepository?.readEntries(key)?.toMutableList() ?: mutableListOf()
            }
        }
    }

    fun onProcessingStopped() {
        stringVariables.clear()
        wordlistCache.clear()
    }

    override fun getStringVariable(name: String): String? =
        stringVariables[name.trim()]

    override fun setStringVariable(name: String, value: String) {
        val key = name.trim()
        if (key.isEmpty()) return
        stringVariables[key] = value.trim()
    }

    override fun getAllStringVariablesSnapshot(): Map<String, String> =
        stringVariables.toSortedMap()

    override fun getWordlistEntries(listName: String): List<String> {
        val key = normalizeKey(listName)
        if (key.isEmpty()) return emptyList()

        return wordlistCache.getOrPut(key) {
            wordlistRepository?.readEntries(key)?.toMutableList() ?: mutableListOf()
        }
    }

    override fun appendToWordlist(
        listName: String,
        value: String,
        deduplicate: Boolean,
        foldCyrillicHomoglyphs: Boolean,
        lab: LabColor?,
        colorToleranceLab: Float,
    ): Boolean {
        val key = normalizeKey(listName)
        val cleanedRaw = value.replace('\r', ' ').replace('\n', ' ').trim()
        val parsedInput = parseWordlistEntry(cleanedRaw)
        val effectiveText = parsedInput.text
        val effectiveLab = lab ?: parsedInput.lab
        val normalized = TextMatchingUtils.normalize(effectiveText, foldCyrillicHomoglyphs = foldCyrillicHomoglyphs)
        if (key.isEmpty() || effectiveText.isEmpty() || normalized.isEmpty()) return false

        val entries = wordlistCache.getOrPut(key) {
            wordlistRepository?.readEntries(key)?.toMutableList() ?: mutableListOf()
        }

        val entryToWrite = formatWordlistEntry(effectiveText, effectiveLab)

        if (deduplicate) {
            if (effectiveLab == null) {
                if (entries.any { line ->
                        val parsedExisting = parseWordlistEntry(line)
                        TextMatchingUtils.normalize(
                            parsedExisting.text,
                            foldCyrillicHomoglyphs = foldCyrillicHomoglyphs,
                        ) == normalized
                    }
                ) {
                    return false
                }
            } else {
                var legacyUpgradeIndex = -1
                for ((index, line) in entries.withIndex()) {
                    val parsedExisting = parseWordlistEntry(line)
                    val textSimilar = TextMatchingUtils.matchText(
                        recognizedText = effectiveText,
                        targetText = parsedExisting.text,
                        matchType = TextMatchType.FUZZY_FULL,
                        thresholdPercent = LAB_DEDUP_TEXT_THRESHOLD_PERCENT,
                        foldCyrillicHomoglyphs = foldCyrillicHomoglyphs,
                    ).first
                    if (!textSimilar) continue

                    val existingLab = parsedExisting.lab
                    if (existingLab != null) {
                        if (effectiveLab.distanceTo(existingLab) <= colorToleranceLab) {
                            return false
                        }
                    } else if (legacyUpgradeIndex < 0) {
                        legacyUpgradeIndex = index
                    }
                }

                if (legacyUpgradeIndex >= 0) {
                    val written = wordlistRepository?.appendEntry(
                        listName = key,
                        rawEntry = effectiveText,
                        deduplicate = true,
                        foldCyrillicHomoglyphs = foldCyrillicHomoglyphs,
                        lab = effectiveLab,
                        colorToleranceLab = colorToleranceLab,
                    ) ?: true
                    if (written) {
                        entries[legacyUpgradeIndex] = entryToWrite
                    }
                    return written
                }
            }
        }

        val written = wordlistRepository?.appendEntry(
            listName = key,
            rawEntry = effectiveText,
            deduplicate = deduplicate,
            foldCyrillicHomoglyphs = foldCyrillicHomoglyphs,
            lab = effectiveLab,
            colorToleranceLab = colorToleranceLab,
        ) ?: true
        if (written) {
            entries.add(entryToWrite)
        }
        return written
    }

    private fun normalizeKey(rawName: String): String =
        wordlistRepository?.sanitizeName(rawName)
            ?: rawName.trim().removeSuffix(".txt").trim()

    private companion object {
        const val LAB_DEDUP_TEXT_THRESHOLD_PERCENT = 90
    }
}
