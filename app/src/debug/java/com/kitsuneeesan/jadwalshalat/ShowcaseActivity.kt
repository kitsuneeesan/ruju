package com.kitsuneeesan.jadwalshalat

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Outline
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import kotlin.concurrent.thread

/**
 * Debug only: marketing shots for the README / social posts.
 *   adb shell am start -n com.kitsuneeesan.jadwalshalat/.ShowcaseActivity --es scene night|day|quran
 */
class ShowcaseActivity : Activity() {
    private val dp by lazy { resources.displayMetrics.density }
    private fun px(v: Float) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        val root = FrameLayout(this)
        setContentView(root)
        window.insetsController?.hide(WindowInsets.Type.systemBars())
        when (val scene = intent.getStringExtra("scene") ?: "night") {
            "quran" -> quran(root)
            else -> widgets(root, night = scene == "night")
        }
    }

    /** The Quran widget at 4x2 and 4x1 (both transparent) on the night wallpaper. */
    private fun quran(root: FrameLayout) {
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.showcase_night)
            scaleType = ImageView.ScaleType.CENTER_CROP
        })
        val width = (resources.displayMetrics.widthPixels / dp - 32).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(px(width.toFloat()), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        thread {
            val views = listOf(210, 96).map { it to QuranWidget.layout(this, width, it, compact = it < 150) }
            runOnUiThread {
                views.forEachIndexed { i, (height, rv) ->
                    val frame = FrameLayout(this)
                    frame.addView(rv.apply(this, frame))
                    col.addView(frame, LinearLayout.LayoutParams(px(width.toFloat()), px(height.toFloat())).apply {
                        if (i > 0) topMargin = px(28f)
                    })
                }
            }
        }
    }

    private fun widgets(root: FrameLayout, night: Boolean) {
        root.addView(ImageView(this).apply {
            setImageResource(if (night) R.drawable.showcase_night else R.drawable.showcase_day)
            scaleType = ImageView.ScaleType.CENTER_CROP
        })
        val config = Configuration(resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        val themed = createConfigurationContext(config)
        // One UI Home's real widget sizes (dp): 4 / 3 / 2 columns are 334 / 245 / 156 wide, 1 / 2 rows 72 / 182 tall.
        // Centred: the 4x2 card, the 4x1 row, the 2x3 beside the 2x2 over the 2x1, and the 3x2 clock underneath
        // (778dp in all), so the README images are crops at fixed offsets.
        val width = 334f
        val half = 156f
        val gap = 22f
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(grid, FrameLayout.LayoutParams(px(width), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        thread {
            // Order matches BaseWidget.SIZES: tiny, row, small, tall, clock, card.
            val all = BaseWidget.previews(themed).map { it.second }
            val (tiny, row, small, tall, clock) = all
            val card = all[5]
            runOnUiThread {
                fun slot(parent: LinearLayout, rv: android.widget.RemoteViews, w: Float, h: Float, top: Float = 0f) {
                    val frame = FrameLayout(themed)
                    frame.addView(rv.apply(themed, frame))
                    // The shape One UI Home clips widgets to: a 1-row widget is a pill, taller ones get 24dp corners.
                    val radius = px(if (h <= 72f) h / 2 else 24f).toFloat()
                    frame.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
                    }
                    frame.clipToOutline = true
                    parent.addView(frame, LinearLayout.LayoutParams(px(w), px(h)).apply { topMargin = px(top) })
                }
                slot(grid, card, width, 182f)
                slot(grid, row, width, 72f, gap)
                val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                grid.addView(bottom, LinearLayout.LayoutParams(px(width), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(gap) })
                val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                bottom.addView(left)
                bottom.addView(View(this), LinearLayout.LayoutParams(px(gap), 1))
                bottom.addView(right)
                slot(left, tall, half, 182f + gap + 72f)
                slot(right, small, half, 182f)
                slot(right, tiny, half, 72f, gap)
                slot(grid, clock, 245f, 182f, gap)
            }
        }
    }
}
