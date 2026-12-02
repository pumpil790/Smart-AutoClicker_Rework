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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.condition.screen.textlist

import com.buzbuz.smartautoclicker.core.domain.model.condition.TextListCompareMode
import com.buzbuz.smartautoclicker.core.domain.model.condition.TextMatchType

data class TextListCheckConditionUiState(
    val canBeSaved: Boolean,
    val name: String,
    val nameError: Boolean,
    val compareMode: TextListCompareMode,
    val targetName: String,
    val targetNameError: Boolean,
    val matchType: TextMatchType,
    val shouldBeDetectedChecked: Boolean,
    val detectionAreaDescription: String,
    val detectionAreaError: Boolean,
    val detectionThreshold: Int,
    val alphabetDesc: String,
    val isColorLabEnabled: Boolean,
    val colorSampleAreaDescription: String,
    val colorSampleAreaError: Boolean,
    val colorToleranceLabText: String,
)
