// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.liquidpill.keyboard.R
import com.liquidpill.keyboard.ime.LiquidKeyboardService

class SettingsActivity : Activity() {

    private companion object { const val PICK_PHOTO = 1 }

    private lateinit var prefs: Prefs
    private lateinit var palette: Palette
    private lateinit var status: TextView
    private lateinit var previewHolder: LinearLayout
    private lateinit var previewText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        palette = Palette.of(this, 0)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }
        column.addView(ImageView(this).apply { setImageResource(R.drawable.ic_logo) }, LinearLayout.LayoutParams(dp(72), dp(72)))
        column.addView(label(getString(R.string.app_name), 26f))
        column.addView(label("Developed by Rıdvan", 14f))
        status = label("", 16f)
        column.addView(status)

        column.addView(button("1. Enable in Android settings") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        column.addView(button("2. Choose as current keyboard") {
            getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        })
        column.addView(label(
            "Turn on Liquid Pill Keyboard in the list, then choose it with the second button. " +
                "Android shows a standard warning for every third-party keyboard. " +
                "This app has no internet permission and saves no typed text. Clipboard history is held in memory only.", 14f))

        column.addView(label("Try the installed keyboard", 18f))
        column.addView(field("Text", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
        column.addView(field("Multi-line notes", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        column.addView(field("Email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        column.addView(field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        column.addView(field("Number", InputType.TYPE_CLASS_NUMBER))

        column.addView(label("Appearance", 18f))
        column.addView(choice("Theme", listOf("System", "Light", "Dark"), { prefs.theme }) { prefs.theme = it })
        column.addView(choice("Language", listOf("English", "Türkçe"), { if (prefs.turkish) 1 else 0 }) { prefs.turkish = it == 1 })
        column.addView(choice("Auto-capitalization", listOf("Off", "On"), { if (prefs.autoCaps) 1 else 0 }) { prefs.autoCaps = it == 1 })
        column.addView(choice("Key shape", listOf("Pill", "Rounded", "Square"), { prefs.shape }) { prefs.shape = it })
        column.addView(choice("Key style", listOf("Glass", "Clear"), { if (prefs.clearKeys) 1 else 0 }) { prefs.clearKeys = it == 1 })
        column.addView(choice("Key height", listOf("Compact", "Normal", "Tall"), { prefs.size }) { prefs.size = it })
        column.addView(choice("Number row", listOf("Off", "On"), { if (prefs.numberRow) 1 else 0 }) { prefs.numberRow = it == 1 })
        column.addView(choice("Bottom gap", listOf("Small", "Medium", "Large"), { prefs.bottomGap }) { prefs.bottomGap = it })
        column.addView(choice("Font weight", listOf("Regular", "Bold"), { if (prefs.bold) 1 else 0 }) { prefs.bold = it == 1 })
        column.addView(choice("Key sound", listOf("Off", "On"), { if (prefs.sound) 1 else 0 }) { prefs.sound = it == 1 })
        val backgroundChoice = choice("Background", listOf("Colors", "My photo", "Plain"), { prefs.background }) { prefs.background = it }
        column.addView(backgroundChoice)
        column.addView(choice("Background blur", listOf("None", "Light", "Medium", "Strong"), { prefs.blur }) { prefs.blur = it })
        column.addView(button("Choose background photo") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
            startActivityForResult(pick, PICK_PHOTO)
        })
        column.addView(Switch(this).apply {
            text = "Vibrate on key press"
            setTextColor(palette.text)
            isChecked = prefs.haptics
            setOnCheckedChangeListener { _, on -> prefs.haptics = on; buildPreview() }
        })

        column.addView(label("Preview", 18f))
        previewText = label("", 16f)
        column.addView(previewText)
        previewHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(previewHolder)
        buildPreview()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(palette.backgroundTop)
            clipToPadding = false
            addView(column)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val i = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(i.left, i.top, i.right, i.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_PHOTO || resultCode != RESULT_OK || uri == null) return
        if (Backdrop.save(this, uri)) {
            prefs.background = Backdrop.PHOTO
            recreate()
        } else {
            Toast.makeText(this, "Could not read that picture", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    // The keyboard picker is a dialog, so it only changes window focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshStatus()
    }

    private fun refreshStatus() {
        val mine = ComponentName(this, LiquidKeyboardService::class.java)
        val enabled = getSystemService(InputMethodManager::class.java).enabledInputMethodList
            .any { it.component() == mine }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val selected = current != null && ComponentName.unflattenFromString(current) == mine
        status.text = when {
            selected -> "Status: enabled and selected ✓"
            enabled -> "Status: enabled, not yet selected"
            else -> "Status: not enabled"
        }
    }

    private fun android.view.inputmethod.InputMethodInfo.component() = ComponentName(packageName, serviceName)

    private fun buildPreview() {
        previewHolder.removeAllViews()
        previewText.text = ""
        val view = KeyboardView(this, object : KeyboardHost {
            override fun type(text: String) { previewText.append(text) }
            override fun backspace() {
                val s = previewText.text.toString()
                if (s.isNotEmpty()) previewText.text = s.substring(0, s.offsetByCodePoints(s.length, -1))
            }
            override fun enter() { previewText.append("\n") }
            override fun openSettings() { previewText.text = "You are in settings." }
            override fun chooseKeyboard() {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        })
        previewHolder.addView(view)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(palette.text)
        setPadding(0, dp(10), 0, dp(6))
    }

    private fun capsule(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(24).toFloat()
        setStroke(dp(1), palette.border)
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setTextColor(palette.onAccent)
        background = capsule(palette.accent)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(8) }
    }

    private fun field(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        inputType = type
        setTextColor(palette.text)
        setHintTextColor((palette.text and 0x00FFFFFF) or (0x80 shl 24))
    }

    private fun choice(title: String, options: List<String>, get: () -> Int, set: (Int) -> Unit): View {
        val row = Button(this).apply {
            isAllCaps = false
            gravity = Gravity.CENTER
            setTextColor(palette.text)
            background = capsule(palette.keyTop)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(8) }
        }
        fun show() { row.text = "$title: ${options[get().coerceIn(options.indices)]}" }
        row.setOnClickListener {
            set((get() + 1) % options.size)
            show()
            buildPreview()
        }
        show()
        return row
    }
}
