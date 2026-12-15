package com.kitsuneeesan.ruju

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import kotlin.concurrent.thread

/** The same widget, offered at 4x1 in the widget picker (it switches to the compact layout by size). */
class QuranRowWidget : QuranWidget()

/** A random verse instead of the verse of the day: a new one every few hours, or when its shuffle button is tapped. */
class QuranRandomWidget : QuranWidget() { override val random = true }

/**
 * Verse of the day: Arabic lines with their transliteration underneath, then the translation, split into
 * pages that fit the widget. Tapping the verse shows its next page; ‹ › switch verses (sideways swipes
 * belong to the launcher). Advances one verse per day (checked on each periodic update).
 */
open class QuranWidget : AppWidgetProvider() {

    /** Whether this provider shows random verses (see [QuranRandomWidget]); its buttons and verse are its own. */
    protected open val random = false

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action: () -> Unit = when (intent.action) {
            NEXT -> { { if (random) Quran.shuffle(context) else Quran.move(context, 1) } }
            PREV -> { { if (!random) Quran.move(context, -1) } }
            PAGE -> { { if (random) Quran.turnRandomPage(context) else Quran.turnPage(context) } }
            Intent.ACTION_MY_PACKAGE_REPLACED -> { {} }
            else -> return
        }
        refresh(context, action)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context) {}

    override fun onDeleted(context: Context, ids: IntArray) = ids.forEach { QuranBackground.delete(context, it) }

    // Resizing changes how much of the verse fits on a page.
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context) {}

    private fun refresh(context: Context, before: () -> Unit) {
        val pending = goAsync()
        thread {
            try {
                before()
                render(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val NEXT = "com.kitsuneeesan.ruju.QURAN_NEXT"
        private const val PREV = "com.kitsuneeesan.ruju.QURAN_PREV"
        private const val PAGE = "com.kitsuneeesan.ruju.QURAN_PAGE"

        /** A button of the daily widget, or (with [random]) of the random one: its own receiver and request codes. */
        private fun button(c: Context, action: String, code: Int, random: Boolean) = PendingIntent.getBroadcast(
            c, if (random) code + 100 else code,
            Intent(c, if (random) QuranRandomWidget::class.java else QuranWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
        )

        /**
         * Lays a verse out on pages the size of the verse area ([widthDp] x [heightDp]), measuring text with the
         * same fonts and sizes as w_quran_line (Arabic 22sp over transliteration 12sp italic) and w_quran_tr (13sp),
         * all times [scale].
         */
        private class Pager(c: Context, widthDp: Int, heightDp: Int, scale: Float) {
            private val dm = c.resources.displayMetrics
            private fun dp(v: Int) = v * dm.density
            private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, dm)
            private val arabic = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(AR_SP * scale) }
            private val latin = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = sp(LAT_SP * scale)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            private val translation = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(TR_SP * scale) }

            private val width = dp(widthDp).toInt()
            private val height = dp(heightDp)

            private fun textHeight(text: String, paint: TextPaint, spacing: Float = 1f) =
                StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                    .setLineSpacing(0f, spacing).setUseLineSpacingFromFallbacks(true).build().height

            private fun arabicOf(line: List<Pair<String, String>>) = line.joinToString(" ") { it.first }
            private fun latinOf(line: List<Pair<String, String>>) = line.map { it.second }.filter { it.isNotEmpty() }.joinToString(" ")

            /** Height of a w_quran_line (4dp top padding, Arabic, transliteration). */
            private fun lineHeight(line: List<Pair<String, String>>) =
                dp(4) + textHeight(arabicOf(line), arabic) + textHeight(latinOf(line), latin)

            /** Height of a w_quran_tr (1.1 line spacing; 6dp top padding when it follows lines on the same page). */
            private fun translationHeight(text: String) = textHeight(text, translation, 1.1f)

            sealed interface Block
            data class Line(val arabic: String, val latin: String) : Block
            data class Translation(val text: String) : Block

            fun pages(verse: Quran.Verse): List<List<Block>> {
                val lines = Quran.lines(verse.words) { line ->
                    arabic.measureText(arabicOf(line)) <= width && latin.measureText(latinOf(line)) <= width
                }
                val linePages = Quran.lines(lines) { page -> page.sumOf { lineHeight(it).toDouble() } <= height }
                val used = linePages.last().sumOf { lineHeight(it).toDouble() }
                val pages = linePages.map { page -> page.map<List<Pair<String, String>>, Block> { Line(arabicOf(it), latinOf(it)) } }
                // A short translation shares the last page; a long one gets pages of its own.
                if (used + dp(6) + translationHeight(verse.translation) <= height) {
                    return pages.dropLast(1) + listOf(pages.last() + Translation(verse.translation))
                }
                val words = verse.translation.split(' ').filter { it.isNotEmpty() }
                return pages + Quran.lines(words) { translationHeight(it.joinToString(" ")) <= height }
                    .map { listOf(Translation(it.joinToString(" "))) }
            }
        }

        /** [prefix] followed by "● ○ ○" ("3 / 13" when dots would get too long); just [prefix] for a single page. */
        private fun dots(current: Int, count: Int, prefix: String = ""): String {
            if (count <= 1) return prefix
            val gap = if (prefix.isEmpty()) "" else "   "
            if (count > 12) return "$prefix$gap${current + 1} / $count"
            return prefix + gap + List(count) { if (it == current) "●" else "○" }.joinToString(" ")
        }

        // Text sizes in w_quran_line / w_quran_tr / w_quran_compact's meta line, before the 4x1 scales them down.
        private const val AR_SP = 22f
        private const val LAT_SP = 12f
        private const val TR_SP = 13f
        private const val META_SP = 10f

        /** Below this height (dp) the widget uses the 4x1 layout. */
        private const val COMPACT_BELOW_DP = 150

        /**
         * The widget for the current verse and page, sized [widthDp] x [heightDp]. On Android 12+ both layouts are
         * sent, so the launcher swaps between them instantly while resizing (the options-changed refresh then
         * re-paginates for the exact size). May download the surah. Blocking.
         */
        internal fun views(
            c: Context, widthDp: Int, heightDp: Int, lockScreen: Boolean = false,
            widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID, random: Boolean = false,
        ): RemoteViews {
            fun build(height: Int, compact: Boolean) =
                layout(c, widthDp, height, compact, widgetId, random).also { if (lockScreen) it.clearBackground() }
            if (Build.VERSION.SDK_INT < 31) return build(heightDp, heightDp < COMPACT_BELOW_DP)
            return RemoteViews(mapOf(
                SizeF(0f, 0f) to build(minOf(heightDp, COMPACT_BELOW_DP - 1), compact = true),
                SizeF(0f, COMPACT_BELOW_DP.toFloat()) to build(maxOf(heightDp, COMPACT_BELOW_DP), compact = false),
            ))
        }

        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val SOFT_WHITE = 0xD9FFFFFF.toInt()

        internal fun layout(
            c: Context, widthDp: Int, heightDp: Int, compact: Boolean,
            widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID, random: Boolean = false,
        ): RemoteViews {
            val (s, a) = if (random) Quran.randomCurrent(c) else Quran.current(c)
            val v = RemoteViews(c.packageName, if (compact) R.layout.w_quran_compact else R.layout.w_quran)
            // On a picture background everything turns white (the picture is darkened a little behind it).
            val onImage = QuranBackground.apply(c, v, widgetId, widthDp, heightDp)
            if (onImage) {
                v.setTextColor(R.id.q_name, WHITE)
                v.setTextColor(R.id.q_meta, SOFT_WHITE)
                v.setTextColor(R.id.q_dots, SOFT_WHITE)
                listOf(R.id.q_icon, R.id.q_prev, R.id.q_next).forEach { v.setInt(it, "setColorFilter", WHITE) }
            }
            v.setOnClickPendingIntent(R.id.q_prev, button(c, PREV, 10, random))
            v.setOnClickPendingIntent(R.id.q_next, button(c, NEXT, 11, random))
            v.setOnClickPendingIntent(R.id.q_body, button(c, PAGE, 12, random))
            if (random) {
                // No "previous" for a random verse; › becomes shuffle.
                v.setViewVisibility(R.id.q_prev, View.GONE)
                v.setImageViewResource(R.id.q_next, R.drawable.ic_shuffle)
            }
            // The header (or, in the 4x1, the "Surah 2:59" line) opens this verse in the app's reader.
            val open = PendingIntent.getActivity(
                c, if (random) 113 else 13, Intent(c, AppActivity::class.java).putExtra("surah", s).putExtra("ayah", a),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            listOf(R.id.q_name, R.id.q_icon, R.id.q_meta).forEach { v.setOnClickPendingIntent(it, open) }
            v.setTextViewText(R.id.q_meta, c.getString(R.string.verse_of, a, Quran.COUNTS[s - 1]) + " · QS $s:$a")
            v.removeAllViews(R.id.q_body)

            val surah = runCatching { Quran.surah(c, s) }.getOrNull()
            if (surah == null) {
                v.setTextViewText(R.id.q_name, c.getString(R.string.surah_n, s))
                v.addView(R.id.q_body, RemoteViews(c.packageName, R.layout.w_quran_tr).apply {
                    setTextViewText(R.id.q_item, c.getString(R.string.quran_offline))
                })
                v.setTextViewText(R.id.q_dots, "")
                return v
            }
            v.setTextViewText(R.id.q_name, "${surah.getString("namaLatin")} · ${Surahs.all(c)[s - 1].meaning}")
            // Verse area: what's left of the widget around it (padding, header and dots / buttons and meta line).
            // ponytail: 4dp of slack for rounding; tune if a page ever clips.
            // One UI lays its colourful (blurred) widgets out at their real size, so a 4x1 is only ~72dp tall: there the
            // text shrinks to fit a line, from full size at 96dp down to 70% at 72dp.
            val k = if (compact) ((heightDp - 16) / 80f).coerceIn(0.6f, 1f) else 1f
            val pager = if (compact) Pager(c, widthDp - 4 - 2 * 32 - 16 - 4, (heightDp - 12 - 14 * k - 4).toInt(), k)
            else Pager(c, widthDp - 32 - 4, heightDp - 32 - 40 - 6 - 14 - 4, k)
            if (compact) v.setTextViewTextSize(R.id.q_meta, TypedValue.COMPLEX_UNIT_SP, META_SP * k)
            val pages = pager.pages(Quran.verse(c, s, a))
            val current = (if (random) Quran.randomPage(c) else Quran.page(c)) % pages.size
            // 4x1: "Al-Fatihah 1:7  ● ○ ○" centred under the verse, which is centred too.
            if (compact) v.setTextViewText(R.id.q_meta, dots(current, pages.size, "${surah.getString("namaLatin")} $s:$a"))
            val gravity = if (compact) Gravity.CENTER_HORIZONTAL else null
            for (block in pages[current]) v.addView(R.id.q_body, when (block) {
                is Pager.Line -> RemoteViews(c.packageName, R.layout.w_quran_line).apply {
                    setTextViewText(R.id.q_ar, block.arabic)
                    setTextViewText(R.id.q_lat, block.latin)
                    setTextViewTextSize(R.id.q_ar, TypedValue.COMPLEX_UNIT_SP, AR_SP * k)
                    setTextViewTextSize(R.id.q_lat, TypedValue.COMPLEX_UNIT_SP, LAT_SP * k)
                    if (onImage) { setTextColor(R.id.q_ar, WHITE); setTextColor(R.id.q_lat, SOFT_WHITE) }
                    gravity?.let { setInt(R.id.q_ar, "setGravity", it); setInt(R.id.q_lat, "setGravity", it) }
                }
                is Pager.Translation -> RemoteViews(c.packageName, R.layout.w_quran_tr).apply {
                    setTextViewText(R.id.q_item, block.text)
                    setTextViewTextSize(R.id.q_item, TypedValue.COMPLEX_UNIT_SP, TR_SP * k)
                    if (onImage) setTextColor(R.id.q_item, SOFT_WHITE)
                    gravity?.let { setInt(R.id.q_item, "setGravity", it) }
                    if (pages[current].size > 1) setViewPadding(R.id.q_item, 0, (6 * c.resources.displayMetrics.density).toInt(), 0, 0)
                }
            })
            v.setTextViewText(R.id.q_dots, dots(current, pages.size))
            v.setViewVisibility(R.id.q_dots, if (pages.size > 1) View.VISIBLE else View.GONE)
            return v
        }

        fun render(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val providers = listOf(QuranWidget::class.java to false, QuranRowWidget::class.java to false, QuranRandomWidget::class.java to true)
            val ids = providers.flatMap { (cls, _) -> manager.getAppWidgetIds(ComponentName(c, cls)).asList() }
            if (ids.isEmpty()) return
            for ((cls, random) in providers) for (id in manager.getAppWidgetIds(ComponentName(c, cls))) {
                val options = manager.getAppWidgetOptions(id)
                // Portrait: the narrowest width and the tallest height.
                val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
                val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
                manager.updateAppWidget(id, views(c, width, height, manager.isOnLockScreen(id), id, random))
            }
            // Fetch the following surah ahead of time so tomorrow's verse also works offline.
            val next = Quran.current(c).first % 114 + 1
            if (!Quran.isSaved(c, next)) runCatching { Quran.surah(c, next) }
        }
    }
}
