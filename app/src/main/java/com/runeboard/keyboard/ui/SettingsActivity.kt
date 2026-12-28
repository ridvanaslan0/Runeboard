// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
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
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.runeboard.keyboard.BuildConfig
import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.Languages
import com.runeboard.keyboard.core.ThemeCodec
import com.runeboard.keyboard.core.ToolbarLayout
import com.runeboard.keyboard.engine.TypingEngine
import com.runeboard.keyboard.ime.RuneKeyboardService
import java.io.ByteArrayOutputStream

class SettingsActivity : Activity() {

    private companion object {
        const val PICK_PHOTO = 1
        const val PICK_SOUND = 2
        const val OPEN_THEME = 3
        const val SAVE_THEME = 4
        const val PICK_FONT = 5
        const val PICK_STICKER = 6
        const val MAX_THEME_BYTES = 64 * 1024
    }

    private lateinit var prefs: Prefs
    private lateinit var palette: Palette
    private lateinit var statusChip: TextView
    private val statusDot = GradientDrawable()
    private lateinit var previewHolder: LinearLayout
    private lateinit var previewText: TextView
    /** Pack that receives the next picked sticker picture, and the open management dialog. */
    private var stickerPackForPick: String? = null
    private var stickerDialog: AlertDialog? = null

    private val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(applicationContext)
        val initial = Palette.of(this, prefs.theme)
        setTheme(if (initial.night) R.style.AppTheme_Dark else R.style.AppTheme_Light)
        super.onCreate(savedInstanceState)
        // First run after install: set things up with the wizard, then come back here.
        if (!prefs.wizardDone) {
            startActivity(Intent(this, WizardActivity::class.java))
            finish()
            return
        }
        palette = Palette.of(this, prefs.theme, prefs.colorOverrides(), prefs.keyAlpha)

