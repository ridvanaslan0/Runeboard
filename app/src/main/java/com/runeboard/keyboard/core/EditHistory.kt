// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

/** One keyboard edit: [deleted] text replaced the cursor, then [inserted] was typed. */
data class TextEdit(val deleted: String, val inserted: String)

/**
 * Undo and redo for text the keyboard itself wrote. Holds only the last few edits
 * (never written to disk) and drops the redo steps when a new edit arrives.
 */
class EditHistory(private val limit: Int = 80) {
    private val undoStack = ArrayDeque<TextEdit>()
    private val redoStack = ArrayDeque<TextEdit>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(deleted: String, inserted: String) {
        if (deleted.isEmpty() && inserted.isEmpty()) return
        redoStack.clear()
        val last = undoStack.lastOrNull()
        // Ordinary typing becomes one undo step per run of up to 32 characters.
        if (last != null && last.deleted.isEmpty() && deleted.isEmpty() && last.inserted.length + inserted.length <= 32) {
            undoStack.removeLast()
            undoStack.addLast(TextEdit("", last.inserted + inserted))
        } else {
            undoStack.addLast(TextEdit(deleted, inserted))
        }
        while (undoStack.size > limit) undoStack.removeFirst()
    }

    /** The edit to undo, or null; it moves to the redo stack. */
    fun takeUndo(): TextEdit? {
        val edit = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(edit)
        return edit
    }

    /** The edit to redo, or null; it moves back to the undo stack. */
    fun takeRedo(): TextEdit? {
        val edit = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(edit)
        return edit
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
