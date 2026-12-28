// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.ThemeCodec
import com.runeboard.keyboard.core.ToolbarLayout
import kotlin.math.max
import java.io.ByteArrayOutputStream

/**
 * First-run setup in two parts. First the short welcome wizard (animated pages: welcome,
 * typing, key look, colours, font and sound, ready). Its last page opens the theme
 * creator: a live keyboard preview on top, icon tabs below it (background, keys, font,
 * sound, effects, typing) and every look and typing option in the panel underneath.
 * Changes apply at once and are saved as they are made.
 */
class WizardActivity : Activity() {

    private companion object {
        const val PICK_PHOTO = 1
        const val PICK_SOUND = 2
        const val OPEN_THEME = 3
        const val PICK_FONT = 4
        const val MAX_THEME_BYTES = 64 * 1024
        const val INTRO_PAGES = 6
        const val TAB_COUNT = 6
    }

    private lateinit var prefs: Prefs
    private lateinit var palette: Palette
    private lateinit var host: FrameLayout
    /** True while the theme creator (tabs) is shown instead of the welcome pages. */
    private var inEditor = false
    private var step = 0
    private var tab = 0

    // Intro (welcome pages).
    private var introContent: FrameLayout? = null
    private var introDots: LinearLayout? = null
    private var introBack: Button? = null
    private var introNext: Button? = null
    private var introPreviewHolder: LinearLayout? = null
    private var introPreviewText: TextView? = null

    // Theme creator.
    private lateinit var previewHolder: LinearLayout
    private lateinit var previewField: TextView
    private lateinit var contentHolder: FrameLayout
    private val tabIcons = mutableListOf<ImageView>()
    private val tabLabels = mutableListOf<TextView>()

