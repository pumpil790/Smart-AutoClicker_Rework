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
package com.buzbuz.smartautoclicker.core.domain.wordlists

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.buzbuz.smartautoclicker.core.domain.model.condition.LabColor
import com.buzbuz.smartautoclicker.core.domain.model.condition.TextMatchType
import com.buzbuz.smartautoclicker.core.domain.model.condition.parseWordlistEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class TextMatchingAndWordlistTests {

    private lateinit var wordlistRepository: WordlistRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        wordlistRepository = WordlistRepository(context)
        wordlistRepository.wordlists.value.forEach { wordlistRepository.deleteWordlist(it.name) }
    }

    @Test
    fun normalize_cyrillicCaseYoAndPunctuation() {
        assertEquals("роба", TextMatchingUtils.normalize("  Роба.  "))
        assertEquals("королевское одеяние", TextMatchingUtils.normalize("Королевское\n  одеяние!"))
        assertEquals("достойная прическа", TextMatchingUtils.normalize("ДОСТОЙНАЯ   ПРИЧЁСКА,"))
        assertEquals("выбрать", TextMatchingUtils.normalize("Выбрать."))
    }

    @Test
    fun matchText_exactNormalized_handlesYoAndCase() {
        val (matched, score) = TextMatchingUtils.matchText(
            recognizedText = "Достойная ПРИЧЁСКА.",
            targetText = "достойная прическа",
            matchType = TextMatchType.EXACT_NORMALIZED,
            thresholdPercent = 100,
        )
        assertTrue(matched)
        assertEquals(100.0, score, 0.01)
    }

    @Test
    fun matchText_fuzzySubstring_handlesRussianGrammaticalCases() {
        val (matched, score) = TextMatchingUtils.matchText(
            recognizedText = "Достойную причёску",
            targetText = "Достойная причёска",
            matchType = TextMatchType.FUZZY_SUBSTRING,
            thresholdPercent = 80,
        )
        assertTrue("Expected Russian case variants to match at >=80%, got $score%", matched)
        assertTrue(score >= 80.0)
    }

    @Test
    fun matchText_fuzzySubstring_rejectsUnrelatedTextAndEmpty() {
        val (matchedUnrelated, _) = TextMatchingUtils.matchText(
            recognizedText = "Платье принцессы",
            targetText = "Королевское одеяние",
            matchType = TextMatchType.FUZZY_SUBSTRING,
            thresholdPercent = 80,
        )
        assertFalse(matchedUnrelated)

        val (matchedEmpty, _) = TextMatchingUtils.matchText(
            recognizedText = "   ",
            targetText = "Королевское одеяние",
            matchType = TextMatchType.FUZZY_SUBSTRING,
            thresholdPercent = 80,
        )
        assertFalse(matchedEmpty)
    }

    @Test
    fun matchAgainstList_multilinePhraseAndCaseVariation() {
        val list = listOf(
            "Королевское одеяние",
            "Достойная причёска",
            "Поддержать подданных и дать им надежду",
        )

        val (matched1, _) = TextMatchingUtils.matchAgainstList(
            recognizedText = "Королевское одеяние",
            entries = list,
            matchType = TextMatchType.FUZZY_SUBSTRING,
            thresholdPercent = 80,
        )
        assertTrue(matched1)

        val (matched2, _) = TextMatchingUtils.matchAgainstList(
            recognizedText = "Достойную прическу",
            entries = list,
            matchType = TextMatchType.FUZZY_SUBSTRING,
            thresholdPercent = 80,
        )
        assertTrue(matched2)

        val (matched3, _) = TextMatchingUtils.matchAgainstList(
            recognizedText = "Поддержать подданных и дать им надежду.",
            entries = list,
            matchType = TextMatchType.EXACT_NORMALIZED,
            thresholdPercent = 100,
        )
        assertTrue(matched3)
    }

    @Test
    fun wordlistRepository_saveAppendDeduplicateImportExport() {
        wordlistRepository.saveEntries("wardrobe.txt", listOf("Королевское одеяние", "  "))
        assertEquals(listOf("Королевское одеяние"), wordlistRepository.readEntries("wardrobe"))

        // Normalized duplicate should be skipped when deduplicate = true
        assertFalse(wordlistRepository.appendEntry("wardrobe", "королевское одеяние.", deduplicate = true))
        assertEquals(1, wordlistRepository.readEntries("wardrobe").size)

        // New item appends cleanly
        assertTrue(wordlistRepository.appendEntry("wardrobe", "Достойная причёска", deduplicate = true))
        assertEquals(listOf("Королевское одеяние", "Достойная причёска"), wordlistRepository.readEntries("wardrobe"))

        // Export & import into a second list
        val exported = ByteArrayOutputStream()
        wordlistRepository.exportToStream("wardrobe", exported)
        val importedCount = wordlistRepository.importFromStream(
            listName = "wardrobe_copy",
            input = ByteArrayInputStream(exported.toByteArray()),
            merge = false,
        )
        assertEquals(2, importedCount)
        assertEquals(
            listOf("Королевское одеяние", "Достойная причёска"),
            wordlistRepository.readEntries("wardrobe_copy"),
        )
    }

    @Test
    fun homoglyphFolding_cyrillicEnabled_matchesExactFuzzyAndDeduplicates() {
        val (exactMatched, exactScore) = TextMatchingUtils.matchText(
            recognizedText = "Королевcкоe одеяниe",
            targetText = "Королевское одеяние",
            matchType = TextMatchType.EXACT_NORMALIZED,
            thresholdPercent = 100,
            foldCyrillicHomoglyphs = true,
        )
        assertTrue(exactMatched)
        assertEquals(100.0, exactScore, 0.01)

        val (fuzzyMatched, fuzzyScore) = TextMatchingUtils.matchText(
            recognizedText = "Королевcкую одеяниe",
            targetText = "Королевское одеяние",
            matchType = TextMatchType.FUZZY_SUBSTRING,
            thresholdPercent = 80,
            foldCyrillicHomoglyphs = true,
        )
        assertTrue("Expected homoglyph + Russian case variant to match at >=80%, got $fuzzyScore%", fuzzyMatched)
        assertTrue(fuzzyScore >= 80.0)

        val (safetyMatched, safetyScore) = TextMatchingUtils.matchText(
            recognizedText = "бe3опаcHOсTи.",
            targetText = "безопасности",
            matchType = TextMatchType.EXACT_NORMALIZED,
            thresholdPercent = 100,
            foldCyrillicHomoglyphs = true,
        )
        assertTrue(safetyMatched)
        assertEquals(100.0, safetyScore, 0.01)

        // Pure numeric tokens must not be corrupted by 3->з / 6->б
        assertEquals("18", TextMatchingUtils.normalize("18", foldCyrillicHomoglyphs = true))
        assertEquals("577", TextMatchingUtils.normalize("577", foldCyrillicHomoglyphs = true))
        assertEquals("наряд 3", TextMatchingUtils.normalize("Наряд 3", foldCyrillicHomoglyphs = true))
        assertEquals("глава 6", TextMatchingUtils.normalize("Глава 6", foldCyrillicHomoglyphs = true))

        // Wordlist deduplication with foldCyrillicHomoglyphs = true skips homoglyph duplicates
        wordlistRepository.saveEntries("wardrobe", listOf("Королевское одеяние"))
        assertFalse(
            wordlistRepository.appendEntry(
                listName = "wardrobe",
                rawEntry = "Королевcкоe одеяниe",
                deduplicate = true,
                foldCyrillicHomoglyphs = true,
            )
        )
        assertEquals(1, wordlistRepository.readEntries("wardrobe").size)
    }

    @Test
    fun homoglyphFolding_disabled_preservesV2Behavior() {
        assertEquals("abcehkmoptxy", TextMatchingUtils.normalize("ABCEHKMOPTXY", foldCyrillicHomoglyphs = false))

        val (matched, _) = TextMatchingUtils.matchText(
            recognizedText = "Королевcкоe одеяниe",
            targetText = "Королевское одеяние",
            matchType = TextMatchType.EXACT_NORMALIZED,
            thresholdPercent = 100,
            foldCyrillicHomoglyphs = false,
        )
        assertFalse(matched)
    }

    @Test
    fun matchText_fuzzyFull_rejectsShortSubstringAndHandlesMergedSpacesAndCases() {
        val (falsePositiveMatched, falsePositiveScore) = TextMatchingUtils.matchText(
            recognizedText = "Королевский макияж",
            targetText = "Королева",
            matchType = TextMatchType.FUZZY_FULL,
            thresholdPercent = 80,
            foldCyrillicHomoglyphs = true,
        )
        assertFalse("FUZZY_FULL must reject short substring match, score=$falsePositiveScore", falsePositiveMatched)
        assertTrue("Expected score < 50%, got $falsePositiveScore", falsePositiveScore < 50.0)

        val (mergedMatched, mergedScore) = TextMatchingUtils.matchText(
            recognizedText = "Нежноеплатье",
            targetText = "Нежное платье",
            matchType = TextMatchType.FUZZY_FULL,
            thresholdPercent = 80,
            foldCyrillicHomoglyphs = true,
        )
        assertTrue(mergedMatched)
        assertEquals(100.0, mergedScore, 0.01)

        val (caseMatched, caseScore) = TextMatchingUtils.matchText(
            recognizedText = "Достойную прическу",
            targetText = "Достойная причёска",
            matchType = TextMatchType.FUZZY_FULL,
            thresholdPercent = 80,
            foldCyrillicHomoglyphs = true,
        )
        assertTrue("Expected Russian case variant >=80%, got $caseScore", caseMatched)
        assertTrue(caseScore >= 80.0)
    }

    @Test
    fun parseWordlistEntry_parsesLabAndLegacyEntries() {
        val withLab = parseWordlistEntry("Интересный вариант|70.6,135.4,141.0")
        assertEquals("Интересный вариант", withLab.text)
        assertNotNull(withLab.lab)
        assertEquals(70.6f, withLab.lab!!.l, 0.01f)
        assertEquals(135.4f, withLab.lab!!.a, 0.01f)
        assertEquals(141.0f, withLab.lab!!.b, 0.01f)

        val legacy = parseWordlistEntry("Нежное платье")
        assertEquals("Нежное платье", legacy.text)
        assertNull(legacy.lab)

        val malformed = parseWordlistEntry("Интересный вариант|bad,data,here")
        assertEquals("Интересный вариант", malformed.text)
        assertNull(malformed.lab)
    }

    @Test
    fun wordlistRepository_labDeduplicationAndLegacyUpgrade() {
        // Legacy entry without Lab color
        wordlistRepository.saveEntries("wardrobe", listOf("Интересный вариант"))

        // Appending with Lab upgrades legacy entry in place (no duplicate line)
        assertTrue(
            wordlistRepository.appendEntry(
                listName = "wardrobe",
                rawEntry = "Интересный вариант",
                deduplicate = true,
                foldCyrillicHomoglyphs = true,
                lab = LabColor(70.6f, 135.4f, 141.0f),
                colorToleranceLab = 18.0f,
            )
        )
        assertEquals(listOf("Интересный вариант|70.6,135.4,141.0"), wordlistRepository.readEntries("wardrobe"))

        // Same color within tolerance (dLab = 0.2 <= 18) -> skipped as duplicate
        assertFalse(
            wordlistRepository.appendEntry(
                listName = "wardrobe",
                rawEntry = "Интересный вариант",
                deduplicate = true,
                foldCyrillicHomoglyphs = true,
                lab = LabColor(70.8f, 135.3f, 141.1f),
                colorToleranceLab = 18.0f,
            )
        )
        assertEquals(1, wordlistRepository.readEntries("wardrobe").size)

        // Different hair color with same name (dLab = 57.9 > 18) -> appended as second entry!
        assertTrue(
            wordlistRepository.appendEntry(
                listName = "wardrobe",
                rawEntry = "Интересный вариант",
                deduplicate = true,
                foldCyrillicHomoglyphs = true,
                lab = LabColor(127.4f, 140.9f, 150.6f),
                colorToleranceLab = 18.0f,
            )
        )
        assertEquals(
            listOf(
                "Интересный вариант|70.6,135.4,141.0",
                "Интересный вариант|127.4,140.9,150.6",
            ),
            wordlistRepository.readEntries("wardrobe"),
        )
    }
}