        // Four separate pages under one bottom bar: no single long scroll.
        val glass = prefs.surfaceStyle == 0
        val root = FrameLayout(this).apply {
            background = if (glass) {
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(palette.backgroundTop, palette.backgroundBottom),
                )
            } else {
                // Material 3 keeps one flat surface colour.
                GradientDrawable().apply { setColor(palette.backgroundTop) }
            }
        }
        val pageHost = FrameLayout(this)
        root.addView(pageHost, FrameLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT,
        ))
        val pages = mutableListOf<ScrollView>()
        fun newPage(): LinearLayout {
            val scroll = ScrollView(this).apply {
                isFillViewport = true
                clipToPadding = false
                visibility = View.GONE
            }
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(120))
            }
            scroll.addView(page, FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            pageHost.addView(scroll, FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT,
            ))
            pages.add(scroll)
            return page
        }

        // Page 1: set-up and live try-out fields.
        val homePage = newPage()
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = FrameLayout(this).apply {
            // The rune mark sits on a black tile, like the launcher icon.
            background = GradientDrawable().apply {
                setColor(0xFF000000.toInt())
                cornerRadius = dp(if (glass) 18 else 12).toFloat()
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
        homePage.addView(hero, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        statusDot.shape = GradientDrawable.OVAL
        statusDot.setSize(dp(8), dp(8))
        statusChip = text("", 13f, palette.muted, medium).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(14), dp(7))
            compoundDrawablePadding = dp(8)
            setCompoundDrawables(statusDot, null, null, null)
        }
        homePage.addView(statusChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        // Setup steps in one friendly card.
        section(homePage, R.string.setup_title)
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
        homePage.addView(setup, cardParams(top = 18))

        // Live try-out fields, one card of pill inputs.
        section(homePage, R.string.try_keyboard)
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
        homePage.addView(fields, cardParams(top = 0))

        // Page 2: language, typing behaviour and sticker packs.
        val typingPage = newPage()
        section(typingPage, R.string.language_layout)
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
        typingPage.addView(languageCard, cardParams(top = 0))

        section(typingPage, R.string.typing)
        val typingCard = card()
        val quickNames = QuickKeys.all.map { getString(it.name) }
        rows(
            typingCard,
            choiceRow(
                getString(R.string.quick_key),
                quickNames,
                { QuickKeys.all.indexOfFirst { it.id == prefs.quickKey }.coerceAtLeast(0) },
                { prefs.quickKey = QuickKeys.all[it].id },
                { buildPreview() },
            ),
            toggleRow(getString(R.string.suggestions), { prefs.suggestions }, { prefs.suggestions = it }),
            toggleRow(getString(R.string.autocorrect), { prefs.autocorrect }, { prefs.autocorrect = it }),
            toggleRow(getString(R.string.swipe_typing), { prefs.swipe }, { prefs.swipe = it }),
            toggleRow(getString(R.string.swipe_shape_engine), { prefs.swipeShape }, { prefs.swipeShape = it }),
            toggleRow(getString(R.string.double_space_period), { prefs.doubleSpace }, { prefs.doubleSpace = it }),
            toggleRow(getString(R.string.voice_offline), { prefs.voiceOffline }, { prefs.voiceOffline = it }),
            actionRow(getString(R.string.mic_permission)) { requestMicPermission() },
            actionRow(getString(R.string.personal_dictionary)) { showPersonalDictionary() },
            actionRow(getString(R.string.reset_learned_words), palette.danger) { confirmResetLearning() },
        )
        typingPage.addView(typingCard, cardParams(top = 0))
        typingPage.addView(note(getString(R.string.typing_help)).apply {
            setPadding(dp(6), 0, dp(6), 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })

        // Own sticker packs, shown as extra tabs in the keyboard's sticker panel.
        section(typingPage, R.string.stickers)
        val stickerCard = card()
        rows(stickerCard, actionRow(getString(R.string.manage_sticker_packs)) { showStickerPacks() })
        typingPage.addView(stickerCard, cardParams(top = 0))

        // Page 3: look and the live keyboard preview.
        val lookPage = newPage()
        val soundNames = listOf(getString(R.string.off), getString(R.string.sound_system)) +
            KeySound.presets.map { getString(it.name) } + getString(R.string.sound_custom)
        val soundModes = listOf(KeySound.MODE_OFF, KeySound.MODE_SYSTEM) +
            KeySound.presets.indices.map { KeySound.MODE_PRESET_START + it } + KeySound.MODE_FILE
        // Space, backspace and Enter may follow the key sound or have a sound of their own.
        val sameNames = listOf(getString(R.string.sound_same)) + soundNames
        val sameModes = listOf(Prefs.SAME_AS_KEYS) + soundModes
        fun soundRow(kind: Int, title: Int): View {
            val names = if (kind == KeySound.SLOT_KEYS) soundNames else sameNames
            val modes = if (kind == KeySound.SLOT_KEYS) soundModes else sameModes
            return choiceRow(
                getString(title),
                names,
                { modes.indexOf(prefs.soundModeFor(kind)).coerceAtLeast(0) },
                {
                    if (kind == KeySound.SLOT_KEYS) prefs.soundMode = modes[it]
                    else prefs.setSoundModeFor(kind, modes[it])
                    KeySound.refresh(this)
                },
                { buildPreview() },
            )
        }
        val importedFont = CustomFont.hasFile(this)
        val fontNames = if (importedFont) ThemeCodec.fonts + CustomFont.KEY else ThemeCodec.fonts
        val fontLabels = listOf(
            getString(R.string.font_sans), getString(R.string.font_serif),
            getString(R.string.font_mono), getString(R.string.font_casual),
            getString(R.string.font_cursive),
        ) + if (importedFont) listOf(getString(R.string.font_imported)) else emptyList()
        section(lookPage, R.string.appearance)
        val lookCard = card()
        rows(
            lookCard,
            choiceRow(
                getString(R.string.interface_style),
                listOf(getString(R.string.style_liquid_glass), getString(R.string.style_material)),
                { prefs.surfaceStyle },
                { prefs.surfaceStyle = it },
                { recreate() },
            ),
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
                getString(R.string.corners),
                listOf(getString(R.string.corner_oval), getString(R.string.shape_square)),
                { prefs.corners },
                { prefs.corners = it },
                { buildPreview() },
            ),
            choiceRow(
                getString(R.string.key_style),
                listOf(getString(R.string.style_glass), getString(R.string.style_clear), getString(R.string.style_borderless)),
                { if (prefs.borderless) 2 else if (prefs.clearKeys) 1 else 0 },
                {
                    prefs.borderless = it == 2
                    prefs.clearKeys = it != 0
                },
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
            choiceRow(
                getString(R.string.font_family),
                fontLabels,
                { fontNames.indexOf(prefs.fontFamily).coerceAtLeast(0) },
                { prefs.fontFamily = fontNames[it] },
                { buildPreview() },
            ),
            actionRow(getString(R.string.import_font)) {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                startActivityForResult(pick, PICK_FONT)
            },
            toggleRow(getString(R.string.font_italic), { prefs.italic }, { prefs.italic = it }, onChange = { buildPreview() }),
            colorRow(getString(R.string.key_color), "keyTop", "keyBottom", 0.88f),
            colorRow(getString(R.string.special_key_color), "specialTop", "specialBottom", 0.86f),
            colorRow(getString(R.string.key_text_color), "text"),
            colorRow(getString(R.string.accent_color), "accent"),
            colorRow(getString(R.string.background_color), "backgroundTop", "backgroundBottom", 0.9f),
            transparencyRow(),
            soundRow(KeySound.SLOT_KEYS, R.string.key_sound),
            soundRow(KeySound.SLOT_SPACE, R.string.space_sound),
            soundRow(KeySound.SLOT_DELETE, R.string.backspace_sound),
            soundRow(KeySound.SLOT_ENTER, R.string.enter_sound),
            actionRow(getString(R.string.choose_sound_file)) {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                startActivityForResult(pick, PICK_SOUND)
            },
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
            actionRow(getString(R.string.import_theme)) {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                startActivityForResult(pick, OPEN_THEME)
            },
            actionRow(getString(R.string.export_theme)) {
                val create = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                create.putExtra(Intent.EXTRA_TITLE, "runeboard-theme.json")
                startActivityForResult(create, SAVE_THEME)
            },
            actionRow(getString(R.string.customize_toolbar)) { showToolbarDialog() },
            actionRow(getString(R.string.reset_customization), palette.danger) { confirmResetLook() },
        )
        lookPage.addView(lookCard, cardParams(top = 0))

        // Live preview of the keyboard itself.
        section(lookPage, R.string.preview)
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
        lookPage.addView(previewText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        previewHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(palette.surfaceMuted)
                cornerRadius = dp(if (glass) 20 else 12).toFloat()
                if (glass) setStroke(dp(1), palette.border)
            }
            clipToOutline = true
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        lookPage.addView(previewHolder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })
        buildPreview()

        // Page 4: about.
        val aboutPage = newPage()
        section(aboutPage, R.string.nav_about)
        val aboutCard = card()
        aboutCard.addView(row {
            addView(text(getString(R.string.app_name), 15.5f, palette.text, medium),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(text(getString(R.string.about_version, BuildConfig.VERSION_NAME), 13.5f, palette.muted))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        aboutCard.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
            leftMargin = dp(18)
            rightMargin = dp(18)
        })
        aboutCard.addView(note(getString(R.string.about_note)).apply {
            setPadding(dp(18), dp(12), dp(18), dp(14))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        aboutPage.addView(aboutCard, cardParams(top = 0))

        val tabs = listOf(
            R.string.nav_home to R.drawable.ic_layout,
            R.string.nav_typing to R.drawable.ic_tab_typing,
            R.string.nav_look to R.drawable.ic_tab_effects,
            R.string.nav_about to R.drawable.ic_rune_mark,
        )
        val nav = buildNavBar(tabs) { index ->
            pages.forEachIndexed { i, page ->
                page.visibility = if (i == index) View.VISIBLE else View.GONE
                if (i == index) page.scrollTo(0, 0)
            }
        }
        root.addView(nav, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM,
        ).apply {
            if (glass) setMargins(dp(12), 0, dp(12), dp(10))
        })

        setContentView(root)
        applyChrome(root)
    }

    /** The bottom bar: a floating glass capsule, or the flat Material 3 navigation bar. */
    private fun buildNavBar(tabs: List<Pair<Int, Int>>, onSelect: (Int) -> Unit): View {
        val glass = prefs.surfaceStyle == 0
        val barHeight = if (glass) dp(58) else dp(80)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(if (glass) 0 else dp(8), 0, if (glass) 0 else dp(8), 0)
        }
        val shell = FrameLayout(this).apply {
            background = if (glass) {
                GradientDrawable().apply {
                    setColor((palette.surface and 0x00FFFFFF) or (0xDB shl 24))
                    cornerRadius = dp(22).toFloat()
                    setStroke(dp(1), palette.border)
                }
            } else {
                // Material 3 navigation bar: one flat container colour, no floating card.
                GradientDrawable().apply { setColor(palette.surfaceMuted) }
            }
            elevation = dp(if (glass) 8 else 3).toFloat()
        }
        shell.addView(bar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, barHeight, Gravity.CENTER,
        ))

        val icons = mutableListOf<ImageView>()
        val labels = mutableListOf<TextView>()
        val cells = mutableListOf<LinearLayout>()
        val indicators = mutableListOf<View>()
        val mark = GradientDrawable().apply {
            cornerRadius = dp(if (glass) 16 else 16).toFloat()
            setColor(if (glass) palette.highlight else (palette.accent and 0x00FFFFFF) or (0x24 shl 24))
        }
        fun select(index: Int) {
            cells.forEachIndexed { i, cell ->
                val on = i == index
                // In the glass bar the whole cell gets the pill; in Material 3 only the icon does.
                cell.background = if (on && glass) mark.constantState?.newDrawable() else null
                indicators[i].background = if (on && !glass) mark.constantState?.newDrawable() else null
                val color = if (on) palette.accent else palette.muted
                icons[i].imageTintList = ColorStateList.valueOf(color)
                labels[i].setTextColor(color)
                labels[i].typeface = if (on) medium else regular
            }
            onSelect(index)
        }

        tabs.forEachIndexed { index, tab ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                contentDescription = getString(tab.first)
                foreground = rippleBackground()
                setOnClickListener { select(index) }
            }
            val icon = ImageView(this).apply {
                setImageResource(tab.second)
                imageTintList = ColorStateList.valueOf(palette.muted)
            }
            // The Material 3 active indicator is a wide pill behind the icon only.
            val indicator = FrameLayout(this).apply {
                addView(icon, FrameLayout.LayoutParams(
                    dp(if (glass) 20 else 24), dp(if (glass) 20 else 24), Gravity.CENTER,
                ))
            }
            val label = text(getString(tab.first), if (glass) 10.5f else 12f, palette.muted, regular).apply {
                gravity = Gravity.CENTER
                maxLines = 1
            }
            cell.addView(indicator, LinearLayout.LayoutParams(
                dp(if (glass) 44 else 56), dp(if (glass) 24 else 30),
            ))
            cell.addView(label, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(if (glass) 2 else 4) })
            bar.addView(cell, LinearLayout.LayoutParams(0, dp(if (glass) 48 else 64), 1f).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
            })
            icons.add(icon)
            labels.add(label)
            cells.add(cell)
            indicators.add(indicator)
        }
        select(0)
        return shell
    }

    @Suppress("DEPRECATION")
    private fun applyChrome(root: FrameLayout) {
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
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            PICK_PHOTO -> {
                if (Backdrop.save(this, uri)) {
                    prefs.background = Backdrop.PHOTO
                    recreate()
                } else {
                    toast(R.string.could_not_read_picture)
                }
            }
            PICK_SOUND -> {
                val bytes = readBytes(uri, KeySound.MAX_FILE_BYTES + 1)
                if (bytes != null && KeySound.save(this, bytes)) {
                    prefs.soundMode = 2
                    KeySound.refresh(this)
                    toast(R.string.sound_imported)
                    recreate()
                } else {
                    toast(R.string.sound_import_failed)
                }
            }
            OPEN_THEME -> {
                val text = readBytes(uri, MAX_THEME_BYTES)?.toString(Charsets.UTF_8)
                val theme = text?.let { ThemeCodec.decode(it) }
                if (theme == null) {
                    toast(R.string.theme_invalid)
                } else {
                    prefs.applyTheme(theme)
                    // A shared theme cannot carry a sound file, so fall back to the system click.
                    if (prefs.soundMode == 2 && !KeySound.hasFile(this)) prefs.soundMode = 1
                    KeySound.refresh(this)
                    toast(R.string.theme_imported)
                    recreate()
                }
            }
            SAVE_THEME -> {
                if (writeText(uri, ThemeCodec.encode(prefs.theme()))) toast(R.string.theme_exported)
                else toast(R.string.theme_export_failed)
            }
            PICK_FONT -> {
                val bytes = readBytes(uri, CustomFont.MAX_FILE_BYTES + 1)
                if (bytes != null && CustomFont.save(this, bytes)) {
                    prefs.fontFamily = CustomFont.KEY
                    toast(R.string.font_imported_saved)
                    recreate()
                } else {
                    toast(R.string.font_import_failed)
                }
            }
            PICK_STICKER -> {
                val id = stickerPackForPick
                val bytes = readBytes(uri, StickerPacks.MAX_IMAGE_BYTES + 1)
                if (id != null && bytes != null && StickerPacks.addSticker(this, id, bytes)) {
                    toast(R.string.sticker_added)
                    showStickerPacks()
                } else {
                    toast(R.string.sticker_add_failed)
                }
            }
        }
    }

    /** Own sticker packs: create, add pictures from the gallery and delete packs. */
    private fun showStickerPacks() {
        stickerDialog?.dismiss()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun refresh() {
            list.removeAllViews()
            val packs = StickerPacks.load(this)
            if (packs.isEmpty()) {
                list.addView(note(getString(R.string.no_sticker_packs)).apply {
                    setPadding(dp(4), dp(10), dp(4), dp(10))
                })
            }
            for (pack in packs) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(52)
                }
                row.addView(text("${pack.name}  (${pack.files.size})", 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(chipButton(getString(R.string.add_sticker), palette.accent) {
                    stickerPackForPick = pack.id
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    startActivityForResult(pick, PICK_STICKER)
                })
                row.addView(chipButton(getString(R.string.delete_pack), palette.danger) {
                    AlertDialog.Builder(this)
                        .setTitle(pack.name)
                        .setMessage(R.string.delete_pack_message)
                        .setNegativeButton(getString(R.string.cancel), null)
                        .setPositiveButton(getString(R.string.remove)) { _, _ ->
                            StickerPacks.delete(this, pack.id)
                            refresh()
                        }
                        .show()
                        .also { styleDialog(it, palette.danger) }
                })
                list.addView(row)
            }
        }
        refresh()
        val scroller = ScrollView(this).apply {
            addView(list)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), 0)
            addView(scroller, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, minOf(dp(280), dp(60) * (StickerPacks.load(this@SettingsActivity).size + 1)),
            ))
            addView(tileButton(getString(R.string.new_sticker_pack), palette.accent, palette.onAccent) {
                val input = EditText(this@SettingsActivity).apply {
                    hint = getString(R.string.pack_name_hint)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    setSingleLine()
                    textSize = 16f
                    setTextColor(palette.text)
                    setHintTextColor(palette.muted)
                    background = inputBackground()
                    setPadding(dp(14), 0, dp(14), 0)
                    minHeight = dp(48)
                }
                val dialog = AlertDialog.Builder(this@SettingsActivity)
                    .setTitle(R.string.new_sticker_pack)
                    .setView(input)
                    .setNegativeButton(getString(R.string.cancel), null)
                    .setPositiveButton(getString(R.string.ok)) { _, _ ->
                        if (StickerPacks.create(this@SettingsActivity, input.text.toString()) != null) {
                            toast(R.string.pack_created)
                            showStickerPacks()
                        } else {
                            toast(R.string.pack_create_failed)
                        }
                    }
                    .show()
                styleDialog(dialog)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.manage_sticker_packs))
            .setView(box)
            .setPositiveButton(getString(R.string.close), null)
            .show()
        stickerDialog = dialog
        styleDialog(dialog)
    }

    /** Small text button used inside dialogs. */
    private fun chipButton(label: String, color: Int, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 13.5f
        typeface = medium
        setTextColor(color)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        isClickable = true
        background = RippleDrawable(ColorStateList.valueOf((color and 0x00FFFFFF) or (0x24 shl 24)), null, null)
        setOnClickListener { action() }
    }

    private fun requestMicPermission() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast(R.string.mic_granted)
        } else {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 21)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 21) return
        val granted = grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        toast(if (granted) R.string.mic_permission_ok else R.string.voice_permission_needed)
    }

    private fun toast(res: Int) = Toast.makeText(this, getString(res), Toast.LENGTH_SHORT).show()

    /** Reads at most [max] bytes of a picked file; null on any error. */
    private fun readBytes(uri: Uri, max: Int): ByteArray? {
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > max) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeText(uri: Uri, text: String): Boolean {
        return try {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun toolbarName(id: String): String = getString(
        when (id) {
            "numpad" -> R.string.number_pad
            "emoji" -> R.string.emoji
            "ascii" -> R.string.ascii_emoticons
            "translate" -> R.string.translate
            "voice" -> R.string.voice_typing
            "handwriting" -> R.string.handwriting
            "edit" -> R.string.advanced_editing
            "clipboard" -> R.string.clipboard
            "layout" -> R.string.keyboard_layout
            else -> R.string.keyboard_settings
        },
    )

    /** Toolbar customization: switch buttons on or off and move them up or down. */
    private fun showToolbarDialog() {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(4), dp(14), 0)
        }
        val note = note(getString(R.string.toolbar_note))
        note.setPadding(dp(22), dp(4), dp(22), 0)
        fun visibleNow(): MutableList<String> =
            ToolbarLayout.decode(prefs.toolbar).filter { it != ToolbarLayout.SETTINGS }.toMutableList()
        fun save(visible: List<String>) {
            prefs.toolbar = ToolbarLayout.encode(visible)
            buildPreview()
        }
        fun rebuild() {
            list.removeAllViews()
            val visible = visibleNow()
            val hidden = ToolbarLayout.customizable.filter { it !in visible }
            for (id in visible + hidden) {
                val on = id in visible
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(48)
                }
                fun arrow(symbol: String, enabled: Boolean, action: () -> Unit) = TextView(this).apply {
                    text = symbol
                    textSize = 18f
                    setTextColor(if (enabled) palette.accent else palette.border)
                    gravity = Gravity.CENTER
                    width = dp(34)
                    height = dp(44)
                    isEnabled = enabled
                    setOnClickListener { if (enabled) { action(); rebuild() } }
                }
                val index = visible.indexOf(id)
                row.addView(arrow("↑", on && index > 0) {
                    val v = visibleNow()
                    val i = v.indexOf(id)
                    if (i > 0) { v.removeAt(i); v.add(i - 1, id); save(v) }
                })
                row.addView(arrow("↓", on && index < visible.size - 1) {
                    val v = visibleNow()
                    val i = v.indexOf(id)
                    if (i >= 0 && i < v.size - 1) { v.removeAt(i); v.add(i + 1, id); save(v) }
                })
                row.addView(text(toolbarName(id), 15.5f, if (on) palette.text else palette.muted).apply {
                    setPadding(dp(10), 0, dp(8), 0)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val sw = Switch(this).apply {
                    isChecked = on
                    showText = false
                    trackDrawable = GradientDrawable().apply {
                        cornerRadius = dp(13).toFloat()
                        setColor(
                            ColorStateList(
                                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                                intArrayOf(palette.accent, if (palette.night) 0xFF303036.toInt() else 0xFFD9D9DF.toInt()),
                            ),
                        )
                        setSize(dp(44), dp(24))
                    }
                    thumbTintList = ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(palette.onAccent, palette.muted),
                    )
                    setOnCheckedChangeListener { _, checked ->
                        val v = visibleNow()
                        if (checked) {
                            if (id !in v) v.add(id)
                        } else {
                            if (v.size <= 1) {
                                toast(R.string.toolbar_last_one)
                                isChecked = true
                                return@setOnCheckedChangeListener
                            }
                            v.remove(id)
                        }
                        save(v)
                        rebuild()
                    }
                }
                row.addView(sw)
                list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
        rebuild()
        val scroller = ScrollView(this).apply { addView(list) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroller, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, minOf(dp(430), dp(54) * (ToolbarLayout.customizable.size + 1)),
            ))
            addView(note, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.customize_toolbar))
            .setView(box)
            .setPositiveButton(getString(R.string.ok), null)
            .show()
        styleDialog(dialog)
    }

    private fun confirmResetLook() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.reset_customization))
            .setMessage(getString(R.string.reset_customization_message))
            .setNegativeButton(getString(R.string.cancel), null)
            .setPositiveButton(getString(R.string.reset)) { _, _ ->
                prefs.resetLook()
                KeySound.refresh(this)
                recreate()
            }
            .show()
        styleDialog(dialog, palette.danger)
    }

    /** One colour choice of the theme: swatch, name and a colour picker. */
    private fun colorRow(title: String, token: String, secondToken: String? = null, factor: Float = 0.88f): View {
        val swatch = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.colorOf(token))
            setStroke(dp(1), palette.border)
        }
        val preview = View(this).apply {
            background = swatch
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
        }
        val row = row {
            addView(text(title, 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(preview, LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(6) })
            addView(chevron())
        }
        row.setOnClickListener {
            pickColor(title, palette.colorOf(token)) { picked ->
                prefs.addColor(token, picked)
                // Text on the accent key follows the picked colour, so it stays readable.
                if (token == "accent") prefs.addColor("onAccent", ThemeCodec.contrastInk(picked))
                if (secondToken != null) prefs.addColor(secondToken, ThemeCodec.shade(picked, factor))
                recreate()
            }
        }
        return row
    }

    /** Key transparency: 0% is the designed opacity, up to 90% see-through. */
    private fun transparencyRow(): View {
        val value = text("", 14f, palette.muted)
        fun percent(): Int = ((255 - prefs.keyAlpha) * 100 / 255).coerceIn(0, 90)
        fun update() { value.text = getString(R.string.percent, percent()) }
        update()
        val seek = SeekBar(this).apply {
            max = 90
            progress = percent()
            progressTintList = ColorStateList.valueOf(palette.accent)
            thumbTintList = ColorStateList.valueOf(palette.accent)
            progressBackgroundTintList = ColorStateList.valueOf(palette.border)
            setPadding(0, 0, 0, 0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    prefs.keyAlpha = 255 - (255 * progress / 100)
                    update()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) { buildPreview() }
            })
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(6))
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(text(getString(R.string.key_transparency), 15.5f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(value)
        box.addView(head)
        box.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return box
    }

    /** Colour picker: hex code field and a grid of quick colours. */
    private fun pickColor(title: String, current: Int, onPick: (Int) -> Unit) {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), 0)
        }
        val field = EditText(this).apply {
            hint = getString(R.string.color_code_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine()
            textSize = 16f
            setTextColor(palette.text)
            setHintTextColor(palette.muted)
            background = inputBackground()
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = dp(48)
            setText(ThemeCodec.formatColor(current))
            setSelection(text.length)
        }
        column.addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
        val presets = listOf(
            0xFF0B0B0C.toInt(), 0xFF3A3A40.toInt(), 0xFF6E6E76.toInt(), 0xFFA8A8B0.toInt(), 0xFFE5E5EA.toInt(), 0xFFFFFFFF.toInt(),
            0xFFD71921.toInt(), 0xFFFF6B4A.toInt(), 0xFFFF9F0A.toInt(), 0xFFFFD60A.toInt(), 0xFF34C759.toInt(), 0xFF14B8A6.toInt(),
            0xFF0A84FF.toInt(), 0xFF5E5CE6.toInt(), 0xFFAF52DE.toInt(), 0xFFFF2D55.toInt(), 0xFF8E6C4A.toInt(), 0xFF0E7C54.toInt(),
        )
        val swatches = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        presets.chunked(6).forEach { rowColors ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowColors.forEach { color ->
                val dot = View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                        setStroke(dp(1), palette.border)
                    }
                    contentDescription = ThemeCodec.formatColor(color)
                    setOnClickListener {
                        field.setText(ThemeCodec.formatColor(color))
                        field.setSelection(field.text.length)
                    }
                }
                line.addView(dot, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                })
            }
            swatches.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        column.addView(swatches, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(column)
            .setNegativeButton(getString(R.string.cancel), null)
            .setPositiveButton(getString(R.string.ok), null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val parsed = ThemeCodec.parseColor(field.text.toString())
                if (parsed == null) {
                    toast(R.string.color_invalid)
                } else {
                    dialog.dismiss()
                    onPick(parsed)
                }
            }
        }
        dialog.show()
        styleDialog(dialog)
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

    /** Adds a section label and returns it, so a bottom-bar tab can scroll here. */
    private fun section(column: LinearLayout, titleRes: Int): TextView {
        val title = text(getString(titleRes), 12.5f, palette.accent, medium).apply {
            letterSpacing = 0.08f
        }
        column.addView(title, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(26)
            bottomMargin = dp(9)
            leftMargin = dp(6)
        })
        return title
    }

    /**
     * A card: a bright glass pane by default, a Material 3 filled card (12dp corners, one
     * container colour, no rim) when the material look is chosen.
     */
    private fun card(padding: Int = 0) = LinearLayout(this).apply {
        val glass = prefs.surfaceStyle == 0
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            if (glass) {
                setColor((palette.surface and 0x00FFFFFF) or (0xE6 shl 24))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), palette.border)
            } else {
                setColor(palette.surface)
                cornerRadius = dp(12).toFloat()
            }
        }
        clipToOutline = true
        setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
        elevation = dp(if (glass) 1 else 0).toFloat()
    }

    private fun inputBackground(): Drawable {
        val radius = if (prefs.surfaceStyle == 0) 12 else 8
        fun shape(stroke: Int) = GradientDrawable().apply {
            setColor(palette.surfaceMuted)
            cornerRadius = dp(radius).toFloat()
            if (prefs.surfaceStyle == 0) setStroke(dp(1), stroke) else setStroke(dp(2), stroke)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(palette.accent))
            addState(intArrayOf(), shape(palette.border))
        }
    }

    private fun tileButton(value: String, fill: Int, ink: Int, action: () -> Unit): Button {
        // Material 3 buttons have fully rounded ends; the glass look keeps a softer tile.
        val corner = dp(if (prefs.surfaceStyle == 0) 14 else 20).toFloat()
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
        minimumHeight = dp(if (prefs.surfaceStyle == 0) 54 else 56)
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
        val glass = prefs.surfaceStyle == 0
        val trackOff = if (palette.night) 0xFF303036.toInt() else 0xFFD9D9DF.toInt()
        val toggle = Switch(this).apply {
            isChecked = get()
            showText = false
            // The framework track is an alpha mask, so a solid tile keeps the accent strong.
            trackDrawable = GradientDrawable().apply {
                cornerRadius = dp(if (glass) 13 else 16).toFloat()
                setColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(
                            palette.accent,
                            if (glass) trackOff else (palette.muted and 0x00FFFFFF) or (0x52 shl 24),
                        ),
                    ),
                )
                setSize(dp(if (glass) 46 else 52), dp(if (glass) 26 else 32))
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
            setColor(if (prefs.surfaceStyle == 0) palette.surface else palette.surfaceMuted)
            // Material 3 dialogs use 28dp corners and no rim.
            cornerRadius = dp(if (prefs.surfaceStyle == 0) 20 else 28).toFloat()
            if (prefs.surfaceStyle == 0) setStroke(dp(1), palette.border)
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