    private val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    private val tabIconRes = intArrayOf(
        R.drawable.ic_tab_bg, R.drawable.ic_tab_keys, R.drawable.ic_tab_font,
        R.drawable.ic_tab_sound, R.drawable.ic_tab_effects, R.drawable.ic_tab_typing,
    )
    private val tabLabelRes = intArrayOf(
        R.string.tab_background, R.string.tab_keys, R.string.tab_font,
        R.string.tab_sound, R.string.tab_effects, R.string.tab_typing,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(applicationContext)
        val initial = Palette.of(this, prefs.theme)
        setTheme(if (initial.night) R.style.AppTheme_Dark else R.style.AppTheme_Light)
        super.onCreate(savedInstanceState)
        palette = Palette.of(this, prefs.theme, prefs.colorOverrides(), prefs.keyAlpha)
        inEditor = savedInstanceState?.getBoolean("editor", false) ?: false
        step = (savedInstanceState?.getInt("step", 0) ?: 0).coerceIn(0, INTRO_PAGES - 1)
        tab = (savedInstanceState?.getInt("tab", 0) ?: 0).coerceIn(0, TAB_COUNT - 1)
        window.statusBarColor = palette.backgroundTop
        window.navigationBarColor = palette.backgroundBottom

        host = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(palette.backgroundTop, palette.backgroundBottom),
            )
        }
        setContentView(host)
        applyChrome(host)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13 and newer report back through the dispatcher, not onBackPressed.
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            ) { back() }
        }
        if (inEditor) showEditor(animate = false) else showIntro(animate = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
        outState.putInt("step", step)
        outState.putBoolean("editor", inEditor)
    }

    /** Back goes one intro page back, or leaves the theme creator without losing the theme. */
    private fun back() {
        when {
            inEditor -> {
                step = INTRO_PAGES - 1
                showIntro(animate = true)
            }
            step > 0 -> goIntro(step - 1)
            else -> finish()
        }
    }

    // Android 12 and older report back only here; Android 13 and newer use the dispatcher.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back() // unslop-anything-ignore back-gesture

    @Suppress("DEPRECATION")
    private fun applyChrome(root: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Edge-to-edge is forced on newer Android; keep the top bar under the status bar.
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
                v.setPadding(0, i.top, 0, i.bottom)
                insets
            }
            root.requestApplyInsets()
        }
    }

    private fun finishWizard() {
        prefs.wizardDone = true
        startActivity(Intent(this, SettingsActivity::class.java))
        finish()
    }

    private fun enableKeyboard() {
        prefs.wizardDone = true
        startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
        finish()
    }

    /** Replaces the whole screen with [root], sliding it in when [animate] is set. */
    private fun swapRoot(root: View, animate: Boolean, fromRight: Boolean) {
        host.removeAllViews()
        host.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        applyChrome(root)
        if (animate) {
            root.alpha = 0f
            root.translationX = (if (fromRight) 1 else -1) * 40f * resources.displayMetrics.density
            root.animate().alpha(1f).translationX(0f).setDuration(260)
                .setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
    }

    // ================= Welcome wizard (intro) =================

    private fun showIntro(animate: Boolean) {
        inEditor = false
        swapRoot(buildIntroRoot(), animate, fromRight = false)
    }

    private fun openEditor() {
        inEditor = true
        step = INTRO_PAGES - 1
        tab = 0
        showEditor(animate = true)
    }

    private fun buildIntroRoot(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        introDots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, 0, 0)
        }
        top.addView(introDots, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(textButton(getString(R.string.wizard_skip), palette.muted) { finishWizard() })
        root.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val content = FrameLayout(this)
        introContent = content
        root.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(6)
        })

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = tileButton(getString(R.string.wizard_back), palette.highlight, palette.accent) { if (step > 0) goIntro(step - 1) }
        val next = tileButton(getString(R.string.wizard_next), palette.accent, palette.onAccent) {
            if (step == INTRO_PAGES - 1) finishWizard() else goIntro(step + 1)
        }
        introBack = back
        introNext = next
        nav.addView(back, LinearLayout.LayoutParams(0, dp(50), 1f).apply { rightMargin = dp(5) })
        nav.addView(next, LinearLayout.LayoutParams(0, dp(50), 1.4f).apply { leftMargin = dp(5) })
        root.addView(nav, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })

        val page = buildIntroPage(step)
        content.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        updateIntroNav()
        return root
    }

    private fun goIntro(target: Int) {
        val content = introContent ?: return
        if (target !in 0 until INTRO_PAGES || target == step) return
        val forward = target > step
        val old = if (content.childCount > 0) content.getChildAt(0) else null
        step = target
        val page = buildIntroPage(target)
        val shift = max(content.width, dp(200)) * 0.22f * if (forward) 1 else -1
        page.alpha = 0f
        page.translationX = shift
        page.scaleX = 0.97f
        page.scaleY = 0.97f
        content.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        page.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
            .setDuration(300).setInterpolator(DecelerateInterpolator(1.6f)).start()
        if (old != null) {
            old.animate().alpha(0f).translationX(-shift * 0.7f).scaleX(0.97f).scaleY(0.97f)
                .setDuration(190).setInterpolator(DecelerateInterpolator())
                .withEndAction { content.removeView(old) }.start()
        }
        updateIntroNav()
    }

    private fun updateIntroNav() {
        val back = introBack ?: return
        val next = introNext ?: return
        back.isEnabled = step > 0
        back.alpha = if (step > 0) 1f else 0f
        next.text = getString(if (step == INTRO_PAGES - 1) R.string.wizard_finish else R.string.wizard_next)
        next.scaleX = 0.94f
        next.scaleY = 0.94f
        next.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator()).start()
        val dots = introDots ?: return
        dots.removeAllViews()
        for (i in 0 until INTRO_PAGES) {
            val active = i == step
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (active) palette.accent else palette.muted)
                }
                alpha = if (active) 1f else 0.35f
            }
            dots.addView(dot, LinearLayout.LayoutParams(dp(if (active) 24 else 8), dp(8)).apply {
                setMargins(dp(4), 0, dp(4), 0)
                gravity = Gravity.CENTER_VERTICAL
            })
            if (active) {
                dot.scaleX = 0.2f
                dot.scaleY = 0.5f
                dot.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator()).start()
            }
        }
    }

    private fun introPage(title: Int, body: Int): ScrollView {
        introPreviewHolder = null
        introPreviewText = null
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(24))
        }
        column.addView(text(getString(title), 26f, palette.text, bold).apply { letterSpacing = -0.02f })
        column.addView(text(getString(body), 14.5f, palette.muted).apply {
            setLineSpacing(0f, 1.2f)
            setPadding(0, dp(8), 0, 0)
        })
        return ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun ScrollView.column(): LinearLayout = getChildAt(0) as LinearLayout

    private fun buildIntroPage(index: Int): View {
        return when (index) {
            0 -> {
                val view = introPage(R.string.wizard_welcome_title, R.string.wizard_welcome_body)
                val column = view.column()
                addCard(
                    column,
                    labelView(R.string.theme),
                    segmented(
                        listOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)),
                        { prefs.theme },
                        { prefs.theme = it; recreate() },
                    ),
                )
                column.addView(tileButton(getString(R.string.import_theme), palette.highlight, palette.accent) {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    startActivityForResult(pick, OPEN_THEME)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(14) })
                column.addView(text(getString(R.string.wizard_theme_note), 12.5f, palette.muted).apply {
                    setPadding(dp(6), dp(10), dp(6), 0)
                })
                view
            }
            1 -> {
                val view = introPage(R.string.wizard_typing_title, R.string.wizard_typing_body)
                val column = view.column()
                addCard(
                    column,
                    switchRow(R.string.autocorrect, { prefs.autocorrect }, { prefs.autocorrect = it }),
                    switchRow(R.string.auto_capitalization, { prefs.autoCaps }, { prefs.autoCaps = it }),
                    switchRow(R.string.suggestions, { prefs.suggestions }, { prefs.suggestions = it }),
                    switchRow(R.string.swipe_typing, { prefs.swipe }, { prefs.swipe = it }),
                    switchRow(R.string.double_space_period, { prefs.doubleSpace }, { prefs.doubleSpace = it }),
                    switchRow(R.string.vibrate, { prefs.haptics }, { prefs.haptics = it }),
                    labelView(R.string.quick_key),
                    chooseRow(
                        QuickKeys.all.map { getString(it.name) },
                        { QuickKeys.all.indexOfFirst { it.id == prefs.quickKey }.coerceAtLeast(0) },
                        { prefs.quickKey = QuickKeys.all[it].id; refreshIntroPreview() },
                    ),
                )
                view
            }
            2 -> {
                val view = introPage(R.string.wizard_look_title, R.string.wizard_look_body)
                val column = view.column()
                addCard(
                    column,
                    labelView(R.string.key_shape),
                    segmented(
                        listOf(getString(R.string.shape_pill), getString(R.string.shape_rounded), getString(R.string.shape_square)),
                        { prefs.shape },
                        { prefs.shape = it; refreshIntroPreview() },
                    ),
                    labelView(R.string.corners),
                    segmented(
                        listOf(getString(R.string.corner_oval), getString(R.string.shape_square)),
                        { prefs.corners },
                        { prefs.corners = it; refreshIntroPreview() },
                    ),
                    labelView(R.string.key_style),
                    segmented(
                        listOf(getString(R.string.style_glass), getString(R.string.style_clear), getString(R.string.style_borderless)),
                        { if (prefs.borderless) 2 else if (prefs.clearKeys) 1 else 0 },
                        { prefs.borderless = it == 2; prefs.clearKeys = it != 0; refreshIntroPreview() },
                    ),
                    labelView(R.string.key_height),
                    segmented(
                        listOf(getString(R.string.height_compact), getString(R.string.height_normal), getString(R.string.height_tall)),
                        { prefs.size },
                        { prefs.size = it; refreshIntroPreview() },
                    ),
                )
                addIntroPreview(column)
                view
            }
            3 -> {
                val view = introPage(R.string.wizard_colors_title, R.string.wizard_colors_body)
                val column = view.column()
                addCard(column, labelView(R.string.accent_color), introAccentRow())
                column.addView(transparencyRow(refreshIntro = true), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(12) })
                addIntroPreview(column)
                view
            }
            4 -> {
                val view = introPage(R.string.wizard_font_title, R.string.wizard_font_body)
                val column = view.column()
                val soundNames = listOf(getString(R.string.off), getString(R.string.sound_system)) +
                    KeySound.presets.map { getString(it.name) } + getString(R.string.sound_custom)
                val soundModes = listOf(KeySound.MODE_OFF, KeySound.MODE_SYSTEM) +
                    KeySound.presets.indices.map { KeySound.MODE_PRESET_START + it } + KeySound.MODE_FILE
                addCard(
                    column,
                    labelView(R.string.font_family),
                    chooseRow(fontLabels(), { fontNames().indexOf(prefs.fontFamily).coerceAtLeast(0) }, {
                        prefs.fontFamily = fontNames().getOrElse(it) { ThemeCodec.DEFAULT_FONT }
                        refreshIntroPreview()
                    }),
                    labelView(R.string.font_weight),
                    segmented(
                        listOf(getString(R.string.weight_regular), getString(R.string.weight_bold)),
                        { if (prefs.bold) 1 else 0 },
                        { prefs.bold = it == 1; refreshIntroPreview() },
                    ),
                    switchRow(R.string.font_italic, { prefs.italic }, { prefs.italic = it }, refreshIntro = true),
                    labelView(R.string.key_sound),
                    chooseRow(
                        soundNames,
                        { soundModes.indexOf(prefs.soundMode).coerceAtLeast(0) },
                        { prefs.soundMode = soundModes[it]; KeySound.refresh(this) },
                    ),
                )
                column.addView(tileButton(getString(R.string.choose_sound_file), palette.highlight, palette.accent) {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                    startActivityForResult(pick, PICK_SOUND)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })
                column.addView(text(getString(R.string.wizard_sound_note), 12.5f, palette.muted).apply {
                    setPadding(dp(6), dp(10), dp(6), 0)
                })
                addIntroPreview(column)
                view
            }
            else -> {
                val view = introPage(R.string.wizard_done_title, R.string.wizard_done_body)
                val column = view.column()
                column.addView(tileButton(getString(R.string.wizard_customize_theme), palette.accent, palette.onAccent) { openEditor() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(22) })
                column.addView(tileButton(getString(R.string.wizard_open_settings), palette.highlight, palette.accent) { finishWizard() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(10) })
                column.addView(tileButton(getString(R.string.wizard_enable_keyboard), palette.highlight, palette.accent) { enableKeyboard() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(10) })
                view
            }
        }
    }

    private fun addIntroPreview(column: LinearLayout) {
        column.addView(labelView(R.string.preview).apply { setPadding(dp(6), dp(20), 0, dp(6)) })
        val field = previewField()
        introPreviewText = field
        column.addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val holder = previewFrame()
        introPreviewHolder = holder
        column.addView(holder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        refreshIntroPreview()
    }

    private fun refreshIntroPreview() {
        val holder = introPreviewHolder ?: return
        val field = introPreviewText ?: return
        holder.removeAllViews()
        field.text = ""
        holder.addView(previewKeyboard(field), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    /** Quick accent colours as round swatches on the colours intro page. */
    private fun introAccentRow(): View {
        val swatches = listOf(
            0xFFD71921.toInt(), 0xFF0A84FF.toInt(), 0xFF14B8A6.toInt(), 0xFF34C759.toInt(),
            0xFFFF9F0A.toInt(), 0xFFAF52DE.toInt(), 0xFFFF2D55.toInt(), 0xFF5E5CE6.toInt(),
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(10))
        }
        val views = mutableListOf<View>()
        fun current(): Int = prefs.colorOverrides()["accent"] ?: palette.accent
        fun refresh() {
            val picked = current()
            views.forEachIndexed { i, view ->
                view.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(swatches[i])
                    setStroke(dp(if (swatches[i] == picked) 3 else 1), if (swatches[i] == picked) palette.text else palette.border)
                }
            }
        }
        swatches.forEachIndexed { i, color ->
            val dot = View(this).apply {
                isClickable = true
                setOnClickListener {
                    prefs.addColor("accent", color)
                    prefs.addColor("onAccent", ThemeCodec.contrastInk(color))
                    refresh()
                    refreshIntroPreview()
                }
            }
            row.addView(dot, LinearLayout.LayoutParams(0, dp(34), 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            views += dot
        }
        refresh()
        return row
    }

    // ================= Theme creator (editor) =================

    private fun showEditor(animate: Boolean) {
        inEditor = true
        val root = buildEditorRoot()
        swapRoot(root, animate, fromRight = true)
    }

    private fun buildEditorRoot(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Top bar: close on the left, title in the middle, done on the right.
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(4))
        }
        top.addView(iconButton("✕", palette.text) { finishWizard() })
        top.addView(text(getString(R.string.wizard_title), 20f, palette.text, bold).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(iconButton("✓", palette.accent) { finishWizard() })
        root.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Live preview: a sample text field above the real keyboard view.
        val previewBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
        }
        previewField = previewField()
        previewBox.addView(previewField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        previewHolder = previewFrame()
        previewBox.addView(previewHolder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        root.addView(previewBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        refreshPreview()

        // Icon tabs.
        val tabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(2), dp(4), 0)
        }
        tabIcons.clear()
        tabLabels.clear()
        for (i in 0 until TAB_COUNT) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(8), 0, dp(8))
                isClickable = true
                setOnClickListener { if (i != tab) selectTab(i) }
            }
            val icon = ImageView(this)
            icon.layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            val label = text(getString(tabLabelRes[i]), 11f, palette.muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, 0)
                maxLines = 1
            }
            item.addView(icon)
            item.addView(label)
            tabsRow.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            tabIcons += icon
            tabLabels += label
        }
        root.addView(tabsRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        contentHolder = FrameLayout(this)
        root.addView(contentHolder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        selectTab(tab, animate = false)
        return root
    }

    private fun iconButton(symbol: String, color: Int, action: () -> Unit) = TextView(this).apply {
        text = symbol
        textSize = 22f
        typeface = medium
        setTextColor(color)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(8), dp(12), dp(8))
        isClickable = true
        setOnClickListener { action() }
    }

    private fun previewField() = TextView(this).apply {
        hint = getString(R.string.preview_hint)
        textSize = 15f
        setTextColor(palette.text)
        setHintTextColor(palette.muted)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(8))
        minHeight = dp(44)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        background = GradientDrawable().apply {
            setColor(palette.surfaceMuted)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), palette.border)
        }
    }

    private fun previewFrame() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(palette.surfaceMuted)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), palette.border)
        }
        clipToOutline = true
        setPadding(dp(4), dp(4), dp(4), dp(4))
    }

    /** A preview keyboard that types into [field]; it learns nothing and does not glide. */
    private fun previewKeyboard(field: TextView) = KeyboardView(this, object : KeyboardHost {
        override fun type(text: String) { field.append(text) }
        override fun backspace() {
            val s = field.text.toString()
            if (s.isNotEmpty()) field.text = s.substring(0, s.offsetByCodePoints(s.length, -1))
        }
        override fun enter() { field.append("\n") }
        override fun openSettings() { field.text = getString(R.string.you_are_in_settings) }
        override fun chooseKeyboard() {}
        override fun textBeforeCursor(max: Int): String = field.text.toString().takeLast(max)
        override fun replaceChars(deleteBefore: Int, text: String) {
            val s = field.text.toString()
            field.text = s.substring(0, maxOf(0, s.length - deleteBefore)) + text
        }
        override val learningAllowed = false
        override val swipeAllowed = false
    })

    /** Rebuilds the live keyboard preview after any look setting changes. */
    private fun refreshPreview() {
        previewHolder.removeAllViews()
        previewField.text = ""
        previewHolder.addView(previewKeyboard(previewField), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun selectTab(index: Int, animate: Boolean = true) {
        tab = index
        for (i in 0 until tabIcons.size) {
            val selected = i == index
            tabIcons[i].setImageResource(tabIconRes[i])
            tabIcons[i].setColorFilter(if (selected) palette.accent else palette.muted)
            tabLabels[i].setTextColor(if (selected) palette.accent else palette.muted)
            tabLabels[i].typeface = if (selected) medium else regular
            if (selected) {
                tabIcons[i].scaleX = 0.75f
                tabIcons[i].scaleY = 0.75f
                tabIcons[i].animate().scaleX(1f).scaleY(1f).setDuration(240)
                    .setInterpolator(OvershootInterpolator()).start()
            }
        }
        val old = if (contentHolder.childCount > 0) contentHolder.getChildAt(0) else null
        val panel = buildPanel(index)
        contentHolder.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        if (animate) {
            panel.alpha = 0f
            panel.translationY = dp(16).toFloat()
            panel.animate().alpha(1f).translationY(0f).setDuration(220)
                .setInterpolator(DecelerateInterpolator()).start()
            if (old != null) {
                old.animate().alpha(0f).setDuration(130).withEndAction { contentHolder.removeView(old) }.start()
            }
        } else if (old != null) {
            contentHolder.removeView(old)
        }
    }

    /** Rebuilds the current tab after a colour or file choice changed its controls. */
    private fun rebuildPanel() {
        contentHolder.removeAllViews()
        contentHolder.addView(buildPanel(tab), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun buildPanel(index: Int): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(24))
        }
        when (index) {
            0 -> {
                label(column, R.string.theme)
                column.addView(segmented(
                    listOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)),
                    { prefs.theme },
                    { prefs.theme = it; recreate() },
                ))
                label(column, R.string.background)
                column.addView(segmented(
                    listOf(getString(R.string.background_colors), getString(R.string.background_photo), getString(R.string.background_plain)),
                    { prefs.background },
                    { prefs.background = it; refreshPreview() },
                ))
                actionRow(column, getString(R.string.choose_background_photo)) {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    startActivityForResult(pick, PICK_PHOTO)
                }
                label(column, R.string.background_blur)
                column.addView(segmented(
                    listOf(getString(R.string.blur_none), getString(R.string.blur_light), getString(R.string.blur_medium), getString(R.string.blur_strong)),
                    { prefs.blur },
                    { prefs.blur = it; refreshPreview() },
                ))
                column.addView(colorRow(R.string.background_color, "backgroundTop", "backgroundBottom", 0.9f))
                actionRow(column, getString(R.string.import_theme)) {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    startActivityForResult(pick, OPEN_THEME)
                }
            }
            1 -> {
                label(column, R.string.key_shape)
                column.addView(segmented(
                    listOf(getString(R.string.shape_pill), getString(R.string.shape_rounded), getString(R.string.shape_square)),
                    { prefs.shape },
                    { prefs.shape = it; refreshPreview() },
                ))
                label(column, R.string.key_style)
                column.addView(segmented(
                    listOf(getString(R.string.style_glass), getString(R.string.style_clear), getString(R.string.style_borderless)),
                    { if (prefs.borderless) 2 else if (prefs.clearKeys) 1 else 0 },
                    { prefs.borderless = it == 2; prefs.clearKeys = it != 0; refreshPreview() },
                ))
                label(column, R.string.key_height)
                column.addView(segmented(
                    listOf(getString(R.string.height_compact), getString(R.string.height_normal), getString(R.string.height_tall)),
                    { prefs.size },
                    { prefs.size = it; refreshPreview() },
                ))
                label(column, R.string.quick_key)
                column.addView(chooseRow(
                    QuickKeys.all.map { getString(it.name) },
                    { QuickKeys.all.indexOfFirst { it.id == prefs.quickKey }.coerceAtLeast(0) },
                    { prefs.quickKey = QuickKeys.all[it].id; refreshPreview() },
                ))
                column.addView(transparencyRow(refreshIntro = false))
                column.addView(colorRow(R.string.key_color, "keyTop", "keyBottom", 0.88f))
                column.addView(colorRow(R.string.special_key_color, "specialTop", "specialBottom", 0.86f))
                column.addView(colorRow(R.string.key_text_color, "text"))
                column.addView(colorRow(R.string.accent_color, "accent"))
            }
            2 -> {
                label(column, R.string.font_family)
                column.addView(chooseRow(fontLabels(), { fontNames().indexOf(prefs.fontFamily).coerceAtLeast(0) }, {
                    prefs.fontFamily = fontNames().getOrElse(it) { ThemeCodec.DEFAULT_FONT }
                    refreshPreview()
                }))
                actionRow(column, getString(R.string.import_font)) {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    startActivityForResult(pick, PICK_FONT)
                }
                label(column, R.string.font_weight)
                column.addView(segmented(
                    listOf(getString(R.string.weight_regular), getString(R.string.weight_bold)),
                    { if (prefs.bold) 1 else 0 },
                    { prefs.bold = it == 1; refreshPreview() },
                ))
                column.addView(switchRow(R.string.font_italic, { prefs.italic }, { prefs.italic = it }, refresh = true))
            }
            3 -> {
                label(column, R.string.key_sound)
                val soundNames = listOf(getString(R.string.off), getString(R.string.sound_system)) +
                    KeySound.presets.map { getString(it.name) } + getString(R.string.sound_custom)
                val soundModes = listOf(KeySound.MODE_OFF, KeySound.MODE_SYSTEM) +
                    KeySound.presets.indices.map { KeySound.MODE_PRESET_START + it } + KeySound.MODE_FILE
                column.addView(chooseRow(soundNames, { soundModes.indexOf(prefs.soundMode).coerceAtLeast(0) }, {
                    prefs.soundMode = soundModes[it]
                    KeySound.refresh(this)
                }))
                val sameNames = listOf(getString(R.string.sound_same)) + soundNames
                val sameModes = listOf(Prefs.SAME_AS_KEYS) + soundModes
                fun otherSound(title: Int, kind: Int) {
                    label(column, title)
                    column.addView(chooseRow(
                        sameNames,
                        { sameModes.indexOf(prefs.soundModeFor(kind)).coerceAtLeast(0) },
                        {
                            prefs.setSoundModeFor(kind, sameModes[it])
                            KeySound.refresh(this)
                        },
                    ))
                }
                otherSound(R.string.space_sound, KeySound.SLOT_SPACE)
                otherSound(R.string.backspace_sound, KeySound.SLOT_DELETE)
                otherSound(R.string.enter_sound, KeySound.SLOT_ENTER)
                actionRow(column, getString(R.string.choose_sound_file)) {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                    startActivityForResult(pick, PICK_SOUND)
                }
                column.addView(switchRow(R.string.vibrate, { prefs.haptics }, { prefs.haptics = it }))
            }
            4 -> {
                label(column, R.string.corners)
                column.addView(segmented(
                    listOf(getString(R.string.corner_oval), getString(R.string.shape_square)),
                    { prefs.corners },
                    { prefs.corners = it; refreshPreview() },
                ))
                label(column, R.string.keyboard_layout)
                actionRow(column, getString(R.string.customize_toolbar)) { showToolbarDialog() }
                label(column, R.string.bottom_gap)
                column.addView(segmented(
                    listOf(getString(R.string.gap_small), getString(R.string.gap_medium), getString(R.string.gap_large)),
                    { prefs.bottomGap },
                    { prefs.bottomGap = it; refreshPreview() },
                ))
                column.addView(switchRow(R.string.number_row, { prefs.numberRow }, { prefs.numberRow = it }, refresh = true))
                label(column, R.string.typing_help_title)
                column.addView(switchRow(R.string.voice_offline, { prefs.voiceOffline }, { prefs.voiceOffline = it }))
                actionRow(column, getString(R.string.mic_permission)) { requestMicPermission() }
            }
            else -> {
                label(column, R.string.typing)
                column.addView(switchRow(R.string.autocorrect, { prefs.autocorrect }, { prefs.autocorrect = it }))
                column.addView(switchRow(R.string.auto_capitalization, { prefs.autoCaps }, { prefs.autoCaps = it }))
                column.addView(switchRow(R.string.suggestions, { prefs.suggestions }, { prefs.suggestions = it }))
                column.addView(switchRow(R.string.swipe_typing, { prefs.swipe }, { prefs.swipe = it }))
                column.addView(switchRow(R.string.double_space_period, { prefs.doubleSpace }, { prefs.doubleSpace = it }))
            }
        }
        return ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    // ---- Files ----

    private fun fontNames(): List<String> =
        if (CustomFont.hasFile(this)) ThemeCodec.fonts + CustomFont.KEY else ThemeCodec.fonts

    private fun fontLabels(): List<String> = listOf(
        getString(R.string.font_sans), getString(R.string.font_serif),
        getString(R.string.font_mono), getString(R.string.font_casual),
        getString(R.string.font_cursive),
    ) + if (CustomFont.hasFile(this)) listOf(getString(R.string.font_imported)) else emptyList()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            PICK_PHOTO -> {
                if (Backdrop.save(this, uri)) {
                    prefs.background = Backdrop.PHOTO
                    toast(R.string.background_saved)
                } else {
                    toast(R.string.could_not_read_picture)
                }
                if (inEditor) {
                    refreshPreview()
                    rebuildPanel()
                } else {
                    refreshIntroPreview()
                }
            }
            PICK_SOUND -> {
                val bytes = readBytes(uri, KeySound.MAX_FILE_BYTES + 1)
                if (bytes != null && KeySound.save(this, bytes)) {
                    prefs.soundMode = 2
                    KeySound.refresh(this)
                    toast(R.string.sound_imported)
                    rebuildPanel()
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
                    if (prefs.soundMode == 2 && !KeySound.hasFile(this)) prefs.soundMode = 1
                    KeySound.refresh(this)
                    toast(R.string.theme_imported)
                    recreate()
                }
            }
            PICK_FONT -> {
                val bytes = readBytes(uri, CustomFont.MAX_FILE_BYTES + 1)
                if (bytes != null && CustomFont.save(this, bytes)) {
                    prefs.fontFamily = CustomFont.KEY
                    toast(R.string.font_imported_saved)
                    refreshPreview()
                    rebuildPanel()
                } else {
                    toast(R.string.font_import_failed)
                }
            }
        }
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

    private fun requestMicPermission() {
        val permission = android.Manifest.permission.RECORD_AUDIO
        if (checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast(R.string.mic_granted)
        } else {
            requestPermissions(arrayOf(permission), 21)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 21) return
        val granted = grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        toast(if (granted) R.string.mic_permission_ok else R.string.voice_permission_needed)
    }

    // ---- Toolbar customization ----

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
            refreshPreview()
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
                LinearLayout.LayoutParams.MATCH_PARENT, minOf(dp(400), dp(50) * (ToolbarLayout.customizable.size + 1)),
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

    // ---- Shared controls ----

    private fun addCard(column: LinearLayout, vararg items: View) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(palette.surface)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), palette.border)
            }
            clipToOutline = true
            setPadding(dp(16), dp(8), dp(16), dp(12))
            elevation = dp(1).toFloat()
        }
        items.forEachIndexed { i, item ->
            card.addView(item, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (i < items.size - 1) {
                card.addView(View(this).apply {
                    setBackgroundColor((palette.text and 0x00FFFFFF) or (0x1A shl 24))
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
            }
        }
        column.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })
    }

    private fun label(column: LinearLayout, res: Int) {
        column.addView(labelView(res).apply { setPadding(dp(2), dp(14), 0, dp(4)) })
    }

    private fun labelView(res: Int) = text(getString(res), 13f, palette.accent, medium).apply {
        letterSpacing = 0.06f
        setPadding(0, dp(10), 0, dp(4))
    }

    /** A row of equal choices; the picked one fills with the accent colour. */
    private fun segmented(options: List<String>, get: () -> Int, set: (Int) -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        val buttons = mutableListOf<TextView>()
        fun style(button: TextView, selected: Boolean) {
            button.background = GradientDrawable().apply {
                setColor(if (selected) palette.accent else palette.surfaceMuted)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), if (selected) palette.accent else palette.border)
            }
            button.setTextColor(if (selected) palette.onAccent else palette.text)
            button.typeface = if (selected) medium else regular
        }
        fun refresh() = buttons.forEachIndexed { i, b -> style(b, i == get().coerceIn(options.indices)) }
        options.forEachIndexed { i, label ->
            val chip = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(3), dp(10), dp(3), dp(10))
                isClickable = true
                setOnClickListener {
                    set(i)
                    refresh()
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
            buttons += chip
        }
        refresh()
        return row
    }

    /**
     * Toggle row. [refresh] rebuilds the editor preview after a change; [refreshIntro]
     * does the same for the welcome pages' preview.
     */
    private fun switchRow(res: Int, get: () -> Boolean, set: (Boolean) -> Unit, refresh: Boolean = false, refreshIntro: Boolean = false): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(50)
        }
        row.addView(text(getString(res), 15f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val sw = Switch(this).apply {
            isChecked = get()
            showText = false
            trackDrawable = GradientDrawable().apply {
                cornerRadius = dp(13).toFloat()
                setColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(palette.accent, if (palette.night) 0xFF303036.toInt() else 0xFFD9D9DF.toInt()),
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
                if (refresh) refreshPreview()
                if (refreshIntro) refreshIntroPreview()
            }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        return row
    }

    private fun actionRow(column: LinearLayout, title: String, action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            isClickable = true
            background = RippleDrawable(
                ColorStateList.valueOf((palette.accent and 0x00FFFFFF) or (0x1F shl 24)),
                null,
                null,
            )
            setOnClickListener { action() }
        }
        row.addView(text(title, 15f, palette.accent, medium), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text("›", 20f, palette.accent).apply { setPadding(dp(6), 0, dp(6), dp(2)) })
        column.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
    }

    private fun chooseRow(options: List<String>, get: () -> Int, set: (Int) -> Unit): View {
        val value = text("", 14f, palette.muted).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        fun update() { value.text = options[get().coerceIn(options.indices)] }
        update()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            isClickable = true
            background = RippleDrawable(
                ColorStateList.valueOf((palette.accent and 0x00FFFFFF) or (0x1F shl 24)),
                null,
                null,
            )
        }
        row.addView(value, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text("›", 20f, palette.muted).apply { setPadding(dp(6), 0, 0, dp(2)) })
        row.setOnClickListener {
            val dialog = AlertDialog.Builder(this)
                .setSingleChoiceItems(options.toTypedArray(), get().coerceIn(options.indices)) { d, which ->
                    set(which)
                    update()
                    d.dismiss()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
            styleDialog(dialog)
        }
        return row
    }

    /** One colour setting: name, current colour dot and a colour picker. */
    private fun colorRow(titleRes: Int, token: String, secondToken: String? = null, factor: Float = 0.88f): View {
        val current = prefs.colorOverrides()[token] ?: palette.colorOf(token)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            isClickable = true
            background = RippleDrawable(
                ColorStateList.valueOf((palette.accent and 0x00FFFFFF) or (0x1F shl 24)),
                null,
                null,
            )
        }
        row.addView(text(getString(titleRes), 15f, palette.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(current)
                setStroke(dp(1), palette.border)
            }
        }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(6) })
        row.addView(text("›", 20f, palette.muted))
        row.setOnClickListener {
            pickColor(getString(titleRes), current) { picked ->
                prefs.addColor(token, picked)
                if (token == "accent") prefs.addColor("onAccent", ThemeCodec.contrastInk(picked))
                if (secondToken != null) prefs.addColor(secondToken, ThemeCodec.shade(picked, factor))
                // A new background colour only makes sense without a photo on top.
                if (token == "backgroundTop" && prefs.background == Backdrop.PHOTO) prefs.background = Backdrop.COLORS
                refreshPreview()
                rebuildPanel()
            }
        }
        return row
    }

    private fun transparencyRow(refreshIntro: Boolean): View {
        val value = text("", 14f, palette.muted)
        fun percent(): Int = ((255 - prefs.keyAlpha) * 100 / 255).coerceIn(0, 90)
        fun update() { value.text = getString(R.string.percent, percent()) }
        update()
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(12), 0, 0)
        }
        head.addView(text(getString(R.string.key_transparency), 13f, palette.accent, medium).apply { letterSpacing = 0.06f },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(value)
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
                override fun onStopTrackingTouch(bar: SeekBar?) {
                    if (refreshIntro) refreshIntroPreview() else refreshPreview()
                }
            })
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(head)
        box.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.setPadding(0, 0, 0, dp(8))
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
            background = GradientDrawable().apply {
                setColor(palette.surfaceMuted)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), palette.border)
            }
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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int, face: Typeface = regular) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = face
    }

    private fun note(value: String) = text(value, 12.5f, palette.muted).apply {
        setLineSpacing(0f, 1.22f)
    }

    private fun textButton(value: String, color: Int, action: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 14f
        typeface = medium
        setTextColor(color)
        setPadding(dp(14), dp(8), dp(8), dp(8))
        isClickable = true
        setOnClickListener { action() }
    }

    private fun tileButton(value: String, fill: Int, ink: Int, action: () -> Unit): Button {
        val corner = dp(14).toFloat()
        val bg = GradientDrawable().apply { setColor(fill); cornerRadius = corner }
        return Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 15f
            typeface = medium
            setTextColor(ink)
            stateListAnimator = null
            background = bg
            gravity = Gravity.CENTER
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(14), 0, dp(14), 0)
            setOnClickListener { action() }
        }
    }

    private fun styleDialog(dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
            setColor(palette.surface)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), palette.border)
        })
        for (which in intArrayOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE)) {
            val button = dialog.getButton(which) ?: continue
            button.isAllCaps = false
            button.textSize = 14.5f
            button.typeface = medium
            button.setTextColor(if (which == AlertDialog.BUTTON_POSITIVE) palette.accent else palette.muted)
        }
    }
}
