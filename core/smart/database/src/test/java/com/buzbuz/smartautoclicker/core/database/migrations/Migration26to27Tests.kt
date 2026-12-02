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

import android.content.Context
import android.os.Build
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.buzbuz.smartautoclicker.core.database.ClickDatabase
import com.buzbuz.smartautoclicker.core.database.entity.ActionType
import com.buzbuz.smartautoclicker.core.database.utils.assertColumnEquals
import com.buzbuz.smartautoclicker.core.database.utils.assertColumnNull
import com.buzbuz.smartautoclicker.core.database.utils.assertCountEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Tests the [Migration26to27]. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class Migration26to27Tests {

    private companion object {
        private const val OLD_DB_VERSION = 26
        private const val NEW_DB_VERSION = 27
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ClickDatabase::class.java,
    )

    private lateinit var dbPath: String

    @Before
    fun setUp() {
        dbPath = ApplicationProvider
            .getApplicationContext<Context>()
            .getDatabasePath("migration-26-27-test").path
    }

    @Test
    fun migrate_existingV26Rows_keptWithNewV27ColumnsNull() {
        helper.createDatabase(dbPath, OLD_DB_VERSION).apply {
            execSQL(
                """
                    INSERT INTO condition_table (id, eventId, name, type, priority, shouldBeDetected,
                        threshold, detection_area_left, detection_area_top, detection_area_right, detection_area_bottom,
                        text_alphabet, text_list_mode, text_list_match_type, text_target_name)
                    VALUES (1, 1, "WardrobeCheck", "ON_TEXT_LIST_CHECK", 0, 1, 80, 100, 200, 500, 300,
                        "CYRILLIC", "IN_FILE_LIST", "FUZZY_SUBSTRING", "wardrobe")
                """.trimIndent()
            )
            execSQL(
                """
                    INSERT INTO action_table (id, eventId, priority, name, type,
                        detection_area_left, detection_area_top, detection_area_right, detection_area_bottom,
                        text_alphabet, capture_text_target_type, capture_text_target_name, capture_deduplicate)
                    VALUES (1, 1, 0, "CaptureItem", "CAPTURE_TEXT",
                        100, 200, 500, 300, "CYRILLIC", "FILE_LIST", "wardrobe", 1)
                """.trimIndent()
            )
            close()
        }

        val dbV27 = helper.runMigrationsAndValidate(dbPath, NEW_DB_VERSION, true, Migration26to27)

        dbV27.query("SELECT * FROM condition_table ORDER BY id").use { cursor ->
            cursor.assertCountEquals(1)
            cursor.moveToFirst()
            cursor.assertColumnEquals("ON_TEXT_LIST_CHECK", "type")
            cursor.assertColumnEquals("wardrobe", "text_target_name")
            cursor.assertColumnNull("color_sample_left")
            cursor.assertColumnNull("color_sample_top")
            cursor.assertColumnNull("color_sample_right")
            cursor.assertColumnNull("color_sample_bottom")
            cursor.assertColumnNull("color_tolerance_lab")
        }

        dbV27.query("SELECT * FROM action_table ORDER BY id").use { cursor ->
            cursor.assertCountEquals(1)
            cursor.moveToFirst()
            cursor.assertColumnEquals(ActionType.CAPTURE_TEXT.name, "type")
            cursor.assertColumnEquals("wardrobe", "capture_text_target_name")
            cursor.assertColumnNull("color_sample_left")
            cursor.assertColumnNull("color_sample_top")
            cursor.assertColumnNull("color_sample_right")
            cursor.assertColumnNull("color_sample_bottom")
            cursor.assertColumnNull("color_tolerance_lab")
            cursor.assertColumnNull("text_to_input")
            cursor.assertColumnNull("clear_before_input")
            cursor.assertColumnNull("press_enter_after")
            cursor.assertColumnNull("input_field_x")
            cursor.assertColumnNull("input_field_y")
            cursor.assertColumnNull("confirm_x")
            cursor.assertColumnNull("confirm_y")
        }

        dbV27.close()
    }
}
