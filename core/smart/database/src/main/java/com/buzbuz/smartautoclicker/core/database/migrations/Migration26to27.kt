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
package com.buzbuz.smartautoclicker.core.database.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.buzbuz.smartautoclicker.core.base.migrations.SQLiteColumn
import com.buzbuz.smartautoclicker.core.base.migrations.getSQLiteTableReference
import com.buzbuz.smartautoclicker.core.database.ACTION_TABLE
import com.buzbuz.smartautoclicker.core.database.CONDITION_TABLE

/**
 * Migration from database v26 to v27.
 *
 * Adds CIE Lab color sample area and tolerance columns to `condition_table` (`ON_TEXT_LIST_CHECK`)
 * and `action_table` (`CAPTURE_TEXT`), plus columns for `ActionType.INPUT_TEXT`.
 */
object Migration26to27 : Migration(26, 27) {

    private val conditionColorSampleLeftColumn = SQLiteColumn.Int("color_sample_left", isNotNull = false)
    private val conditionColorSampleTopColumn = SQLiteColumn.Int("color_sample_top", isNotNull = false)
    private val conditionColorSampleRightColumn = SQLiteColumn.Int("color_sample_right", isNotNull = false)
    private val conditionColorSampleBottomColumn = SQLiteColumn.Int("color_sample_bottom", isNotNull = false)
    private val conditionColorToleranceLabColumn = SQLiteColumn.Double("color_tolerance_lab", isNotNull = false)

    private val actionColorSampleLeftColumn = SQLiteColumn.Int("color_sample_left", isNotNull = false)
    private val actionColorSampleTopColumn = SQLiteColumn.Int("color_sample_top", isNotNull = false)
    private val actionColorSampleRightColumn = SQLiteColumn.Int("color_sample_right", isNotNull = false)
    private val actionColorSampleBottomColumn = SQLiteColumn.Int("color_sample_bottom", isNotNull = false)
    private val actionColorToleranceLabColumn = SQLiteColumn.Double("color_tolerance_lab", isNotNull = false)

    private val actionTextToInputColumn = SQLiteColumn.Text("text_to_input", isNotNull = false)
    private val actionClearBeforeInputColumn = SQLiteColumn.Boolean("clear_before_input", isNotNull = false)
    private val actionPressEnterAfterColumn = SQLiteColumn.Boolean("press_enter_after", isNotNull = false)
    private val actionInputFieldXColumn = SQLiteColumn.Int("input_field_x", isNotNull = false)
    private val actionInputFieldYColumn = SQLiteColumn.Int("input_field_y", isNotNull = false)
    private val actionConfirmXColumn = SQLiteColumn.Int("confirm_x", isNotNull = false)
    private val actionConfirmYColumn = SQLiteColumn.Int("confirm_y", isNotNull = false)

    override fun migrate(db: SupportSQLiteDatabase) {
        db.getSQLiteTableReference(CONDITION_TABLE).alterTableAddColumns(
            setOf(
                conditionColorSampleLeftColumn,
                conditionColorSampleTopColumn,
                conditionColorSampleRightColumn,
                conditionColorSampleBottomColumn,
                conditionColorToleranceLabColumn,
            )
        )

        db.getSQLiteTableReference(ACTION_TABLE).alterTableAddColumns(
            setOf(
                actionColorSampleLeftColumn,
                actionColorSampleTopColumn,
                actionColorSampleRightColumn,
                actionColorSampleBottomColumn,
                actionColorToleranceLabColumn,
                actionTextToInputColumn,
                actionClearBeforeInputColumn,
                actionPressEnterAfterColumn,
                actionInputFieldXColumn,
                actionInputFieldYColumn,
                actionConfirmXColumn,
                actionConfirmYColumn,
            )
        )
    }
}
