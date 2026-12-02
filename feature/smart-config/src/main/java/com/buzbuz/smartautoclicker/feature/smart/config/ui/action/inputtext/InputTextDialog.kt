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

import android.text.InputFilter
import android.text.InputType
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.buzbuz.smartautoclicker.core.common.overlays.base.viewModels
import com.buzbuz.smartautoclicker.core.common.overlays.dialog.OverlayDialog
import com.buzbuz.smartautoclicker.core.common.tutorial.domain.model.monitoring.MonitoredOverlayType
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.DialogNavigationButton
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.setButtonEnabledState
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setChecked
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setDescription
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setError
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setLabel
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnClickListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnTextChangedListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setText
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setTitle
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setupDescriptions
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.DialogConfigActionInputTextBinding
import com.buzbuz.smartautoclicker.feature.smart.config.di.ScenarioConfigViewModelsEntryPoint
import com.buzbuz.smartautoclicker.feature.smart.config.ui.action.OnActionConfigCompleteListener
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.dialogs.showCloseWithoutSavingDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch

class InputTextDialog(
    private val listener: OnActionConfigCompleteListener,
) : OverlayDialog(R.style.ScenarioConfigTheme) {

    override fun tutorialMonitoringTag(): String = MonitoredOverlayType.INPUT_TEXT.name

    private val viewModel: InputTextViewModel by viewModels(
        entryPoint = ScenarioConfigViewModelsEntryPoint::class.java,
        creator = { inputTextViewModel() },
    )

    private lateinit var viewBinding: DialogConfigActionInputTextBinding
    private var initialFieldsBound: Boolean = false

    override fun onCreateView(): ViewGroup {
        viewBinding = DialogConfigActionInputTextBinding.inflate(LayoutInflater.from(context)).apply {
            layoutTopBar.apply {
                dialogTitle.setText(R.string.dialog_title_input_text_action)

                buttonDismiss.setDebouncedOnClickListener { back() }
                buttonSave.apply {
                    visibility = View.VISIBLE
                    setDebouncedOnClickListener {
                        listener.onConfirmClicked()
                        super.back()
                    }
                }
                buttonDelete.apply {
                    visibility = View.VISIBLE
                    setDebouncedOnClickListener {
                        listener.onDeleteClicked()
                        super.back()
                    }
                }
            }

            fieldName.apply {
                setLabel(R.string.generic_name)
                textField.filters = arrayOf<InputFilter>(
                    InputFilter.LengthFilter(context.resources.getInteger(R.integer.name_max_length)),
                )
                setOnTextChangedListener { viewModel.setName(it.toString()) }
            }
            hideSoftInputOnFocusLoss(fieldName.textField)

            fieldTextToInput.apply {
                setLabel(R.string.field_input_text_value_label)
                setOnTextChangedListener { viewModel.setTextToInput(it.toString()) }
            }
            hideSoftInputOnFocusLoss(fieldTextToInput.textField)

            fieldClearBeforeInput.apply {
                setTitle(context.getString(R.string.field_input_text_clear_title))
                setupDescriptions(
                    listOf(
                        context.getString(R.string.field_input_text_clear_desc_disabled),
                        context.getString(R.string.field_input_text_clear_desc_enabled),
                    )
                )
                setOnClickListener { viewModel.toggleClearBeforeInput() }
            }

            fieldPressEnterAfter.apply {
                setTitle(context.getString(R.string.field_input_text_enter_title))
                setupDescriptions(
                    listOf(
                        context.getString(R.string.field_input_text_enter_desc_disabled),
                        context.getString(R.string.field_input_text_enter_desc_enabled),
                    )
                )
                setOnClickListener { viewModel.togglePressEnterAfter() }
            }

            fieldInputFieldX.apply {
                setLabel(R.string.field_input_text_field_x_label)
                textField.inputType = InputType.TYPE_CLASS_NUMBER
                setOnTextChangedListener { viewModel.setInputFieldX(it.toString()) }
            }
            hideSoftInputOnFocusLoss(fieldInputFieldX.textField)

            fieldInputFieldY.apply {
                setLabel(R.string.field_input_text_field_y_label)
                textField.inputType = InputType.TYPE_CLASS_NUMBER
                setOnTextChangedListener { viewModel.setInputFieldY(it.toString()) }
            }
            hideSoftInputOnFocusLoss(fieldInputFieldY.textField)

            fieldConfirmX.apply {
                setLabel(R.string.field_input_text_confirm_x_label)
                textField.inputType = InputType.TYPE_CLASS_NUMBER
                setOnTextChangedListener { viewModel.setConfirmX(it.toString()) }
            }
            hideSoftInputOnFocusLoss(fieldConfirmX.textField)

            fieldConfirmY.apply {
                setLabel(R.string.field_input_text_confirm_y_label)
                textField.inputType = InputType.TYPE_CLASS_NUMBER
                setOnTextChangedListener { viewModel.setConfirmY(it.toString()) }
            }
            hideSoftInputOnFocusLoss(fieldConfirmY.textField)
        }

        return viewBinding.root
    }

    override fun onDialogCreated(dialog: BottomSheetDialog) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                launch { viewModel.isEditingAction.collect(::onActionEditingStateChanged) }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::updateUi) }
            }
        }
    }

    override fun back() {
        if (viewModel.hasUnsavedModifications()) {
            context.showCloseWithoutSavingDialog {
                listener.onDismissClicked()
                super.back()
            }
            return
        }

        listener.onDismissClicked()
        super.back()
    }

    private fun updateUi(uiState: InputTextUiState?) {
        if (uiState == null) return

        viewBinding.apply {
            layoutTopBar.setButtonEnabledState(DialogNavigationButton.SAVE, uiState.canBeSaved)
            if (!initialFieldsBound) {
                initialFieldsBound = true
                fieldName.setText(uiState.name)
                fieldTextToInput.setText(uiState.textToInput)
                fieldInputFieldX.setText(uiState.inputFieldX)
                fieldInputFieldY.setText(uiState.inputFieldY)
                fieldConfirmX.setText(uiState.confirmX)
                fieldConfirmY.setText(uiState.confirmY)
            }
            fieldName.setError(uiState.nameError)

            fieldClearBeforeInput.setChecked(uiState.clearBeforeInput)
            fieldClearBeforeInput.setDescription(if (uiState.clearBeforeInput) 1 else 0)

            fieldPressEnterAfter.setChecked(uiState.pressEnterAfter)
            fieldPressEnterAfter.setDescription(if (uiState.pressEnterAfter) 1 else 0)
        }
    }

    private fun onActionEditingStateChanged(isEditingAction: Boolean) {
        if (!isEditingAction) {
            Log.e(TAG, "Closing InputTextDialog because there is no action edited")
            finish()
        }
    }
}

private const val TAG = "InputTextDialog"
