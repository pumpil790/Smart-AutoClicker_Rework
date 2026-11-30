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
package com.buzbuz.smartautoclicker.core.processing.tests

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.code.smart.detectionmodels.text.domain.OCRAlphabet
import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.common.actions.AndroidActionExecutor
import com.buzbuz.smartautoclicker.core.detection.DetectionResult
import com.buzbuz.smartautoclicker.core.detection.ImageDetector
import com.buzbuz.smartautoclicker.core.detection.TextReadResult
import com.buzbuz.smartautoclicker.core.display.config.DisplayConfig
import com.buzbuz.smartautoclicker.core.display.config.DisplayConfigManager
import com.buzbuz.smartautoclicker.core.domain.model.AND
import com.buzbuz.smartautoclicker.core.domain.model.action.CaptureText
import com.buzbuz.smartautoclicker.core.domain.model.action.ChangeCounter
import com.buzbuz.smartautoclicker.core.domain.model.action.Click
import com.buzbuz.smartautoclicker.core.domain.model.action.ToggleEvent
import com.buzbuz.smartautoclicker.core.domain.model.action.position.CoordinatesValue
import com.buzbuz.smartautoclicker.core.domain.model.action.position.Position
import com.buzbuz.smartautoclicker.core.domain.model.action.toggleevent.EventToggle
import com.buzbuz.smartautoclicker.core.domain.model.condition.ScreenCondition
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.counter.CounterOperationValue
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.processing.data.processor.RUNNER_LOG_TAG
import com.buzbuz.smartautoclicker.core.processing.data.processor.ScenarioProcessor
import com.buzbuz.smartautoclicker.core.processing.data.scaling.ScalingManager

import io.mockk.MockKAnnotations
import io.mockk.every
import io.mockk.impl.annotations.RelaxedMockK
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

