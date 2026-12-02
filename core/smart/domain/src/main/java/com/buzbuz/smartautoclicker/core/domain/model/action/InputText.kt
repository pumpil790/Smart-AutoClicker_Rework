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
package com.buzbuz.smartautoclicker.core.domain.model.action

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier

/**
 * Action that inputs arbitrary UTF-8 text (Cyrillic, Latin, digits) into an input field
 * via Android Accessibility (`ACTION_SET_TEXT` with Clipboard + `ACTION_PASTE` fallback),
 * including Unity `TouchScreenKeyboard` dialogs, and optionally confirms input (`Enter` / `OK`).
 */
data class InputText(
    override val id: Identifier,
    override val eventId: Identifier,
    override val name: String? = null,
    override var priority: Int = 0,
    val textToInput: String = "",
    val clearBeforeInput: Boolean = true,
    val pressEnterAfter: Boolean = true,
    val inputFieldX: Int? = null,
    val inputFieldY: Int? = null,
    val confirmX: Int? = null,
    val confirmY: Int? = null,
) : Action() {

    override fun hashCodeNoIds(): Int =
        name.hashCode() + textToInput.hashCode() + clearBeforeInput.hashCode() +
                pressEnterAfter.hashCode() + (inputFieldX ?: 0) + (inputFieldY ?: 0) +
                (confirmX ?: 0) + (confirmY ?: 0)

    override fun deepCopy(): InputText = copy(
        name = name?.let { "" + it },
        textToInput = "" + textToInput,
    )
}
