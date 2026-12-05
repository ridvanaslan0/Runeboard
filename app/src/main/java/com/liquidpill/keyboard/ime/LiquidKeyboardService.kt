// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ime

import android.app.KeyguardManager
import android.content.ClipboardManager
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
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.liquidpill.keyboard.core.ClipHistory
import com.liquidpill.keyboard.core.FieldKind
import com.liquidpill.keyboard.ui.KeyboardHost
import com.liquidpill.keyboard.ui.KeyboardView
import com.liquidpill.keyboard.ui.Prefs
import com.liquidpill.keyboard.ui.SettingsActivity

/** The input method. It holds no copy of typed text and logs nothing. */
class LiquidKeyboardService : InputMethodService(), KeyboardHost {

    private var keyboard: KeyboardView? = null
    private val history = ClipHistory()
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        readClipboard()?.let(history::add)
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

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // A fresh view picks up changed appearance settings and theme.
        if (!restarting) setInputView(onCreateInputView())
        if (!restarting) keyboard?.configure(fieldKind(info), enterLabel(info))
        updateAutoShift()
        keyboard?.requestApplyInsets()
        // Let the app show through the rounded top corners.
        window.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    }

    /** Never cover the app with the full-screen extract editor in landscape. */
    override fun onEvaluateFullscreenMode() = false

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateAutoShift()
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
        currentInputConnection?.commitText(text, 1)
    }

    override fun backspace() {
        val connection = currentInputConnection ?: return
        if (currentInputEditorInfo?.inputType == InputType.TYPE_NULL) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        if (!connection.getSelectedText(0).isNullOrEmpty()) {
            connection.commitText("", 1)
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
    }

    override fun enter() {
        val info = currentInputEditorInfo ?: return
        val action = enterAction(info)
        if (action != null) currentInputConnection?.performEditorAction(action)
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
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