import java.io.PrintWriter
import java.io.StringWriter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ProcessingStateDumpAndTelemetryTests {

    @RelaxedMockK private lateinit var mockImageDetector: ImageDetector
    @RelaxedMockK private lateinit var mockAndroidExecutor: AndroidActionExecutor
    @RelaxedMockK private lateinit var mockDisplayConfigManager: DisplayConfigManager
    @RelaxedMockK private lateinit var mockScreenBitmap: Bitmap

    private lateinit var context: Context
    private lateinit var scalingManager: ScalingManager

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ShadowLog.clear()
        context = ApplicationProvider.getApplicationContext()

        every { mockAndroidExecutor.getHeldPointer() } returns null
        every { mockDisplayConfigManager.displayConfig } returns DisplayConfig(
            sizePx = Point(1080, 2400),
            orientation = 1,
            safeInsetTopPx = 0,
            roundedCorners = emptyMap(),
        )
        scalingManager = ScalingManager(mockDisplayConfigManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun runnerLogcatTelemetryAndDumpsysStateSnapshot() = runTest {
        val scenarioId = Identifier(databaseId = 100L)
        val ev1Id = Identifier(databaseId = 10L)
        val ev2Id = Identifier(databaseId = 20L)
        val area = Rect(100, 500, 900, 900)

        val event1 = ScreenEvent(
            id = ev1Id,
            scenarioId = scenarioId,
            name = "Select Dolina",
            conditionOperator = AND,
            priority = 0,
            enabledOnStart = true,
            keepDetecting = false,
            cooldownMs = 0L,
            conditions = listOf(
                ScreenCondition.Text(
                    id = Identifier(databaseId = 11L),
                    eventId = ev1Id,
                    name = "Dolina text",
                    threshold = 20,
                    shouldBeDetected = true,
                    priority = 0,
                    text = "Долину",
                    detectionArea = area,
                    alphabet = OCRAlphabet.CYRILLIC,
                )
            ),
            actions = listOf(
                CaptureText(
                    id = Identifier(databaseId = 101L),
                    eventId = ev1Id,
                    name = "Save title",
                    priority = 0,
                    detectionArea = area,
                    alphabet = OCRAlphabet.CYRILLIC,
                    targetType = CaptureText.TargetType.STRING_VAR,
                    targetName = "choice_text",
                ),
                Click(
                    id = Identifier(databaseId = 102L),
                    eventId = ev1Id,
                    name = "Tap button",
                    priority = 1,
                    pressDuration = 50L,
                    position = Position.Coordinates(
                        x = CoordinatesValue.Literal(420),
                        y = CoordinatesValue.Literal(700),
                    ),
                ),
                ChangeCounter(
                    id = Identifier(databaseId = 103L),
                    eventId = ev1Id,
                    name = "Inc clicks",
                    priority = 2,
                    counterName = "steps",
                    operation = ChangeCounter.OperationType.ADD,
                    operationValue = CounterOperationValue.Number(1.0),
                ),
                ToggleEvent(
                    id = Identifier(databaseId = 104L),
                    eventId = ev1Id,
                    name = "Swap events",
                    priority = 3,
                    toggleAll = false,
                    eventToggles = listOf(
                        EventToggle(Identifier(databaseId = 1L), Identifier(databaseId = 104L), ev1Id, ToggleEvent.ToggleType.DISABLE),
                        EventToggle(Identifier(databaseId = 2L), Identifier(databaseId = 104L), ev2Id, ToggleEvent.ToggleType.ENABLE),
                    ),
                ),
            ),
        )

        val event2 = ScreenEvent(
            id = ev2Id,
            scenarioId = scenarioId,
            name = "Next screen",
            conditionOperator = AND,
            priority = 1,
            enabledOnStart = false,
            keepDetecting = false,
            cooldownMs = 0L,
            conditions = emptyList(),
            actions = emptyList(),
        )

        val screenEvents = listOf(event1, event2)
        scalingManager.startScaling(quality = 2400.0, screenEvents = screenEvents)

        every { mockImageDetector.detectText(any(), any(), any(), any()) } returns DetectionResult(
            isDetected = true,
            confidenceRate = 100.0,
            position = Point(420, 700),
            size = Point(200, 50),
        )
        every { mockImageDetector.readText(any(), any()) } returns TextReadResult(
            text = "Хочу лучше узнать Долину.",
            confidence = 0.99f,
            boundingBox = Rect(300, 675, 540, 725),
        )

        val processor = ScenarioProcessor(
            processingTag = "test",
            imageDetector = mockImageDetector,
            scalingManager = scalingManager,
            randomize = false,
            screenEvents = screenEvents,
            triggerEvents = emptyList(),
            counters = listOf(Counter(counterName = "steps", defaultValue = 0.0, scenarioId = scenarioId)),
            androidExecutor = mockAndroidExecutor,
            bitmapSupplier = { _, _, _ -> null },
            onStopRequested = {},
            progressListener = null,
        )

        processor.onScenarioStart(context)
        processor.process(mockScreenBitmap)

        // 1. Verify KlickerRunner logcat telemetry emitted all required structured events
        val runnerLogs = ShadowLog.getLogsForTag(RUNNER_LOG_TAG).map { it.msg }
        assertTrue("Expected OCR_MATCH log, got: $runnerLogs", runnerLogs.any { it.contains("OCR_MATCH type=TEXT target=\"Долину\"") })
        assertTrue("Expected EVENT_FIRED log, got: $runnerLogs", runnerLogs.any { it.contains("EVENT_FIRED id=10 prio=0 name=\"Select Dolina\"") })
        assertTrue("Expected CAPTURE log, got: $runnerLogs", runnerLogs.any { it.contains("CAPTURE target=STRING_VAR:choice_text text=\"Хочу лучше узнать Долину.\"") })
        assertTrue("Expected CLICK log, got: $runnerLogs", runnerLogs.any { it.contains("CLICK event=\"Select Dolina\" action=\"Tap button\" x=420 y=700") })
        assertTrue("Expected TOGGLE log, got: $runnerLogs", runnerLogs.any { it.contains("TOGGLE event=\"Select Dolina\" changes=10:DISABLE,20:ENABLE") })

        // 2. Verify dumpsys output contains runtime ENABLED/DISABLED statuses, counters, and string variables
        val sw = StringWriter()
        processor.dump(PrintWriter(sw))
        val dumpText = sw.toString()

        assertTrue("Dump must include DISABLED ev1:\n$dumpText", dumpText.contains("[DISABLED] id=10 prio=0 name=\"Select Dolina\""))
        assertTrue("Dump must include ENABLED ev2:\n$dumpText", dumpText.contains("[ENABLED] id=20 prio=1 name=\"Next screen\""))
        assertTrue("Dump must include counter steps=1.0:\n$dumpText", dumpText.contains("steps=1.0"))
        assertTrue("Dump must include string var choice_text:\n$dumpText", dumpText.contains("choice_text=\"Хочу лучше узнать Долину.\""))
    }
}
