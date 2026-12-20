// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ime

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.icu.text.BreakIterator
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.ClipHistory
import com.runeboard.keyboard.core.EditHistory
import com.runeboard.keyboard.core.EmojiKeywordStore
import com.runeboard.keyboard.core.FieldKind
import com.runeboard.keyboard.engine.TypingEngines
import com.runeboard.keyboard.net.GiphyRepository
import com.runeboard.keyboard.ui.Backdrop
import com.runeboard.keyboard.ui.KeyboardHost
import com.runeboard.keyboard.ui.KeyboardView
import com.runeboard.keyboard.ui.Palette
import com.runeboard.keyboard.ui.Prefs
import com.runeboard.keyboard.ui.SettingsActivity
import com.runeboard.keyboard.ui.StickerImages

/** The input method. It holds no copy of typed text and logs nothing. */
class RuneKeyboardService : InputMethodService(), KeyboardHost {

    private var keyboard: KeyboardView? = null
    private val history = ClipHistory()
    /** Undo/redo of edits the keyboard wrote in the current field. */
    private val edits = EditHistory()
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        readClipboard()?.let { text ->
            history.add(text)
            // Gboard-like: the new clip sits in the top bar for a few seconds.
            keyboard?.showClipSuggestion(text)
        }
        keyboard?.refreshClipboard()
    }

    override fun onCreate() {
        super.onCreate()
        clipboard.addPrimaryClipChangedListener(clipListener)
    }

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    /** Releases cached pictures and dictionaries when Android is low on memory. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            StickerImages.trim()
            GiphyRepository.get(this).trimMemory()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            Backdrop.trim()
            EmojiKeywordStore.trim()
            TypingEngines.trim()
        }
    }

    /** The keyboard was hidden: stop listening, translating and searching so nothing runs in the background. */
    override fun onWindowHidden() {
        super.onWindowHidden()
        keyboard?.onKeyboardHidden()
    }

    /** The current clipboard text, unless the copying app marked it as sensitive. */
    private fun readClipboard(): String? {
        val clip = clipboard.primaryClip ?: return null
        if (clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).text?.toString()
    }

    /** Nothing is shown on the lock screen. */
    override fun clips(): List<String> {
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return emptyList()
        readClipboard()?.let(history::add)
        return history.items
    }

    override fun clearClips() = history.clear(readClipboard())

    override fun pinnedClips(): Set<String> = history.items.filter(history::isPinned).toSet()

    override fun toggleClipPin(text: String) = history.togglePin(text)

    override fun onCreateInputView(): View = KeyboardView(this, this).also { view ->
        keyboard = view
        // Keep the bottom row clear of the navigation bar on edge-to-edge devices.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val left = view.paddingLeft
            val top = view.paddingTop
            val right = view.paddingRight
            val bottom = view.paddingBottom
            view.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                v.setPadding(left + bars.left, top, right + bars.right, bottom + bars.bottom)
                insets
            }
        }
    }

    override fun onStartInput(info: EditorInfo, restarting: Boolean) {
        super.onStartInput(info, restarting)
        if (!restarting) edits.clear()
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // A fresh view picks up changed appearance settings and theme.
        if (!restarting) setInputView(onCreateInputView())
        if (!restarting) keyboard?.configure(fieldKind(info), enterLabel(info))
        updateAutoShift()
        keyboard?.requestApplyInsets()
        // Let the app show through the rounded top corners.
        window.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        drawBehindNavigationBar()
    }

    // Some phones apply their own bar colour when the window is shown, so set it again then.
    override fun onWindowShown() {
        super.onWindowShown()
        drawBehindNavigationBar()
        keyboard?.requestApplyInsets()
    }

    /**
     * Lets the keyboard background continue under the navigation bar instead of leaving a
     * black strip. The insets listener keeps the keys above the bar.
     */
    @Suppress("DEPRECATION") // The bar colour still matters before Android 15 and on some ROMs.
    private fun drawBehindNavigationBar() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val frame = window.window ?: return
        frame.setDecorFitsSystemWindows(false)
        frame.navigationBarColor = Color.TRANSPARENT
        frame.navigationBarDividerColor = Color.TRANSPARENT
        frame.isNavigationBarContrastEnforced = false
        // Dark bar icons on a light keyboard, light ones on a dark keyboard.
        val prefs = Prefs(this)
        val darkText = Color.red(Palette.of(this, prefs.theme, prefs.colorOverrides(), prefs.keyAlpha).text) < 128
        val flag = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        frame.insetsController?.setSystemBarsAppearance(if (darkText) flag else 0, flag)
    }

    /** Never cover the app with the full-screen extract editor in landscape. */
    override fun onEvaluateFullscreenMode() = false

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateAutoShift()
        // The cursor may have moved to another word, so the suggestions are re-read.
        keyboard?.refreshSuggestions()
    }

    private fun updateAutoShift() {
        // When off, Shift is left entirely to the user.
        if (!Prefs(this).autoCaps) return
        val info = currentInputEditorInfo ?: return
        val connection = currentInputConnection ?: return
        val capitalise = info.inputType != InputType.TYPE_NULL &&
            fieldKind(info) == FieldKind.TEXT &&
            connection.getCursorCapsMode(info.inputType) != 0
        keyboard?.autoShift(capitalise)
    }

    private fun fieldKind(info: EditorInfo): FieldKind {
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> FieldKind.NUMBER
            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> FieldKind.PASSWORD
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldKind.EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URI
                else -> FieldKind.TEXT
            }
            else -> FieldKind.TEXT
        }
    }

    /** The editor action to run on Enter, or null when Enter should be a plain key. */
    private fun enterAction(info: EditorInfo): Int? {
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return null
        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        return action.takeUnless { it == EditorInfo.IME_ACTION_NONE || it == EditorInfo.IME_ACTION_UNSPECIFIED }
    }

    private fun enterLabel(info: EditorInfo): String = when (enterAction(info)) {
        EditorInfo.IME_ACTION_GO -> "Go"
        EditorInfo.IME_ACTION_SEARCH -> "Search"
        EditorInfo.IME_ACTION_SEND -> "Send"
        EditorInfo.IME_ACTION_NEXT -> "Next"
        EditorInfo.IME_ACTION_DONE -> "Done"
        EditorInfo.IME_ACTION_PREVIOUS -> "Prev"
        else -> "⏎"
    }

    override fun type(text: String) {
        val connection = currentInputConnection ?: return
        connection.commitText(text, 1)
        edits.record("", text)
    }

    /**
     * Offers a bundled GIF/sticker as rich content first. Editors that do not accept
     * commitContent get the same file on the clipboard for a normal paste.
     */
    override fun commitMedia(asset: String, mimeType: String): Boolean {
        val connection = currentInputConnection
        if (connection != null) {
            val uri = MediaProvider.uriFor(this, asset)
            val description = ClipDescription("Runeboard", arrayOf(mimeType))
            val content = InputContentInfo(uri, description, null)
            try {
                if (connection.commitContent(content, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)) {
                    return true
                }
            } catch (e: Exception) {
                // Editors may refuse the content URI; the clipboard fallback below still works.
            }
        }
        return copyMedia(asset, mimeType)
    }

    private fun copyMedia(asset: String, mimeType: String): Boolean {
        val uri = MediaProvider.uriFor(this, asset)
        val clip = ClipData(ClipDescription("Runeboard", arrayOf(mimeType)), ClipData.Item(uri))
        return try {
            clipboard.setPrimaryClip(clip)
            val message = if (mimeType == "image/gif") R.string.gif_copied else R.string.sticker_copied
            Toast.makeText(this, getString(message), Toast.LENGTH_SHORT).show()
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun textBeforeCursor(max: Int): String =
        currentInputConnection?.getTextBeforeCursor(max, 0)?.toString().orEmpty()

    override fun replaceChars(deleteBefore: Int, text: String) {
        val connection = currentInputConnection ?: return
        val deleted = if (deleteBefore > 0) connection.getTextBeforeCursor(deleteBefore, 0)?.toString().orEmpty() else ""
        if (deleteBefore > 0) connection.deleteSurroundingText(deleteBefore, 0)
        if (text.isNotEmpty()) connection.commitText(text, 1)
        edits.record(deleted, text)
    }

    /**
     * Password fields and editors that ask for no personalised learning are never
     * used to train the dictionary. The same rule keeps the settings preview clean.
     */
    override val learningAllowed: Boolean
        get() {
            val info = currentInputEditorInfo ?: return false
            if (info.inputType == InputType.TYPE_NULL) return false
            if ((info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return false
            // Ordinary text only: never learn from passwords, emails, URIs or numbers.
            return fieldKind(info) == FieldKind.TEXT
        }

    override fun backspace() {
        val connection = currentInputConnection ?: return
        if (currentInputEditorInfo?.inputType == InputType.TYPE_NULL) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty()) {
            connection.commitText("", 1)
            edits.record(selected, "")
            return
        }
        val before = connection.getTextBeforeCursor(64, 0)
        if (before.isNullOrEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        // Delete one visible character, so joined emoji and flags go in one press.
        val text = before.toString()
        val breaks = BreakIterator.getCharacterInstance()
        breaks.setText(text)
        breaks.last()
        val start = breaks.previous()
        val length = if (start == BreakIterator.DONE) 1 else text.length - start
        connection.deleteSurroundingText(length, 0)
        edits.record(text.substring(text.length - length), "")
    }

    /** Swipe-to-delete: removes the word before the cursor together with the spaces after it. */
    override fun deleteWord() {
        val connection = currentInputConnection ?: return
        if (currentInputEditorInfo?.inputType == InputType.TYPE_NULL) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        if (!connection.getSelectedText(0).isNullOrEmpty()) {
            connection.commitText("", 1)
            return
        }
        val before = connection.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        if (before.isEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val breaks = BreakIterator.getWordInstance()
        breaks.setText(before)
        breaks.last()
        var cut = before.length
        var start = breaks.previous()
        // Skip the whitespace after the word first, then remove the word itself.
        while (start != BreakIterator.DONE && before.substring(start, cut).isBlank()) {
            cut = start
            start = breaks.previous()
        }
        val delete = if (start == BreakIterator.DONE) cut else cut - start
        if (delete <= 0) return
        val count = delete.coerceAtMost(before.length)
        connection.deleteSurroundingText(count, 0)
        edits.record(before.substring(before.length - count), "")
    }

    override fun pasteClipboard(): Boolean {
        val text = readClipboard() ?: return false
        val connection = currentInputConnection ?: return false
        connection.commitText(text, 1)
        edits.record("", text)
        return true
    }

    override fun undo(): Boolean {
        val connection = currentInputConnection ?: return false
        val edit = edits.takeUndo() ?: return false
        if (edit.inserted.isNotEmpty()) connection.deleteSurroundingText(edit.inserted.length, 0)
        if (edit.deleted.isNotEmpty()) connection.commitText(edit.deleted, 1)
        return true
    }

    override fun redo(): Boolean {
        val connection = currentInputConnection ?: return false
        val edit = edits.takeRedo() ?: return false
        if (edit.deleted.isNotEmpty()) connection.deleteSurroundingText(edit.deleted.length, 0)
        if (edit.inserted.isNotEmpty()) connection.commitText(edit.inserted, 1)
        return true
    }

    override fun enter() {
        val info = currentInputEditorInfo ?: return
        val action = enterAction(info)
        if (action != null) currentInputConnection?.performEditorAction(action)
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }

    /** Moves the caret one character left or right, keeping joined emoji in one piece. */
    override fun moveCursor(left: Boolean) {
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(100000, 0)?.toString() ?: return
        val after = connection.getTextAfterCursor(100000, 0)?.toString().orEmpty()
        val target = if (left) {
            if (before.isEmpty()) return
            val breaks = BreakIterator.getCharacterInstance()
            breaks.setText(before)
            breaks.last()
            val start = breaks.previous()
            if (start == BreakIterator.DONE) 0 else start
        } else {
            if (after.isEmpty()) return
            val breaks = BreakIterator.getCharacterInstance()
            breaks.setText(after)
            val end = breaks.next()
            val step = if (end == BreakIterator.DONE || end <= 0) 1 else end
            before.length + step.coerceAtMost(after.length)
        }
        connection.setSelection(target, target)
    }

    override fun selectAll(): Boolean {
        val connection = currentInputConnection ?: return false
        val before = connection.getTextBeforeCursor(100000, 0) ?: return false
        val after = connection.getTextAfterCursor(100000, 0) ?: ""
        val total = before.length + after.length
        if (total == 0) return false
        connection.setSelection(0, total)
        return true
    }

    override fun copySelection(): Boolean {
        val connection = currentInputConnection ?: return false
        val text = connection.getSelectedText(0)?.toString().orEmpty()
        if (text.isEmpty()) return false
        return try {
            clipboard.setPrimaryClip(ClipData.newPlainText("Runeboard", text))
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun cutSelection(): Boolean {
        if (!copySelection()) return false
        currentInputConnection?.commitText("", 1)
        return true
    }

    override fun shareSelection(): Boolean {
        val connection = currentInputConnection ?: return false
        val text = connection.getSelectedText(0)?.toString().orEmpty()
        if (text.isBlank()) return false
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(send, getString(R.string.share_selected))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { startActivity(chooser) }.isSuccess
    }

    override fun openSettings() {
        // The settings screen is unavailable before the first unlock after a reboot.
        runCatching {
            startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun chooseKeyboard() {
        getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }
}
