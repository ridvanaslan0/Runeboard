// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.Languages
import com.runeboard.keyboard.engine.TypingEngine
import com.runeboard.keyboard.ime.RuneKeyboardService

class SettingsActivity : Activity() {

    private companion object { const val PICK_PHOTO = 1 }

    private lateinit var prefs: Prefs
    private lateinit var palette: Palette
    private lateinit var statusChip: TextView
    private val statusDot = GradientDrawable()
    private lateinit var previewHolder: LinearLayout
    private lateinit var previewText: TextView

    private val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(applicationContext)
        val initial = Palette.of(this, prefs.theme)
        setTheme(if (initial.night) R.style.AppTheme_Dark else R.style.AppTheme_Light)
        super.onCreate(savedInstanceState)
        palette = Palette.of(this, prefs.theme)

        val root = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(palette.backgroundTop, palette.backgroundBottom),
            )
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(40))
        }
        root.addView(column, FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Hero: rounded brand mark, app name and a live setup-status chip.
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = FrameLayout(this).apply {
            // The rune mark sits on a black tile, like the launcher icon.
            background = GradientDrawable().apply {
                setColor(0xFF000000.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), palette.border)
            }
            elevation = dp(4).toFloat()
            clipToOutline = true
        }
        logo.addView(ImageView(this).apply { setImageResource(R.drawable.ic_rune_mark) }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
        hero.addView(logo, LinearLayout.LayoutParams(dp(60), dp(60)))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(getString(R.string.app_name), 21f, palette.text, bold).apply {
            letterSpacing = -0.02f
            maxLines = 2
        })
        titles.addView(text(getString(R.string.developed_by), 13f, palette.muted, regular).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(3)
            }
        })
        hero.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = dp(14)
        })
        column.addView(hero, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        statusDot.shape = GradientDrawable.OVAL
        statusDot.setSize(dp(8), dp(8))
        statusChip = text("", 13f, palette.muted, medium).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(14), dp(7))
            compoundDrawablePadding = dp(8)
            setCompoundDrawables(statusDot, null, null, null)
        }
        column.addView(statusChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        // Setup steps in one friendly card.
        val setup = card(padding = 14)
        setup.addView(primaryButton(getString(R.string.enable_in_settings)) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)))
        setup.addView(tonalButton(getString(R.string.choose_current_keyboard)) {
            getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(10) })
        setup.addView(note(getString(R.string.enable_help)).apply {
            setPadding(dp(4), 0, dp(4), 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
            bottomMargin = dp(2)
        })
        column.addView(setup, cardParams(top = 18))

        // Live try-out fields, one card of pill inputs.
        section(column, R.string.try_keyboard)
        val fields = card(padding = 10)
        val inputs = listOf(
            field(getString(R.string.field_text), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES),
            field(getString(R.string.field_multiline), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE),
            field(getString(R.string.field_email), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
            field(getString(R.string.field_password), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD),
            field(getString(R.string.field_number), InputType.TYPE_CLASS_NUMBER),
        )
        inputs.forEachIndexed { index, input ->
            fields.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = if (index == 0) 0 else dp(8)
            })
        }
        column.addView(fields, cardParams(top = 0))

        // Language and layout.
        section(column, R.string.language_layout)
        val languageCard = card()
        val language = Languages.of(prefs.language)
        rows(
            languageCard,
            searchRow(
                getString(R.string.language),
                Languages.all.map { "${it.native} · ${it.label}" },
                Languages.all.map { "${it.label} ${it.native} ${it.code} ${it.locale}" },
                { Languages.all.indexOfFirst { it.code == prefs.language }.coerceAtLeast(0) },
            ) { index ->
                val code = Languages.all[index].code
                if (code != prefs.language) {
                    prefs.language = code
                    // Rebuild the screen so every label and the preview use the new language.
                    recreate()
                }
            },
            choiceRow(
                getString(R.string.keyboard_layout),
                language.layouts.map { it.label },
                { language.layouts.indexOf(prefs.layoutFor(prefs.language)).coerceAtLeast(0) },
                { index -> prefs.setLayout(language.code, language.layouts[index]) },
                { buildPreview() },
            ),
        )
        column.addView(languageCard, cardParams(top = 0))

        // Typing behaviour.
        section(column, R.string.typing)
        val typingCard = card()
        rows(
            typingCard,
            toggleRow(getString(R.string.suggestions), { prefs.suggestions }, { prefs.suggestions = it }),
            toggleRow(getString(R.string.autocorrect), { prefs.autocorrect }, { prefs.autocorrect = it }),
            toggleRow(getString(R.string.swipe_typing), { prefs.swipe }, { prefs.swipe = it }),
            toggleRow(getString(R.string.double_space_period), { prefs.doubleSpace }, { prefs.doubleSpace = it }),
            actionRow(getString(R.string.personal_dictionary)) { showPersonalDictionary() },
            actionRow(getString(R.string.reset_learned_words), palette.danger) { confirmResetLearning() },
        )
        column.addView(typingCard, cardParams(top = 0))
        column.addView(note(getString(R.string.typing_help)).apply {
            setPadding(dp(6), 0, dp(6), 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })

        // Appearance.
        section(column, R.string.appearance)
        val lookCard = card()
        rows(
            lookCard,
            choiceRow(
                getString(R.string.theme),
                listOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)),
                { prefs.theme },
                { prefs.theme = it },
                { recreate() },
            ),
            toggleRow(getString(R.string.auto_capitalization), { prefs.autoCaps }, { prefs.autoCaps = it }),
            choiceRow(
                getString(R.string.key_shape),
                listOf(getString(R.string.shape_pill), getString(R.string.shape_rounded), getString(R.string.shape_square)),
                { prefs.shape },
                { prefs.shape = it },
                { buildPreview() },
            ),
            choiceRow(
                getString(R.string.key_style),
                listOf(getString(R.string.style_glass), getString(R.string.style_clear)),
                { if (prefs.clearKeys) 1 else 0 },
                { prefs.clearKeys = it == 1 },
                { buildPreview() },
            ),
            choiceRow(
                getString(R.string.key_height),
                listOf(getString(R.string.height_compact), getString(R.string.height_normal), getString(R.string.height_tall)),
                { prefs.size },
                { prefs.size = it },
                { buildPreview() },
            ),
            toggleRow(getString(R.string.number_row), { prefs.numberRow }, { prefs.numberRow = it }, onChange = { buildPreview() }),
            choiceRow(
                getString(R.string.bottom_gap),
                listOf(getString(R.string.gap_small), getString(R.string.gap_medium), getString(R.string.gap_large)),
                { prefs.bottomGap },
                { prefs.bottomGap = it },
                { buildPreview() },
            ),
            choiceRow(
                getString(R.string.font_weight),
                listOf(getString(R.string.weight_regular), getString(R.string.weight_bold)),
                { if (prefs.bold) 1 else 0 },
                { prefs.bold = it == 1 },
                { buildPreview() },
            ),
            toggleRow(getString(R.string.key_sound), { prefs.sound }, { prefs.sound = it }),
            choiceRow(
                getString(R.string.background),
                listOf(getString(R.string.background_colors), getString(R.string.background_photo), getString(R.string.background_plain)),
                { prefs.background },
                { prefs.background = it },
                { buildPreview() },
            ),
            choiceRow(
                getString(R.string.background_blur),
                listOf(getString(R.string.blur_none), getString(R.string.blur_light), getString(R.string.blur_medium), getString(R.string.blur_strong)),
                { prefs.blur },
                { prefs.blur = it },
                { buildPreview() },
            ),
            actionRow(getString(R.string.choose_background_photo)) {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                startActivityForResult(pick, PICK_PHOTO)
            },
            toggleRow(getString(R.string.vibrate), { prefs.haptics }, { prefs.haptics = it }, onChange = { buildPreview() }),
        )
        column.addView(lookCard, cardParams(top = 0))

        // Live preview of the keyboard itself.
        section(column, R.string.preview)
        previewText = TextView(this).apply {
            hint = getString(R.string.preview_hint)
            textSize = 16f
            setTextColor(palette.text)
            setHintTextColor(palette.muted)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            minHeight = dp(50)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            background = inputBackground()
        }
        column.addView(previewText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        previewHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(palette.surfaceMuted)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), palette.border)
            }
            clipToOutline = true
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        column.addView(previewHolder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })
        buildPreview()

        setContentView(root)
        applyChrome(root)
    }

    @Suppress("DEPRECATION")
    private fun applyChrome(root: ScrollView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            window.navigationBarDividerColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (palette.night) 0 else mask, mask)
            root.setOnApplyWindowInsetsListener { v, insets ->
                val i = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
                )
                v.setPadding(i.left, i.top, i.right, i.bottom)
                insets
            }
            root.requestApplyInsets()
        } else {
            window.statusBarColor = palette.backgroundTop
            window.navigationBarColor = if (palette.night) palette.backgroundBottom else 0xFF0B0B0C.toInt()
            var flags = window.decorView.systemUiVisibility
            flags = if (palette.night) flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            else flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                flags = if (palette.night) flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                else flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_PHOTO || resultCode != RESULT_OK || uri == null) return
        if (Backdrop.save(this, uri)) {
            prefs.background = Backdrop.PHOTO
            recreate()
        } else {
            Toast.makeText(this, getString(R.string.could_not_read_picture), Toast.LENGTH_SHORT).show()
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
        val mine = ComponentName(this, RuneKeyboardService::class.java)
        val enabled = getSystemService(InputMethodManager::class.java).enabledInputMethodList
            .any { it.component() == mine }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val selected = current != null && ComponentName.unflattenFromString(current) == mine
        val (message, color) = when {
            selected -> getString(R.string.status_enabled_selected) to palette.success
            enabled -> getString(R.string.status_enabled_not_selected) to palette.warning
            else -> getString(R.string.status_not_enabled) to palette.danger
        }
        statusChip.text = message
        statusChip.setTextColor(color)
        statusDot.setColor(color)
        statusChip.background = GradientDrawable().apply {
            // Rounded tile corners instead of a full pill, echoing the logo squares.
            cornerRadius = dp(12).toFloat()
            setColor((color and 0x00FFFFFF) or (0x1F shl 24))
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
            override fun openSettings() { previewText.text = getString(R.string.you_are_in_settings) }
            override fun chooseKeyboard() {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
            override fun textBeforeCursor(max: Int): String =
                previewText.text.toString().takeLast(max)
            override fun replaceChars(deleteBefore: Int, text: String) {
                val s = previewText.text.toString()
                previewText.text = s.substring(0, maxOf(0, s.length - deleteBefore)) + text
            }
            // Trying the keyboard here must not add anything to the personal dictionary.
            override val learningAllowed = false
            // A drag on the preview scrolls the settings screen instead of typing a word.
            override val swipeAllowed = false
        })
        previewHolder.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun showPersonalDictionary() {
        val engine = TypingEngine(this, prefs)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val wordsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val input = EditText(this).apply {
            hint = getString(R.string.add_word)
            inputType = InputType.TYPE_CLASS_TEXT
            maxLines = 1
            textSize = 15.5f
            setTextColor(palette.text)
            setHintTextColor(palette.muted)
            background = inputBackground()
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = dp(48)
        }
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        inputRow.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))

        fun refreshList() {
            wordsBox.removeAllViews()
            val words = engine.userWords()
            if (words.isEmpty()) {
                wordsBox.addView(text(getString(R.string.no_words), 13f, palette.muted).apply {
                    setPadding(0, dp(12), 0, dp(12))
                })
            }
            for (word in words) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(46)
                }
                row.addView(text(word, 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val remove = Button(this).apply {
                    text = getString(R.string.remove)
                    isAllCaps = false
                    textSize = 13.5f
                    typeface = medium
                    setTextColor(palette.danger)
                    stateListAnimator = null
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = 0
                    minimumHeight = 0
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = RippleDrawable(
                        ColorStateList.valueOf((palette.danger and 0x00FFFFFF) or (0x24 shl 24)),
                        null,
                        null,
                    )
                    setOnClickListener {
                        engine.removeUserWord(word)
                        refreshList()
                    }
                }
                row.addView(remove)
                wordsBox.addView(row)
            }
        }
        refreshList()
        val add = tileButton(getString(R.string.add), palette.accent, palette.onAccent) {
            engine.addUserWord(input.text.toString())
            input.text.clear()
            refreshList()
        }
        inputRow.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            leftMargin = dp(8)
        })
        layout.addView(inputRow)
        layout.addView(ScrollView(this).apply { addView(wordsBox) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(240)).apply { topMargin = dp(8) })
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.personal_dictionary))
            .setView(layout)
            .setPositiveButton(getString(R.string.close), null)
            .show()
        styleDialog(dialog)
    }

    private fun confirmResetLearning() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.reset_learned_words))
            .setMessage(getString(R.string.reset_learned_message))
            .setNegativeButton(getString(R.string.cancel), null)
            .setPositiveButton(getString(R.string.reset)) { _, _ ->
                TypingEngine(this, prefs).resetLearned()
                Toast.makeText(this, getString(R.string.learned_deleted), Toast.LENGTH_SHORT).show()
                buildPreview()
            }
            .show()
        styleDialog(dialog, palette.danger)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun cardParams(top: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(top) }

    private fun text(value: String, size: Float, color: Int, face: Typeface = regular) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = face
    }

    private fun note(value: String) = text(value, 12.5f, palette.muted).apply {
        setLineSpacing(0f, 1.22f)
    }

    private fun section(column: LinearLayout, titleRes: Int) {
        column.addView(text(getString(titleRes), 12.5f, palette.accent, medium).apply {
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(26)
            bottomMargin = dp(9)
            leftMargin = dp(6)
        })
    }

    private fun card(padding: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(palette.surface)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), palette.border)
        }
        clipToOutline = true
        setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
        elevation = dp(1).toFloat()
    }

    private fun inputBackground(): Drawable {
        fun shape(stroke: Int) = GradientDrawable().apply {
            setColor(palette.surfaceMuted)
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), stroke)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(palette.accent))
            addState(intArrayOf(), shape(palette.border))
        }
    }

    private fun tileButton(value: String, fill: Int, ink: Int, action: () -> Unit): Button {
        val corner = dp(14).toFloat()
        val bg = GradientDrawable().apply { setColor(fill); cornerRadius = corner }
        val mask = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = corner }
        val rippleColor = if (fill == palette.accent) {
            (palette.onAccent and 0x00FFFFFF) or (0x33 shl 24)
        } else {
            (palette.accent and 0x00FFFFFF) or (0x30 shl 24)
        }
        return Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 15f
            typeface = medium
            setTextColor(ink)
            stateListAnimator = null
            background = RippleDrawable(ColorStateList.valueOf(rippleColor), bg, mask)
            gravity = Gravity.CENTER
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(14), 0, dp(14), 0)
            setOnClickListener { action() }
        }
    }

    private fun primaryButton(value: String, action: () -> Unit) =
        tileButton(value, palette.accent, palette.onAccent, action)

    private fun tonalButton(value: String, action: () -> Unit) =
        tileButton(value, palette.highlight, palette.accent, action)

    private fun field(hintText: String, type: Int): EditText {
        val multiline = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            type and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
        return EditText(this).apply {
            hint = hintText
            inputType = type
            textSize = 15.5f
            setTextColor(palette.text)
            setHintTextColor(palette.muted)
            gravity = if (multiline) Gravity.TOP or Gravity.START else Gravity.CENTER_VERTICAL or Gravity.START
            background = inputBackground()
            setPadding(dp(16), if (multiline) dp(12) else 0, dp(16), if (multiline) dp(12) else 0)
            minHeight = dp(50)
        }
    }

    private fun rippleBackground() = RippleDrawable(
        ColorStateList.valueOf((palette.accent and 0x00FFFFFF) or (0x24 shl 24)),
        null,
        null,
    )

    private fun row(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(0), dp(14), dp(0))
        minimumHeight = dp(54)
        background = rippleBackground()
        isClickable = true
        isFocusable = true
        build()
    }

    private fun divider() = View(this).apply {
        setBackgroundColor((palette.text and 0x00FFFFFF) or (0x1A shl 24))
    }

    private fun rows(card: LinearLayout, vararg items: View) {
        items.forEachIndexed { index, view ->
            card.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            if (index < items.size - 1) {
                card.addView(divider(), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1,
                ).apply {
                    leftMargin = dp(18)
                    rightMargin = dp(18)
                })
            }
        }
    }

    private fun chevron(color: Int = palette.muted) = text("›", 20f, color).apply {
        setPadding(dp(6), 0, 0, dp(2))
    }

    private fun toggleRow(
        title: String,
        get: () -> Boolean,
        set: (Boolean) -> Unit,
        onChange: () -> Unit = {},
    ): View {
        val trackOff = if (palette.night) 0xFF303036.toInt() else 0xFFD9D9DF.toInt()
        val toggle = Switch(this).apply {
            isChecked = get()
            showText = false
            // The framework track is an alpha mask, so a solid tile keeps the accent strong.
            trackDrawable = GradientDrawable().apply {
                cornerRadius = dp(13).toFloat()
                setColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(palette.accent, trackOff),
                    ),
                )
                setSize(dp(46), dp(26))
            }
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(palette.onAccent, palette.muted),
            )
            setOnCheckedChangeListener { _, on ->
                set(on)
                onChange()
            }
        }
        val row = row {
            addView(text(title, 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(toggle, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(10) })
        }
        row.setOnClickListener { toggle.toggle() }
        return row
    }

    private fun choiceRow(
        title: String,
        options: List<String>,
        get: () -> Int,
        set: (Int) -> Unit,
        onChange: () -> Unit = {},
    ): View {
        val value = text("", 14f, palette.muted).apply {
            gravity = Gravity.END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(200)
        }
        fun update() { value.text = options[get().coerceIn(options.indices)] }
        update()
        val row = row {
            addView(text(title, 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(value, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(10) })
            addView(chevron())
        }
        row.setOnClickListener {
            val dialog = AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(options.toTypedArray(), get().coerceIn(options.indices)) { d, which ->
                    set(which)
                    update()
                    d.dismiss()
                    onChange()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
            styleDialog(dialog)
        }
        return row
    }

    private fun actionRow(title: String, color: Int = palette.text, action: () -> Unit): View {
        val row = row {
            addView(text(title, 15.5f, color).apply { if (color != palette.text) typeface = medium },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(chevron(if (color == palette.text) palette.muted else color))
        }
        row.setOnClickListener { action() }
        return row
    }

    /**
     * A picker for the long language list: a search field filters by native name, English
     * name, code or locale tag, so 83 entries stay usable without endless scrolling.
     */
    private fun searchRow(
        title: String,
        options: List<String>,
        keys: List<String>,
        get: () -> Int,
        set: (Int) -> Unit,
    ): View {
        val value = text("", 14f, palette.muted).apply {
            gravity = Gravity.END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(190)
        }
        fun update() { value.text = options[get().coerceIn(options.indices)] }
        update()
        val row = row {
            addView(text(title, 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(value, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(10) })
            addView(chevron())
        }
        row.setOnClickListener {
            var filtered = options.indices.toList()
            val search = EditText(this).apply {
                hint = getString(R.string.search_languages)
                setSingleLine()
                textSize = 15.5f
                setTextColor(palette.text)
                setHintTextColor(palette.muted)
                background = inputBackground()
                setPadding(dp(16), 0, dp(16), 0)
                minHeight = dp(48)
            }
            val list = ListView(this).apply {
                choiceMode = ListView.CHOICE_MODE_SINGLE
                divider = ColorDrawable((palette.text and 0x00FFFFFF) or (0x14 shl 24))
                dividerHeight = 1
            }
            fun bind(query: String) {
                val q = query.trim().lowercase()
                filtered = options.indices.filter { q.isEmpty() || keys[it].lowercase().contains(q) }
                list.adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_list_item_single_choice,
                    filtered.map { options[it] },
                )
                val checked = filtered.indexOf(get())
                if (checked >= 0) list.setItemChecked(checked, true)
            }
            bind("")
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = bind(s?.toString().orEmpty())
            })
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(4), dp(20), 0)
                addView(search, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
                addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(340)).apply { topMargin = dp(10) })
            }
            val dialog = AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setNegativeButton(getString(R.string.cancel), null)
                .create()
            list.setOnItemClickListener { _, _, which, _ ->
                set(filtered[which])
                update()
                dialog.dismiss()
            }
            dialog.show()
            styleDialog(dialog)
        }
        return row
    }

    /** Rounded surface, brand-coloured controls and sentence-case dialog buttons. */
    private fun styleDialog(dialog: AlertDialog, positiveColor: Int = palette.accent) {
        dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
            setColor(palette.surface)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), palette.border)
        })
        for (which in intArrayOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
            val button = dialog.getButton(which) ?: continue
            button.isAllCaps = false
            button.textSize = 14.5f
            button.typeface = medium
            button.setTextColor(if (which == AlertDialog.BUTTON_POSITIVE) positiveColor else palette.muted)
        }
    }
}
