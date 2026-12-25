package com.kitsuneeesan.ruju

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
import java.time.LocalDate
import kotlin.concurrent.thread

/**
 * Debug only: marketing shots for the README / social posts.
 *   adb shell am start -n com.kitsuneeesan.ruju.debug/com.kitsuneeesan.ruju.ShowcaseActivity --es scene night|day|quran
 * night and day show the prayer widgets, or with --ez more true Prayer Orbit and the reading target; --ez baca true every size of the target.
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
            else -> widgets(root, night = scene == "night", more = intent.getBooleanExtra("more", false))
        }
    }

    /** The Quran widget at 4x2 (Al-Fatihah 2) and 4x1 (Al-Fatihah 3), both transparent, on the night wallpaper. */
    private fun quran(root: FrameLayout) {
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.showcase_night)
            scaleType = ImageView.ScaleType.CENTER_CROP
        })
        val width = (resources.displayMetrics.widthPixels / dp - 32).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(px(width.toFloat()), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        thread {
            val views = listOf(210 to 2, 96 to 3).map { (h, ayah) -> h to QuranWidget.layout(this, width, h, compact = h < 150, verse = 1 to ayah) }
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

    private fun widgets(root: FrameLayout, night: Boolean, more: Boolean) {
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

        if (intent.getBooleanExtra("baca", false)) {
            thread {
                val today = LocalDate.now().toEpochDay()
                // Made up, like below: --es state none | new | done shows those instead.
                val target = when (intent.getStringExtra("state")) {
                    "none" -> null
                    "new" -> BacaTarget(BacaType.RANGE, 1, 2, 30, today)
                    "done" -> BacaTarget(BacaType.RANGE, 112, 114, 7, today - 3, 114)
                    else -> BacaTarget(BacaType.KHATAM, 1, 114, 90, today - 36, 17, 45)
                }
                val all = BacaWidget.previews(themed, target)  // smallest first
                val (tiny, row, small, wide, card) = all
                runOnUiThread {
                    // --ez wide true: the 3x2 and the 4x3 at 3x3, in place of the 4-column ones.
                    val narrow = intent.getBooleanExtra("wide", false)
                    slot(grid, all.last(), if (narrow) 245f else width, 292f)
                    slot(grid, if (narrow) wide else card, if (narrow) 245f else width, 182f, gap)
                    val pair = LinearLayout(this)
                    grid.addView(pair, LinearLayout.LayoutParams(px(width), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(gap) })
                    slot(pair, small, half, 182f)
                    pair.addView(View(this), LinearLayout.LayoutParams(px(gap), 1))
                    slot(pair, tiny, half, 72f)
                    slot(grid, row, width, 72f, gap)
                }
            }
            return
        }
        if (more) {
            thread {
                val (orbitSmall, orbit) = OrbitWidget.previews(themed)
                // A made-up target, not the one on the phone: the whole Quran in 90 days, 36 days in.
                val (_, row, small, _, card) = BacaWidget.previews(themed, BacaTarget(BacaType.KHATAM, 1, 114, 90, LocalDate.now().toEpochDay() - 36, 47))
                runOnUiThread {
                    slot(grid, orbit, width, 182f)
                    val pair = LinearLayout(this)
                    grid.addView(pair, LinearLayout.LayoutParams(px(width), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(gap) })
                    slot(pair, orbitSmall, half, 182f)
                    pair.addView(View(this), LinearLayout.LayoutParams(px(gap), 1))
                    slot(pair, small, half, 182f)
                    slot(grid, card, width, 182f, gap)
                    slot(grid, row, width, 72f, gap)
                }
            }
            return
        }
        thread {
            // Order matches BaseWidget.SIZES: tiny, row, small, tall, clock, card.
            val all = BaseWidget.previews(themed).map { it.second }
            val (tiny, row, small, tall, clock) = all
            val card = all[5]
            runOnUiThread {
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
