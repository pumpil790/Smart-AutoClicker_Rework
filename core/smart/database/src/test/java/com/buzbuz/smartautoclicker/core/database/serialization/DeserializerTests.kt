/*
 * Copyright (C) 2024 Kevin Buzeau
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
package com.buzbuz.smartautoclicker.core.database.serialization

import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.database.DATABASE_VERSION
import com.buzbuz.smartautoclicker.core.database.entity.*
import com.buzbuz.smartautoclicker.core.database.utils.encodeToJsonObject

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

import org.robolectric.annotation.Config

/** Test the [Deserializer] class. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class DeserializerTests {

    private companion object {

        private val DEFAULT_COMPLETE_SCENARIO = CompleteScenario(
            scenario = ScenarioEntity(1, "Scenario", 600, 0.0, false),
            events = listOf(
                CompleteEventEntity(
                    event = EventEntity(1, 1, "Event", 1, 0, true, EventType.IMAGE_EVENT),
                    conditions = listOf(
                        ConditionEntity(1, 1, "Condition", ConditionType.ON_IMAGE_DETECTED, 0, true, "/toto/tutu", 1, 2, 3, 4, 5, 1)
                    ),
                    actions = listOf(
                        CompleteActionEntity(
                            action = ActionEntity(1, 1, 0, "Intent", ActionType.INTENT,
                                isAdvanced = false, isBroadcast = false, intentAction = "org.action", flags = 0,
                                componentName = "org.action/org.action.TOTO",
                            ),
                            gestureFingers = emptyList(),
                            intentExtras = listOf(
                                IntentExtraEntity(1, 1, IntentExtraType.BOOLEAN, "ExtraKey", "true")
                            ),
                            eventsToggle = listOf(
                                EventToggleEntity(1, 1, EventToggleType.DISABLE, 1)
                            ),
                        )
                    )
                )
            ),
            counters = emptyList()
        )
    }

    @Test
    fun deserialization_invalidVersion_lower() {
        assertNull(DeserializerFactory.create(7))
    }

    @Test
    fun deserialization_invalidVersion_higher() {
        assertNull(DeserializerFactory.create(DATABASE_VERSION + 1))
    }

    @Test
    fun deserialization_sameVersion() {
        // Given
        val jsonScenario = DEFAULT_COMPLETE_SCENARIO.encodeToJsonObject()

        // When
        val deserializedScenario = DeserializerFactory.create(DATABASE_VERSION)
            ?.deserializeCompleteScenario(jsonScenario)

        // Then
        assertEquals(DEFAULT_COMPLETE_SCENARIO, deserializedScenario)
    }

    @Test
    fun deserialization_v25Compat_importsCleanly() {
        val jsonScenario = DEFAULT_COMPLETE_SCENARIO.encodeToJsonObject()

        val deserializedScenario = DeserializerFactory.create(25)
            ?.deserializeCompleteScenario(jsonScenario)

        assertNotNull(deserializedScenario)
        assertEquals(DEFAULT_COMPLETE_SCENARIO.scenario.name, deserializedScenario!!.scenario.name)
        assertEquals(1, deserializedScenario.events.size)
        assertNull(deserializedScenario.events[0].conditions[0].textListMode)
        assertNull(deserializedScenario.events[0].actions[0].action.captureTextTargetType)
    }

    @Test
    fun deserialization_v26_textListAndCaptureText_roundTrip() {
        val scenario = CompleteScenario(
            scenario = ScenarioEntity(1, "Wardrobe", 1200, 0.0, false),
            events = listOf(
                CompleteEventEntity(
                    event = EventEntity(
                        id = 1,
                        scenarioId = 1,
                        name = "Check Wardrobe",
                        conditionOperator = 1,
                        priority = 0,
                        enabledOnStart = true,
                        type = EventType.IMAGE_EVENT,
                        keepDetecting = false,
                        detectionCooldownMs = 0L,
                    ),
                    conditions = listOf(
                        ConditionEntity(
                            id = 10,
                            eventId = 1,
                            name = "In list",
                            type = ConditionType.ON_TEXT_LIST_CHECK,
                            priority = 0,
                            shouldBeDetected = true,
                            threshold = 80,
                            detectionAreaLeft = 100,
                            detectionAreaTop = 200,
                            detectionAreaRight = 500,
                            detectionAreaBottom = 300,
                            textAlphabet = "CYRILLIC",
                            textListMode = TextListCompareMode.IN_FILE_LIST,
                            textListMatchType = TextMatchType.FUZZY_SUBSTRING,
                            textTargetName = "wardrobe",
                        )
                    ),
                    actions = listOf(
                        CompleteActionEntity(
                            action = ActionEntity(
                                id = 20,
                                eventId = 1,
                                priority = 0,
                                name = "Capture item",
                                type = ActionType.CAPTURE_TEXT,
                                detectionAreaLeft = 100,
                                detectionAreaTop = 200,
                                detectionAreaRight = 500,
                                detectionAreaBottom = 300,
                                textAlphabet = "CYRILLIC",
                                captureTextTargetType = CaptureTargetType.FILE_LIST,
                                captureTextTargetName = "wardrobe",
                                captureDeduplicate = true,
                            ),
                            gestureFingers = emptyList(),
                            intentExtras = emptyList(),
                            eventsToggle = emptyList(),
                        )
                    ),
                )
            ),
            counters = emptyList(),
        )

        val jsonScenario = scenario.encodeToJsonObject()
        val deserialized = DeserializerFactory.create(26)
            ?.deserializeCompleteScenario(jsonScenario)

        assertNotNull(deserialized)
        assertEquals(scenario, deserialized)
        assertNull(deserialized!!.events[0].conditions[0].colorSampleLeft)
        assertNull(deserialized.events[0].conditions[0].colorToleranceLab)
        assertNull(deserialized.events[0].actions[0].action.colorSampleLeft)
        assertNull(deserialized.events[0].actions[0].action.textToInput)
    }

    @Test
    fun deserialization_v27_labFuzzyFullAndInputText_roundTrip() {
        val scenario = CompleteScenario(
            scenario = ScenarioEntity(1, "WardrobeV5", 1200, 0.0, false),
            events = listOf(
                CompleteEventEntity(
                    event = EventEntity(1, 1, "Check Wardrobe Lab", 1, 0, true, EventType.IMAGE_EVENT),
                    conditions = listOf(
                        ConditionEntity(
                            id = 10,
                            eventId = 1,
                            name = "In list with Lab",
                            type = ConditionType.ON_TEXT_LIST_CHECK,
                            priority = 0,
                            shouldBeDetected = true,
                            threshold = 80,
                            detectionAreaLeft = 100,
                            detectionAreaTop = 200,
                            detectionAreaRight = 500,
                            detectionAreaBottom = 300,
                            textAlphabet = "CYRILLIC",
                            textListMode = TextListCompareMode.IN_FILE_LIST,
                            textListMatchType = TextMatchType.FUZZY_FULL,
                            textTargetName = "wardrobe",
                            colorSampleLeft = 528,
                            colorSampleTop = 326,
                            colorSampleRight = 672,
                            colorSampleBottom = 374,
                            colorToleranceLab = 18.0f,
                        )
                    ),
                    actions = listOf(
                        CompleteActionEntity(
                            action = ActionEntity(
                                id = 20,
                                eventId = 1,
                                priority = 0,
                                name = "Capture item Lab",
                                type = ActionType.CAPTURE_TEXT,
                                detectionAreaLeft = 100,
                                detectionAreaTop = 200,
                                detectionAreaRight = 500,
                                detectionAreaBottom = 300,
                                textAlphabet = "CYRILLIC",
                                captureTextTargetType = CaptureTargetType.FILE_LIST,
                                captureTextTargetName = "wardrobe",
                                captureDeduplicate = true,
                                colorSampleLeft = 528,
                                colorSampleTop = 326,
                                colorSampleRight = 672,
                                colorSampleBottom = 374,
                                colorToleranceLab = 18.0f,
                            ),
                            gestureFingers = emptyList(),
                            intentExtras = emptyList(),
                            eventsToggle = emptyList(),
                        ),
                        CompleteActionEntity(
                            action = ActionEntity(
                                id = 21,
                                eventId = 1,
                                priority = 1,
                                name = "Answer riddle",
                                type = ActionType.INPUT_TEXT,
                                textToInput = "Зазеркалье",
                                clearBeforeInput = true,
                                pressEnterAfter = true,
                                inputFieldX = 600,
                                inputFieldY = 900,
                                confirmX = 1050,
                                confirmY = 900,
                            ),
                            gestureFingers = emptyList(),
                            intentExtras = emptyList(),
                            eventsToggle = emptyList(),
                        ),
                    ),
                )
            ),
            counters = emptyList(),
        )

        val jsonScenario = scenario.encodeToJsonObject()
        val deserialized = DeserializerFactory.create(DATABASE_VERSION)
            ?.deserializeCompleteScenario(jsonScenario)

        assertEquals(scenario, deserialized)
    }
}