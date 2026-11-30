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
package com.buzbuz.smartautoclicker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Point
import android.net.Uri
import android.util.Log

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.common.accessibility.domain.LocalAccessibilityServiceConnection
import com.buzbuz.smartautoclicker.core.display.config.DisplayConfigManager
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingRepository
import com.buzbuz.smartautoclicker.core.smart.debugging.domain.DebuggingRepository
import com.buzbuz.smartautoclicker.feature.backup.domain.Backup
import com.buzbuz.smartautoclicker.feature.backup.domain.BackupRepository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import java.io.File

/**
 * Debug-only BroadcastReceiver enabling automated ADB control for test runners:
 *  - `adb shell am broadcast -a com.buzbuz.smartautoclicker.DEBUG_PLAY`
 *  - `adb shell am broadcast -a com.buzbuz.smartautoclicker.DEBUG_PAUSE`
 *  - `adb shell am broadcast -a com.buzbuz.smartautoclicker.DEBUG_IMPORT_BACKUP --es path "/sdcard/Download/macro.zip" --ez replace_same_name true`
 */
internal class DebugAdbCommandReceiver(
    private val context: Context,
    private val localServiceConnection: LocalAccessibilityServiceConnection,
    private val displayConfigManager: DisplayConfigManager,
    private val smartProcessingRepository: SmartProcessingRepository,
    private val debuggingRepository: DebuggingRepository,
    private val backupRepository: BackupRepository,
    private val smartRepository: IRepository,
) : BroadcastReceiver() {

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(receiverContext: Context?, intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        val action = intent?.action ?: return

        when (action) {
            ACTION_DEBUG_PLAY -> handleDebugPlay(intent)
            ACTION_DEBUG_PAUSE -> handleDebugPause()
            ACTION_DEBUG_IMPORT_BACKUP -> handleDebugImportBackup(intent)
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun handleDebugPlay(intent: Intent) {
        scope.launch {
            if (!localServiceConnection.isServiceStarted()) {
                Log.w(RUNNER_LOG_TAG, "DEBUG_PLAY ignored: overlay/MediaProjection not started")
                return@launch
            }

            // Optional scenario override by id or name while keeping the existing MediaProjection session alive
            val requestedId = intent.getLongExtra(EXTRA_SCENARIO_ID, -1L)
            val requestedName = intent.getStringExtra(EXTRA_SCENARIO_NAME)
            if (requestedId > 0L) {
                smartProcessingRepository.setScenarioId(Identifier(databaseId = requestedId), markAsUsed = false)
            } else if (!requestedName.isNullOrBlank()) {
                val matching = smartRepository.scenarios.first().firstOrNull { it.name == requestedName }
                if (matching != null) {
                    smartProcessingRepository.setScenarioId(matching.id, markAsUsed = false)
                } else {
                    Log.w(RUNNER_LOG_TAG, "DEBUG_PLAY warning: scenario name=\"$requestedName\" not found")
                }
            }

            val currentScenarioId = smartProcessingRepository.scenarioId.value
            if (currentScenarioId == null) {
                Log.w(RUNNER_LOG_TAG, "DEBUG_PLAY ignored: no scenario selected")
                return@launch
            }

            if (smartProcessingRepository.isRunning()) {
                Log.i(RUNNER_LOG_TAG, "DEBUG_PLAY skipped: already running scenarioId=${currentScenarioId.databaseId}")
                return@launch
            }

            Log.i(RUNNER_LOG_TAG, "DEBUG_PLAY scenarioId=${currentScenarioId.databaseId}")
            smartProcessingRepository.startDetection(
                context = context,
                liveDebugging = debuggingRepository.isDebugViewEnabled(),
                generateReport = debuggingRepository.isDebugReportEnabled(),
            )
        }
    }

    private fun handleDebugPause() {
        Log.i(RUNNER_LOG_TAG, "DEBUG_PAUSE")
        smartProcessingRepository.stopDetection()
    }

    private fun handleDebugImportBackup(intent: Intent) {
        val rawPath = intent.getStringExtra(EXTRA_BACKUP_PATH)
        val replaceSameName = intent.getBooleanExtra(EXTRA_REPLACE_SAME_NAME, false)

        if (rawPath.isNullOrBlank()) {
            Log.e(RUNNER_LOG_TAG, "DEBUG_IMPORT_BACKUP status=ERROR reason=\"missing path extra\"")
            return
        }

        val zipUri = if (rawPath.startsWith("content://") || rawPath.startsWith("file://")) {
            Uri.parse(rawPath)
        } else {
            val file = File(rawPath)
            if (!file.exists() || !file.canRead()) {
                Log.e(RUNNER_LOG_TAG, "DEBUG_IMPORT_BACKUP status=ERROR path=\"$rawPath\" reason=\"file not readable\"")
                return
            }
            Uri.fromFile(file)
        }

        val displaySize = displayConfigManager.displayConfig.sizePx.let { size ->
            if (size.x > 0 && size.y > 0) size
            else context.resources.displayMetrics.let { dm -> Point(dm.widthPixels, dm.heightPixels) }
        }

        scope.launch {
            val activeScenarioDbId = smartProcessingRepository.scenarioId.value?.databaseId
            val importedSmartIds = mutableListOf<Long>()
            var replacementForActiveId: Long? = null

            backupRepository.restoreScenarioBackup(
                zipFileUri = zipUri,
                screenSize = displaySize,
                replaceSameName = replaceSameName,
                onSmartScenarioImported = { newId, replacedIds ->
                    importedSmartIds.add(newId)
                    if (activeScenarioDbId != null && activeScenarioDbId in replacedIds) {
                        replacementForActiveId = newId
                    }
                },
            ).collect { state ->
                when (state) {
                    is Backup.Completed -> {
                        replacementForActiveId?.let { newActiveId ->
                            smartProcessingRepository.setScenarioId(
                                identifier = Identifier(databaseId = newActiveId),
                                markAsUsed = false,
                            )
                        }
                        Log.i(
                            RUNNER_LOG_TAG,
                            "DEBUG_IMPORT_BACKUP status=OK path=\"$rawPath\" replace=$replaceSameName " +
                                "success=${state.successCount} failures=${state.failureCount} smartIds=$importedSmartIds",
                        )
                    }

                    is Backup.Error -> {
                        Log.e(
                            RUNNER_LOG_TAG,
                            "DEBUG_IMPORT_BACKUP status=ERROR path=\"$rawPath\" replace=$replaceSameName",
                        )
                    }

                    else -> Unit
                }
            }
        }
    }

    companion object {
        const val ACTION_DEBUG_PLAY = "com.buzbuz.smartautoclicker.DEBUG_PLAY"
        const val ACTION_DEBUG_PAUSE = "com.buzbuz.smartautoclicker.DEBUG_PAUSE"
        const val ACTION_DEBUG_IMPORT_BACKUP = "com.buzbuz.smartautoclicker.DEBUG_IMPORT_BACKUP"

        const val EXTRA_BACKUP_PATH = "path"
        const val EXTRA_REPLACE_SAME_NAME = "replace_same_name"
        const val EXTRA_SCENARIO_ID = "scenario_id"
        const val EXTRA_SCENARIO_NAME = "scenario_name"

        private const val RUNNER_LOG_TAG = "KlickerRunner"

        fun createIntentFilter(): IntentFilter = IntentFilter().apply {
            addAction(ACTION_DEBUG_PLAY)
            addAction(ACTION_DEBUG_PAUSE)
            addAction(ACTION_DEBUG_IMPORT_BACKUP)
        }
    }
}
