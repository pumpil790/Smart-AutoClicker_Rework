/*
 * Copyright (C) 2025 Kevin Buzeau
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
package com.buzbuz.smartautoclicker.core.common.actions.text

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.buzbuz.smartautoclicker.core.common.actions.model.InputTextResult
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class TextExecutor @Inject constructor() {

    fun writeText(service: AccessibilityService, text: String, validateInput: Boolean) {
        // Find the view to write on
        val focusedItem = service.findTextInputNode() ?: let {
            Log.d(TAG, "Cannot write text, no focused item found")
            return
        }

        // Write the text, if not successful, try to paste it
        if (!focusedItem.writeText(text)) {
            if (!focusedItem.pasteText(service, text)) {
                Log.d(TAG, "Cannot write text, focused item can't be written on")
                return
            }
        }

        // Nothing to validate? We can stop here
        if (validateInput && !focusedItem.validateInput()) {
            Log.d(TAG, "Cannot validate text input, focused item can't be validated")
            return
        }
    }

    suspend fun inputText(
        service: AccessibilityService,
        text: String,
        clearBeforeInput: Boolean,
        pressEnterAfter: Boolean,
        inputFieldX: Int?,
        inputFieldY: Int?,
        confirmX: Int?,
        confirmY: Int?,
        tapAt: suspend (Int, Int) -> Boolean,
    ): InputTextResult {
        // 1. Optional tap on input field to open Unity TouchScreenKeyboard / focus EditText
        if (inputFieldX != null && inputFieldY != null) {
            tapAt(inputFieldX, inputFieldY)
            delay(INPUT_FIELD_OPEN_DELAY_MS)
        }

        // 2. Find editable node with up to 3 attempts across active window & all interactive windows
        var editableNode: AccessibilityNodeInfo? = null
        for (attempt in 0 until FIND_NODE_MAX_ATTEMPTS) {
            editableNode = service.findEditableNode()
            if (editableNode != null) break
            if (attempt < FIND_NODE_MAX_ATTEMPTS - 1) {
                delay(FIND_NODE_RETRY_DELAY_MS)
            }
        }

        if (editableNode == null) {
            Log.w(TAG, "INPUT_TEXT: no editable AccessibilityNodeInfo found after $FIND_NODE_MAX_ATTEMPTS attempts")
            return InputTextResult(method = "NODE_NOT_FOUND", enterStatus = "SKIPPED")
        }

        // 3. Text entry: Method A (ACTION_SET_TEXT) -> fallback Method B (Clipboard + ACTION_PASTE)
        val method = enterTextWithFallback(service, editableNode, text, clearBeforeInput)
        delay(POST_INPUT_DELAY_MS)

        // 4. Optional confirmation (ACTION_IME_ENTER on API 30+, fallback confirm button click, fallback confirmX/Y tap)
        val enterStatus = if (pressEnterAfter) {
            val status = confirmInput(service, editableNode, confirmX, confirmY, tapAt)
            delay(POST_CONFIRM_DELAY_MS)
            status
        } else {
            "SKIPPED"
        }

        return InputTextResult(method = method, enterStatus = enterStatus)
    }

    private fun enterTextWithFallback(
        service: AccessibilityService,
        node: AccessibilityNodeInfo,
        text: String,
        clearBeforeInput: Boolean,
    ): String {
        // Method A: atomic ACTION_SET_TEXT
        val finalText = if (clearBeforeInput) {
            text
        } else {
            (node.text?.toString() ?: "") + text
        }

        if (node.writeText(finalText)) {
            return "SET_TEXT"
        }

        // Method B: Clipboard + optional select-all + ACTION_PASTE
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return "FAILED"
        clipboard.setPrimaryClip(ClipData.newPlainText(CLIPBOARD_LABEL, text))

        if (clearBeforeInput) {
            val existingLen = node.text?.length ?: 0
            if (existingLen > 0) {
                node.performAction(
                    AccessibilityNodeInfo.ACTION_SET_SELECTION,
                    Bundle().apply {
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, existingLen)
                    },
                )
            }
        }

        return if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) "PASTE" else "FAILED"
    }

    private suspend fun confirmInput(
        service: AccessibilityService,
        editableNode: AccessibilityNodeInfo,
        confirmX: Int?,
        confirmY: Int?,
        tapAt: suspend (Int, Int) -> Boolean,
    ): String {
        // On Android 11+ (API 30+), try ACTION_IME_ENTER first
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val imeEnterId = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
            if (editableNode.performAction(imeEnterId)) {
                return "IME_ENTER"
            }
        }

        // Fallback 1: find confirm button in the same window (or any interactive window) and click it
        val confirmButton = findConfirmButtonNode(service, editableNode)
        if (confirmButton != null && clickNodeOrClickableParent(confirmButton)) {
            return "BUTTON_CLICK"
        }

        // Fallback 2: tap explicit confirm coordinates if provided
        if (confirmX != null && confirmY != null) {
            return if (tapAt(confirmX, confirmY)) "TAP_CONFIRM" else "FAILED"
        }

        return "NOT_FOUND"
    }
}

private fun AccessibilityService.findEditableNode(): AccessibilityNodeInfo? {
    // Fast path: input-focused node in active window or global service focus
    rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
        if (focused.isEditableCandidate()) return focused
    }
    findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
        if (focused.isEditableCandidate()) return focused
    }

    // Fallback: traverse all interactive application & system windows (critical for Unity TouchScreenKeyboard)
    val interactiveWindows = try {
        windows
    } catch (ex: Exception) {
        Log.w(TAG, "Failed to retrieve accessibility windows", ex)
        null
    }

    if (!interactiveWindows.isNullOrEmpty()) {
        for (window in interactiveWindows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION &&
                window.type != AccessibilityWindowInfo.TYPE_SYSTEM
            ) {
                continue
            }
            val root = window.root ?: continue
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
                if (focused.isEditableCandidate()) return focused
            }
            root.findFirstEditableNode()?.let { return it }
        }
    }

    // Last resort: DFS on rootInActiveWindow itself
    return rootInActiveWindow?.findFirstEditableNode()
}

private fun AccessibilityNodeInfo.isEditableCandidate(): Boolean =
    (isEditable && isFocusable) || className?.toString() == EDIT_TEXT_CLASS_NAME

private fun AccessibilityNodeInfo.findFirstEditableNode(): AccessibilityNodeInfo? {
    val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
    stack.add(this to 0)

    while (stack.isNotEmpty()) {
        val (node, depth) = stack.removeLast()
        if (node.isVisibleToUser && node.isEditableCandidate()) {
            return node
        }
        if (depth >= EDITABLE_FINDER_MAX_DEPTH) continue

        for (i in node.childCount - 1 downTo 0) {
            node.getChild(i)?.let { child ->
                stack.add(child to (depth + 1))
            }
        }
    }
    return null
}

private fun findConfirmButtonNode(
    service: AccessibilityService,
    editableNode: AccessibilityNodeInfo,
): AccessibilityNodeInfo? {
    // 1. Search within the same window as the editable node first
    editableNode.window?.root?.findConfirmButtonInTree()?.let { return it }
    service.rootInActiveWindow?.findConfirmButtonInTree()?.let { return it }

    // 2. Search across all application/system windows
    val interactiveWindows = try {
        service.windows
    } catch (_: Exception) {
        null
    }
    interactiveWindows?.forEach { window ->
        if (window.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
            window.type == AccessibilityWindowInfo.TYPE_SYSTEM
        ) {
            window.root?.findConfirmButtonInTree()?.let { return it }
        }
    }

    return null
}

private fun AccessibilityNodeInfo.findConfirmButtonInTree(): AccessibilityNodeInfo? {
    val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
    stack.add(this to 0)

    while (stack.isNotEmpty()) {
        val (node, depth) = stack.removeLast()
        if (node.isVisibleToUser && node.isConfirmButtonCandidate()) {
            return node
        }
        if (depth >= EDITABLE_FINDER_MAX_DEPTH) continue

        for (i in node.childCount - 1 downTo 0) {
            node.getChild(i)?.let { child ->
                stack.add(child to (depth + 1))
            }
        }
    }
    return null
}

private fun AccessibilityNodeInfo.isConfirmButtonCandidate(): Boolean {
    if (viewIdResourceName == ANDROID_BUTTON1_ID) return true
    val label = text?.toString()?.trim()?.lowercase()
    if (label != null && label in CONFIRM_BUTTON_LABELS) return true
    val desc = contentDescription?.toString()?.trim()?.lowercase()
    return desc != null && desc in CONFIRM_BUTTON_LABELS
}

private fun clickNodeOrClickableParent(node: AccessibilityNodeInfo): Boolean {
    var current: AccessibilityNodeInfo? = node
    var hops = 0
    while (current != null && hops < 4) {
        if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        current = current.parent
        hops++
    }
    return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
}

private fun AccessibilityService.findTextInputNode(): AccessibilityNodeInfo? =
    findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.findTextInputNode()
        ?: return null

private fun AccessibilityNodeInfo.findTextInputNode(): AccessibilityNodeInfo? {
    val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
    stack.add(this to 0)

    while (stack.isNotEmpty()) {
        // Process next node in stack
        val (node, depth) = stack.removeLast()

        // Check if it is the focused node
        if (node.isFocused) return node
        if (depth >= FOCUS_FINDER_MAX_DEPTH) continue

        // Push children onto the stack
        for (i in node.childCount - 1 downTo 0) {
            node.getChild(i)?.let { child ->
                stack.add(child to (depth + 1))
            }
        }
    }

    Log.d(TAG, "Can't find focusable view for input within children.")
    return null
}

private fun AccessibilityNodeInfo.writeText(textToWrite: String): Boolean =
    performAction(
        AccessibilityNodeInfo.ACTION_SET_TEXT,
        Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToWrite)
        }
    )

private fun AccessibilityNodeInfo.pasteText(service: AccessibilityService, text: String): Boolean {
    val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return false

    clipboard.setPrimaryClip(ClipData.newPlainText("text", text))

    return performAction(AccessibilityNodeInfo.ACTION_PASTE)
}

private fun AccessibilityNodeInfo.validateInput(): Boolean {
    // Recent API just need to request ENTER
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false

    // Check if validation is supported by the view
    val actionImeEnter = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER
    if (!actionList.contains(actionImeEnter)) return false

    return performAction(actionImeEnter.id)
}

private const val FOCUS_FINDER_MAX_DEPTH = 10
private const val EDITABLE_FINDER_MAX_DEPTH = 25
private const val FIND_NODE_MAX_ATTEMPTS = 3
private const val INPUT_FIELD_OPEN_DELAY_MS = 350L
private const val FIND_NODE_RETRY_DELAY_MS = 150L
private const val POST_INPUT_DELAY_MS = 150L
private const val POST_CONFIRM_DELAY_MS = 250L
private const val CLIPBOARD_LABEL = "klicker_input"
private const val EDIT_TEXT_CLASS_NAME = "android.widget.EditText"
private const val ANDROID_BUTTON1_ID = "android:id/button1"
private val CONFIRM_BUTTON_LABELS = setOf("ok", "ок", "готово", "done")
private const val TAG = "TextExecutor"
