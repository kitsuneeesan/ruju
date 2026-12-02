package com.kitsuneeesan.jadwalshalat

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * Opens when a Quran widget is added (and from the widget's "Settings"): pick its background —
 * transparent, glass, a preset picture or your own photo — and optionally save every surah for offline use.
 */
class QuranStyleActivity : Activity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Accept up front so leaving with Back still adds the widget (with the current / default background).
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val ui = Ui(this)
        val page = ui.page()
        page.addView(ui.title(R.string.bg_title))
        val current = QuranBackground.get(this, widgetId)
        val options = listOf(QuranBackground.TRANSPARENT to R.string.bg_transparent, QuranBackground.GLASS to R.string.bg_glass) +
            QuranBackground.PRESETS.map { (key, v) -> key to v.second } + (QuranBackground.PHOTO to R.string.bg_photo)
        page.addView(ui.grid(options.map { (key, label) ->
            ui.tile(label, key == current, { if (key == QuranBackground.PHOTO) pickPhoto() else choose(key) }) { preview(ui, key) }
        }, 2), ui.spaced(24))
        page.addView(ui.heading(R.string.quran))
        lateinit var save: TextView
        save = ui.pill(getString(R.string.save_quran), filled = false) { saveQuran(save) }
        page.addView(save)
    }

    /** What background [key] looks like, drawn into its tile. */
    private fun FrameLayout.preview(ui: Ui, key: String) {
        when (key) {
            QuranBackground.GLASS -> addView(ui.picture(R.drawable.qbg_aurora).apply { foreground = ui.rounded(BaseWidget.panel(this@QuranStyleActivity), 0) })
            in QuranBackground.PRESETS -> addView(ui.picture(QuranBackground.PRESETS.getValue(key).first))
            QuranBackground.PHOTO -> QuranBackground.photoFile(this@QuranStyleActivity, widgetId).takeIf { it.exists() }
                ?.let { addView(ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(BitmapFactory.decodeFile(it.path)) }) }
                ?: addView(ui.text("+", 32f, R.color.ui_muted).apply { gravity = Gravity.CENTER })
        }
    }

    private fun choose(key: String) {
        QuranBackground.set(this, widgetId, key)
        thread { QuranWidget.render(this) }
        finish()
    }

    private fun pickPhoto() {
        // The system photo picker needs no storage permission.
        val pick = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES)
        else Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
        @Suppress("DEPRECATION")
        startActivityForResult(pick, PICK_PHOTO)
    }

    @Deprecated("Activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_PHOTO || resultCode != RESULT_OK || uri == null) return
        thread {
            val ok = runCatching { QuranBackground.savePhoto(this, widgetId, uri) }.isSuccess
            runOnUiThread {
                if (ok) choose(QuranBackground.PHOTO)
                else Toast.makeText(this, R.string.bg_photo_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Download every surah that isn't saved yet, so the verse widget works fully offline. */
    private fun saveQuran(button: TextView) {
        button.isEnabled = false
        thread {
            var saved = 0
            for (n in 1..114) {
                if (runCatching { Quran.surah(this, n) }.isSuccess) saved++
                runOnUiThread { button.text = getString(R.string.saving_quran, n) }
            }
            QuranWidget.render(this)
            runOnUiThread {
                button.isEnabled = true
                button.text = if (saved == 114) getString(R.string.quran_saved) else getString(R.string.quran_save_failed, saved)
            }
        }
    }

    private companion object {
        const val PICK_PHOTO = 1
    }
}
