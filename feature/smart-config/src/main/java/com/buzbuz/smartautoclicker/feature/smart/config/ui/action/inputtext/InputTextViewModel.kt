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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.action.inputtext

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buzbuz.smartautoclicker.core.domain.model.action.InputText
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

class InputTextViewModel @Inject constructor(
    private val editionRepository: EditionRepository,
) : ViewModel() {

    private val configuredAction = editionRepository.editionState.editedActionState
        .mapNotNull { it.value }
        .filterIsInstance<InputText>()

    private val editedActionHasChanged: StateFlow<Boolean> =
        editionRepository.editionState.editedActionState
            .map { it.hasChanged }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val uiState: StateFlow<InputTextUiState?> = configuredAction
        .map { it.toUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(FlowPreview::class)
    val isEditingAction: Flow<Boolean> = editionRepository.isEditingAction
        .distinctUntilChanged()
        .debounce(1000)

    fun hasUnsavedModifications(): Boolean = editedActionHasChanged.value

    fun setName(name: String) {
        updateEditedAction { it.copy(name = name) }
    }

    fun setTextToInput(text: String) {
        updateEditedAction { it.copy(textToInput = text) }
    }

    fun toggleClearBeforeInput() {
        updateEditedAction { it.copy(clearBeforeInput = !it.clearBeforeInput) }
    }

    fun togglePressEnterAfter() {
        updateEditedAction { it.copy(pressEnterAfter = !it.pressEnterAfter) }
    }

    fun setInputFieldX(raw: String) {
        updateEditedAction { it.copy(inputFieldX = raw.trim().toIntOrNull()) }
    }

    fun setInputFieldY(raw: String) {
        updateEditedAction { it.copy(inputFieldY = raw.trim().toIntOrNull()) }
    }

    fun setConfirmX(raw: String) {
        updateEditedAction { it.copy(confirmX = raw.trim().toIntOrNull()) }
    }

    fun setConfirmY(raw: String) {
        updateEditedAction { it.copy(confirmY = raw.trim().toIntOrNull()) }
    }

    private fun updateEditedAction(closure: (oldValue: InputText) -> InputText?) {
        editionRepository.editionState.getEditedAction<InputText>()?.let { action ->
            closure(action)?.let { newValue ->
                editionRepository.updateEditedAction(newValue)
            }
        }
    }

    private fun InputText.toUiState(): InputTextUiState =
        InputTextUiState(
            canBeSaved = isComplete(),
            name = name ?: "",
            nameError = name.isNullOrEmpty(),
            textToInput = textToInput,
            clearBeforeInput = clearBeforeInput,
            pressEnterAfter = pressEnterAfter,
            inputFieldX = inputFieldX?.toString() ?: "",
            inputFieldY = inputFieldY?.toString() ?: "",
            confirmX = confirmX?.toString() ?: "",
            confirmY = confirmY?.toString() ?: "",
        )
}
