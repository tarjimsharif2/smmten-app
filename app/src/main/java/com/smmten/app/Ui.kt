package com.smmten.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat

/**
 * Programmatic UI kit matching the approved v2 design (same-to-same
 * website mobile view): white rounded cards on lavender background,
 * orange-pink gradient buttons, dark purple hero, equal stat cards.
 * Night mode swaps the palette; every screen rebuilds on toggle.
 */
object Ui {
    var dark: Boolean = false
        private set

    fun initTheme(ctx: Context) {
        dark = Store.getBool(ctx, "night_mode", false)
        AppCompatDelegate.setDefaultNightMode(
            if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    fun toggleTheme(ctx: Context) {
        dark = !dark
        Store.putBool(ctx, "night_mode", dark)
        AppCompatDelegate.setDefaultNightMode(
            if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    // palette
    val bg: Int get() = if (dark) Color.parseColor("#120A24") else Color.parseColor("#F4F1FA")
    val card: Int get() = if (dark) Color.parseColor("#1E1438") else Color.WHITE
    val ink: Int get() = if (dark) Color.parseColor("#F3EFFF") else Color.parseColor("#1B1230")
    val muted: Int get() = if (dark) Color.parseColor("#A79BC4") else Color.parseColor("#6E6390")
    val line: Int get() = if (dark) Color.parseColor("#33255C") else Color.parseColor("#E4DEF2")
    val chipBg: Int get() = if (dark) Color.parseColor("#2A1D4E") else Color.parseColor("#F1EDFA")
    val inputBg: Int get() = if (dark) Color.parseColor("#170E30") else Color.WHITE
    val cream: Int get() = if (dark) Color.parseColor("#3A2A12") else Color.parseColor("#FFF3E0")
    val orange: Int = Color.parseColor("#FF6A00")
    val pink: Int = Color.parseColor("#F7255E")
    val purple: Int = Color.parseColor("#3B0A6D")
    val purple2: Int = Color.parseColor("#6D28D9")
    val green: Int = Color.parseColor("#12B76A")
    val red: Int = Color.parseColor("#E5484D")
    val blue: Int = Color.parseColor("#229ED9")
    val whatsapp: Int = Color.parseColor("#25D366")

    fun dp(ctx: Context, v: Int): Int =
        (v * ctx.resources.displayMetrics.density).toInt()

    fun gradient(radiusDp: Float = 14f): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(orange, pink)
    ).apply { cornerRadius = radiusDp * 3f }

    fun heroGradient(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(purple, purple2)
    )

    fun rounded(color: Int, radiusDp: Float = 16f, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = radiusDp * 3f
            if (stroke != null) setStroke(2, stroke)
        }

    fun circle(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    // ---- text ----
    fun text(
        ctx: Context, s: String, size: Float = 14f, bold: Boolean = false,
        color: Int = ink, gravity: Int = Gravity.START
    ): TextView = TextView(ctx).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        this.gravity = gravity
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = true
    }

    fun title(ctx: Context, s: String): TextView = text(ctx, s, 20f, true)

    fun label(ctx: Context, s: String): TextView =
        text(ctx, s, 13f, true).apply {
            setPadding(0, dp(ctx, 12), 0, dp(ctx, 6))
        }

    fun muted(ctx: Context, s: String, size: Float = 12.5f): TextView =
        text(ctx, s, size, false, muted)

    // ---- containers ----
    fun column(ctx: Context, padding: Int = 0): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            if (padding > 0) setPadding(dp(ctx, padding), dp(ctx, padding), dp(ctx, padding), dp(ctx, padding))
        }

    fun row(ctx: Context, gravity: Int = Gravity.CENTER_VERTICAL): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            this.gravity = gravity
        }

    fun card(ctx: Context, padding: Int = 16): LinearLayout =
        column(ctx, padding).apply {
            background = rounded(card, 18f, line)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 12) }
            elevation = dp(ctx, 1).toFloat()
        }

    fun spacer(ctx: Context, h: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(ctx, h))
    }

    fun hSpacer(ctx: Context, w: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(dp(ctx, w), 1)
    }

    fun divider(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(line)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 1
        ).apply { topMargin = dp(ctx, 10); bottomMargin = dp(ctx, 10) }
    }

    // ---- controls ----
    fun gradientButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = gradient(14f)
            setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClick() }
        }

    fun outlineButton(
        ctx: Context, label: String, color: Int = pink, onClick: () -> Unit
    ): TextView = TextView(ctx).apply {
        text = label
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = rounded(card, 14f, color)
        setPadding(dp(ctx, 14), dp(ctx, 11), dp(ctx, 14), dp(ctx, 11))
        isClickable = true
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }

    fun chip(ctx: Context, label: String, selected: Boolean, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            if (selected) {
                background = gradient(20f)
                setTextColor(Color.WHITE)
            } else {
                background = rounded(chipBg, 20f, line)
                setTextColor(ink)
            }
            setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8))
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(ctx, 8) }
            setOnClickListener { onClick() }
        }

    fun chipRow(ctx: Context, chips: List<View>): HorizontalScrollView =
        HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(row(ctx).apply { chips.forEach { addView(it) } })
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 12) }
        }

    fun input(
        ctx: Context, hint: String, password: Boolean = false,
        number: Boolean = false, decimal: Boolean = false,
        multiline: Boolean = false, email: Boolean = false
    ): EditText = EditText(ctx).apply {
        this.hint = hint
        setHintTextColor(muted)
        setTextColor(ink)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        background = rounded(inputBg, 14f, line)
        setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
        inputType = when {
            password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            email -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            decimal -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            number -> InputType.TYPE_CLASS_NUMBER
            multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            else -> InputType.TYPE_CLASS_TEXT
        }
        if (multiline) {
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    fun spinner(ctx: Context, items: List<String>): Spinner =
        Spinner(ctx).apply {
            background = rounded(inputBg, 14f, line)
            setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
            adapter = ArrayAdapter(
                ctx, android.R.layout.simple_spinner_dropdown_item, items
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

    fun badge(ctx: Context, label: String, color: Int): TextView =
        TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(color)
            background = rounded(
                Color.argb(28, Color.red(color), Color.green(color), Color.blue(color)), 12f
            )
            setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
        }

    fun icon(ctx: Context, res: Int, tint: Int = ink, sizeDp: Int = 24): ImageView =
        ImageView(ctx).apply {
            setImageResource(res)
            setColorFilter(tint)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
        }

    fun iconButton(
        ctx: Context, res: Int, tint: Int = ink, bg: Int? = null,
        sizeDp: Int = 40, onClick: () -> Unit
    ): android.widget.FrameLayout {
        val frame = android.widget.FrameLayout(ctx)
        if (bg != null) frame.background = rounded(bg, 12f, line)
        val img = icon(ctx, res, tint, (sizeDp * 0.58).toInt())
        frame.addView(
            img,
            android.widget.FrameLayout.LayoutParams(
                dp(ctx, (sizeDp * 0.58).toInt()), dp(ctx, (sizeDp * 0.58).toInt()),
                Gravity.CENTER
            )
        )
        frame.layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
        frame.isClickable = true
        frame.setOnClickListener { onClick() }
        return frame
    }

    /** Avatar circle with initial letter (website style). */
    fun avatar(ctx: Context, name: String, sizeDp: Int = 40): TextView =
        TextView(ctx).apply {
            text = name.trim().firstOrNull()?.uppercase() ?: "S"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeDp * 0.42f)
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(pink, purple2)
            ).apply { shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
        }

    fun statusColor(status: String): Int = when {
        status.contains("complet", true) -> green
        status.contains("progress", true) -> blue
        status.contains("partial", true) -> orange
        status.contains("cancel", true) -> red
        status.contains("pending", true) -> orange
        status.contains("process", true) -> purple2
        status.contains("answer", true) -> green
        status.contains("closed", true) -> muted
        else -> purple2
    }

    fun loadImage(ctx: Context, url: String, target: ImageView) {
        if (!url.startsWith("https://")) return
        Net.bg {
            val bytes = Net.downloadBytes(url) ?: return@bg
            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return@bg
            Net.ui { target.setImageBitmap(bmp) }
        }
    }
}
