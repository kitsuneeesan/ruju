package com.kitsuneeesan.jadwalshalat

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Building blocks of the settings screens: a scrolling page of rounded cards in the phone's palette colours. */
internal class Ui(private val a: Activity) {
    private val dp = a.resources.displayMetrics.density

    fun px(v: Int) = (v * dp).toInt()

    private fun colors(id: Int) = a.getColorStateList(id)

    fun spaced(top: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(top) }

    fun column() = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    /** Make the activity a scrolling, padded column (returned), clear of the system bars. */
    fun page(): LinearLayout {
        val col = column().apply { setPadding(px(16), px(8), px(16), px(32)) }
        a.setContentView(ScrollView(a).apply { fitsSystemWindows = true; addView(col) })
        return col
    }

    fun text(value: CharSequence, sp: Float, color: Int = R.color.ui_text, medium: Boolean = false) = TextView(a).apply {
        text = value
        textSize = sp
        setTextColor(colors(color))
        if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun rounded(fill: Int, radius: Int = 24) = GradientDrawable().apply { cornerRadius = px(radius).toFloat(); color = colors(fill) }

    /** The screen's big title. */
    fun title(res: Int) = text(a.getString(res), 30f, medium = true).apply { setPadding(px(8), px(28), px(8), 0) }

    /** A small accent heading above a card. */
    fun heading(res: Int) = text(a.getString(res), 14f, R.color.w_accent, medium = true).apply { setPadding(px(16), px(28), px(16), px(10)) }

    /** Grey small print under a card. */
    fun footer(value: CharSequence) = text(value, 13f, R.color.ui_muted).apply { setPadding(px(16), px(8), px(16), 0) }

    /** A rounded card; rows added to it get hairline dividers between them. */
    fun card(fill: Int = R.color.ui_card) = column().apply {
        background = rounded(fill)
        clipToOutline = true
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        dividerDrawable = InsetDrawable(GradientDrawable().apply { color = colors(R.color.ui_line); setSize(0, 1) }, px(18), 0, px(18), 0)
    }

    /** A heading and its card on [page]; returns the card, for the section's rows. */
    fun section(page: LinearLayout, label: Int) = card().also {
        page.addView(heading(label))
        page.addView(it)
    }

    /** One line of a card: an optional accent [icon], a title (+ [subtitle]), then [end] (a switch, a value…). */
    fun row(title: CharSequence, subtitle: CharSequence? = null, icon: Int = 0, end: View? = null, onClick: (() -> Unit)? = null) =
        LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(64)
            setPadding(px(18), px(12), px(14), px(12))
            if (icon != 0) {
                addView(ImageView(a).apply { setImageResource(icon); imageTintList = colors(R.color.w_accent) },
                    LinearLayout.LayoutParams(px(24), px(24)).apply { marginEnd = px(16) })
            }
            addView(column().apply {
                addView(text(title, 16f))
                subtitle?.let { addView(text(it, 13f, R.color.ui_muted).apply { setPadding(0, px(2), 0, 0) }) }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            end?.let { addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = px(12) }) }
            if (onClick != null) {
                setOnClickListener { onClick() }
                val ripple = TypedValue().also { a.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }
                background = a.getDrawable(ripple.resourceId)
            }
        }

    /** A row's trailing value with a chevron, e.g. the chosen city. */
    fun value() = text("", 15f, R.color.ui_muted).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_right, 0)
        compoundDrawableTintList = colors(R.color.ui_muted)
        gravity = Gravity.CENTER_VERTICAL
        maxWidth = px(190)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    /** A full-width pill button, filled with the accent or (![filled]) a soft wash of it. */
    fun pill(label: CharSequence, filled: Boolean = true, onClick: () -> Unit) =
        text(label, 16f, if (filled) R.color.ui_on_accent else R.color.w_accent, medium = true).apply {
            gravity = Gravity.CENTER
            minHeight = px(56)
            setPadding(px(20), 0, px(20), 0)
            background = RippleDrawable(ColorStateList.valueOf(0x33808080), rounded(if (filled) R.color.w_accent else R.color.ui_accent_soft, 28), null)
            setOnClickListener { onClick() }
        }

    fun picture(res: Int) = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageResource(res) }

    /** A preview tile with its name underneath, outlined in the accent when [selected]; [fill] draws the preview. */
    fun tile(label: Int, selected: Boolean, onClick: () -> Unit, fill: FrameLayout.() -> Unit) = column().apply {
        addView(FrameLayout(a).apply {
            background = rounded(R.color.ui_line, 18)
            foreground = GradientDrawable().apply {
                cornerRadius = px(18).toFloat()
                setStroke(px(if (selected) 3 else 1), colors(if (selected) R.color.w_accent else R.color.ui_line))
            }
            clipToOutline = true
            fill()
        }, LinearLayout.LayoutParams(MATCH_PARENT, px(88)))
        addView(text(a.getString(label), 13f, if (selected) R.color.w_accent else R.color.ui_muted, medium = selected).apply {
            gravity = Gravity.CENTER
            setPadding(0, px(8), 0, 0)
        })
        setOnClickListener { onClick() }
    }

    /** [tiles], [per] to a row, all the same width. */
    fun grid(tiles: List<View>, per: Int) = column().apply {
        tiles.chunked(per).forEachIndexed { i, chunk ->
            addView(LinearLayout(a).apply {
                (chunk + List(per - chunk.size) { View(a) }).forEachIndexed { j, t ->
                    addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (j > 0) marginStart = px(12) })
                }
            }, spaced(if (i > 0) 16 else 0))
        }
    }
}
