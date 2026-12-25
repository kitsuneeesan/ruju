package com.kitsuneeesan.ruju

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.time.LocalDate
import java.time.temporal.ChronoField
import java.time.LocalTime
import kotlin.concurrent.thread

/** Settings, for the app and all its widgets at once. */
class MainActivity : Activity() {
    private val ui by lazy { Ui(this) }
    private lateinit var place: TextView
    private lateinit var status: TextView
    private lateinit var auto: Switch
    private lateinit var debt: TextView
    private lateinit var province: TextView
    private lateinit var city: TextView
    private lateinit var method: TextView
    private lateinit var asr: TextView
    private lateinit var source: TextView
    private lateinit var abroad: List<View>
    private lateinit var manual: List<View>
    private lateinit var background: View
    private lateinit var mock: LinearLayout
    private lateinit var mockName: TextView
    private lateinit var mockTime: TextView
    private lateinit var mockIn: TextView
    private lateinit var exactAlarm: View

    private val labels = intArrayOf(R.string.subuh, R.string.dzuhur, R.string.ashar, R.string.maghrib, R.string.isya)
    private val icons = intArrayOf(R.drawable.ic_subuh, R.drawable.ic_dzuhur, R.drawable.ic_ashar, R.drawable.ic_maghrib, R.drawable.ic_isya)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Header: where the times are for.
        val page = ui.page()
        page.addView(ui.title(R.string.app_name))
        place = ui.text(Shalat.location(this).let { (p, k) -> "$k, $p" }, 15f, R.color.ui_muted).apply {
            val pin = getDrawable(R.drawable.ic_pin)!!.mutate().apply { setBounds(0, 0, ui.px(16), ui.px(16)); setTint(getColor(R.color.ui_muted)) }
            setCompoundDrawablesRelative(pin, null, null, null)
            compoundDrawablePadding = ui.px(6)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.px(8), ui.px(8), ui.px(8), 0)
        }
        page.addView(place)
        status = ui.text("", 13f, R.color.w_accent).apply { setPadding(ui.px(8), ui.px(6), ui.px(8), 0); visibility = View.GONE }
        page.addView(status)

        val location = ui.section(page, R.string.section_location)
        auto = Switch(this).apply {
            isChecked = Shalat.isAuto(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Shalat.setAuto(this@MainActivity, on); applyMode() }
        }
        location.addView(ui.row(getString(R.string.auto_location), getString(R.string.auto_location_hint), R.drawable.ic_pin, auto) { auto.toggle() })
        province = ui.value()
        city = ui.value()
        manual = listOf(
            ui.row(getString(R.string.province), end = province) { pickProvince() },
            ui.row(getString(R.string.city), end = city) { if (Shalat.abroad(this) != null) pickProvince() else pickCity(Shalat.location(this).first) },
        )
        manual.forEach(location::addView)
        background = ui.row(getString(R.string.background_location), end = ui.value()) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        }
        location.addView(background)
        // Outside Indonesia only: whose angles, and which Asr.
        method = ui.value()
        asr = ui.value()
        abroad = listOf(
            ui.row(getString(R.string.method), end = method) {
                val names = arrayOf(getString(R.string.method_auto)) + Method.entries.map { it.label }
                AlertDialog.Builder(this).setTitle(R.string.method)
                    .setSingleChoiceItems(names, (Shalat.method(this)?.ordinal ?: -1) + 1) { d, i -> d.dismiss(); Shalat.setMethod(this, Method.entries.getOrNull(i - 1)); refresh() }
                    .show()
            },
            ui.row(getString(R.string.asr_time), end = asr) {
                AlertDialog.Builder(this).setTitle(R.string.asr_time)
                    .setSingleChoiceItems(arrayOf(getString(R.string.asr_shafi), getString(R.string.asr_hanafi)), if (Shalat.abroad(this)?.hanafi == true) 1 else 0) { d, i -> d.dismiss(); Shalat.setHanafi(this, i == 1); refresh() }
                    .show()
            },
        ).onEach { it.visibility = View.GONE; location.addView(it) }
        source = ui.text("", 13f, R.color.ui_muted).apply { setPadding(ui.px(8), ui.px(8), ui.px(8), 0) }
        page.addView(source)

        val look = ui.section(page, R.string.bg_title)
        look.addView(opacityPreview(), LinearLayout.LayoutParams(MATCH_PARENT, ui.px(184)))
        look.addView(opacitySlider())
        exactAlarm = ui.row(getString(R.string.exact_alarm), end = ui.value()) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
        look.addView(exactAlarm)
        page.addView(ui.footer(getString(R.string.panel_hint)))

        val adhan = ui.section(page, R.string.adhan_section)
        labels.forEachIndexed { i, label ->
            val toggle = Switch(this).apply {
                isChecked = Adhan.isOn(this@MainActivity, i)
                setOnCheckedChangeListener { _, on ->
                    Adhan.setOn(this@MainActivity, i, on)
                    if (on && !Adhan.canNotify(this@MainActivity)) {
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATIONS)
                    }
                    // The reminder steps aside for the adhan's own notification at prayer time.
                    thread { Adhan.scheduleNext(this@MainActivity); Reminder.scheduleNext(this@MainActivity) }
                }
            }
            adhan.addView(ui.row(getString(label), icon = icons[i], end = toggle) { toggle.toggle() })
        }
        adhan.addView(ui.row(getString(R.string.adhan_test), icon = R.drawable.ic_mosque, end = ui.value()) {
            if (!Adhan.canNotify(this)) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATIONS)
            Adhan.ring(this, 2, System.currentTimeMillis()) // plays the regular adhan; Stop is on the notification
        })
        page.addView(ui.footer(getString(R.string.adhan_hint)))

        // A notification at every prayer (not the adhan) with a "Prayed" button, coming again until it's ticked.
        val reminder = ui.section(page, R.string.reminder_section)
        val remind = Switch(this).apply {
            isChecked = Reminder.isOn(this@MainActivity)
            setOnCheckedChangeListener { _, on ->
                Reminder.setOn(this@MainActivity, on)
                if (on && !Adhan.canNotify(this@MainActivity)) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATIONS)
                thread { Reminder.scheduleNext(this@MainActivity) }
            }
        }
        reminder.addView(ui.row(getString(R.string.reminder_switch), getString(R.string.reminder_switch_hint), R.drawable.ic_mosque, remind) { remind.toggle() })
        val counts = resources.getStringArray(R.array.reminder_counts)
        val count = ui.value().apply { text = counts[Reminder.count(this@MainActivity) - 1] }
        reminder.addView(ui.row(getString(R.string.reminder_count), end = count) {
            AlertDialog.Builder(this).setTitle(R.string.reminder_count)
                .setSingleChoiceItems(counts, Reminder.count(this) - 1) { d, i ->
                    Reminder.setCount(this, i + 1)
                    count.text = counts[i]
                    d.dismiss()
                    thread { Reminder.scheduleNext(this) }
                }.show()
        })
        reminder.addView(ui.row(getString(R.string.reminder_test), end = ui.value()) {
            if (!Adhan.canNotify(this)) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATIONS)
            Reminder.test(this)
        })
        page.addView(ui.footer(getString(R.string.reminder_hint, Reminder.LAST_MINUTES)))

        val ramadan = ui.section(page, R.string.imsak)
        val imsak = Switch(this).apply {
            isChecked = Adhan.isOn(this@MainActivity, Adhan.IMSAK)
            setOnCheckedChangeListener { _, on ->
                Adhan.setOn(this@MainActivity, Adhan.IMSAK, on)
                if (on && !Adhan.canNotify(this@MainActivity)) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATIONS)
                }
                thread { Adhan.scheduleNext(this@MainActivity) }
            }
        }
        ramadan.addView(ui.row(getString(R.string.imsak), getString(R.string.imsak_hint), R.drawable.ic_subuh, imsak) { imsak.toggle() })
        val hijri = ui.value().apply { text = Hijri.format(this@MainActivity, LocalDate.now()) }
        ramadan.addView(ui.row(getString(R.string.hijri_date), icon = R.drawable.ic_dzuhur, end = hijri) { pickHijriOffset(hijri) })
        // The fasting record lives in the app (its days and dates need the whole screen); open it there.
        debt = ui.value()
        ramadan.addView(ui.row(getString(R.string.puasa_title), icon = R.drawable.ic_maghrib, end = debt) {
            startActivity(Intent(this, AppActivity::class.java).putExtra("puasa", true))
        })
        page.addView(ui.footer(getString(R.string.hijri_hint)))

        // The translation of the Quran and of the meanings in the prayer guide and dzikir: with the app's language, or always one.
        val translation = ui.section(page, R.string.translation_section)
        val choices = listOf(R.string.translation_follow, R.string.translation_id, R.string.translation_en)
        val shown = listOf(R.string.translation_follow_short, R.string.translation_id_short, R.string.translation_en_short)
        val chosen = ui.value().apply { text = getString(shown[Quran.setting(this@MainActivity).ordinal]) }
        translation.addView(ui.row(getString(R.string.translation_title), end = chosen) {
            AlertDialog.Builder(this).setTitle(R.string.translation_title)
                .setSingleChoiceItems(choices.map { getString(it) }.toTypedArray(), Quran.setting(this).ordinal) { d, i ->
                    Quran.setSetting(this, Quran.Tr.entries[i])
                    chosen.text = getString(shown[i])
                    d.dismiss()
                    thread { QuranWidget.render(this) }
                }.show()
        })
        page.addView(ui.footer(getString(R.string.translation_hint)))

        // Without OpenGL ES 3 there is nothing to choose.
        if (hasSolar(this)) {
            val learn = ui.section(page, R.string.learn_title)
            val views = listOf(R.string.iqro_view_auto, R.string.iqro_view_solar, R.string.iqro_view_simple).map(::getString)
            val view = ui.value().apply { text = views[IqroView.get(this@MainActivity).ordinal] }
            learn.addView(ui.row(getString(R.string.iqro_view), end = view) {
                AlertDialog.Builder(this).setTitle(R.string.iqro_view)
                    .setSingleChoiceItems(views.toTypedArray(), IqroView.get(this).ordinal) { d, i ->
                        IqroView.set(this, IqroView.entries[i])
                        view.text = views[i]
                        d.dismiss()
                    }.show()
            })
            page.addView(ui.footer(getString(R.string.iqro_view_hint)))
        }

        val quranAudio = ui.section(page, R.string.murottal_reciter_section)
        val reciterLabel = ui.value().apply { text = Audio.reciter(this@MainActivity).displayName }
        quranAudio.addView(ui.row(getString(R.string.murottal_set_reciter), end = reciterLabel) {
            val names = Reciter.entries.map { it.displayName }.toTypedArray()
            AlertDialog.Builder(this).setTitle(R.string.murottal_set_reciter)
                .setSingleChoiceItems(names, Audio.reciter(this).ordinal) { d, i ->
                    val r = Reciter.entries[i]
                    Audio.setReciter(this, r)
                    MurottalService.instance?.reciterChanged()
                    reciterLabel.text = r.displayName
                    d.dismiss()
                }.show()
        })

        val about = ui.section(page, R.string.about_section)
        about.addView(ui.row(getString(R.string.privacy_policy), end = ui.value()) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
        })
    }

    override fun onResume() {
        super.onResume()
        debt.text = Puasa.load(this).balance.remaining.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.puasa_days, it, it) }.orEmpty()
        exactAlarm.visibility = visibleIf(Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager::class.java).canScheduleExactAlarms())
        applyMode()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode != NOTIFICATIONS) applyMode()
    }

    private companion object {
        const val NOTIFICATIONS = 3
        const val PRIVACY_URL = "https://kitsuneeesan.github.io/ruju/privacy.html"
    }

    private fun visibleIf(on: Boolean) = if (on) View.VISIBLE else View.GONE

    private fun setStatus(text: String) {
        status.text = text
        status.visibility = visibleIf(text.isNotEmpty())
    }

    /** Auto: detect the location (asking for permission first). Manual: pick a province and city. */
    private fun applyMode() {
        val on = auto.isChecked
        manual.forEach { it.visibility = visibleIf(!on) }
        background.visibility = visibleIf(on && Shalat.hasLocation(this) && !Shalat.hasLocation(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        if (!on) {
            refresh()
            return
        }
        if (!Shalat.hasLocation(this)) {
            refresh(getString(R.string.need_location))
            return requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }
        setStatus(getString(R.string.detecting))
        thread {
            val found = runCatching { Shalat.autoLocate(this) }.getOrDefault(false)
            refresh(if (found) "" else getString(R.string.not_detected))
        }
    }

    /** The Hijri date shifted by -1/0/+1 days, for communities that start a month a day apart. */
    private fun pickHijriOffset(label: TextView) {
        val today = LocalDate.now()
        val options = listOf(-1 to R.string.hijri_option_earlier, 0 to R.string.hijri_option_default, 1 to R.string.hijri_option_later)
        val shown = options.map { (days, template) ->
            val h = Hijri.date(today, days)
            getString(template, "${h.get(ChronoField.DAY_OF_MONTH)} ${resources.getStringArray(R.array.hijri_months)[h.get(ChronoField.MONTH_OF_YEAR) - 1]}")
        }
        AlertDialog.Builder(this).setTitle(R.string.hijri_date)
            .setSingleChoiceItems(shown.toTypedArray(), Hijri.offset(this) + 1) { dialog, i ->
                dialog.dismiss()
                Hijri.setOffset(this, i - 1)
                label.text = Hijri.format(this, today)
                // The fasting record's reminders follow the Ramadan dates (a record already kept doesn't move).
                thread { BaseWidget.render(this); Adhan.scheduleNext(this); PuasaReminder.scheduleNext(this) }
            }.show()
    }

    /** Manual location: a province, then one of its regencies/cities; saved once both are picked. */
    private fun pickProvince() = pick(R.string.province, { Shalat.provinces() }, Shalat.location(this).first) { pickCity(it) }

    private fun pickCity(provinsi: String) = pick(R.string.city, { Shalat.cities(provinsi) }, Shalat.location(this).second) {
        Shalat.saveLocation(this, provinsi, it)
        refresh()
    }

    private fun pick(title: Int, fetch: () -> List<String>, current: String, picked: (String) -> Unit) = thread {
        val items = runCatching(fetch)
        runOnUiThread {
            if (isFinishing) return@runOnUiThread
            items.onSuccess { list ->
                AlertDialog.Builder(this).setTitle(title)
                    .setSingleChoiceItems(list.toTypedArray(), list.indexOf(current)) { dialog, i -> dialog.dismiss(); picked(list[i]) }
                    .show()
            }.onFailure { setStatus(getString(R.string.list_failed, it.message)) }
        }
    }

    /** A sample widget on a picture, in the chosen opacity (like One UI's widget settings). */
    private fun opacityPreview() = FrameLayout(this).apply {
        addView(ui.picture(R.drawable.qbg_ocean))
        mockName = ui.text(getString(R.string.next), 13f, R.color.w_accent, medium = true)
        mockTime = ui.text("--:--", 30f, R.color.w_text, medium = true)
        mockIn = ui.text("", 12f, R.color.w_muted)
        mock = ui.column().apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.px(20), 0, ui.px(20), 0)
            listOf(mockName, mockTime, mockIn).forEach(::addView)
            background = ui.rounded(BaseWidget.panel(this@MainActivity), 28)
        }
        addView(mock, FrameLayout.LayoutParams(ui.px(184), ui.px(108), Gravity.CENTER))
    }

    /** Four stops, like One UI's widget opacity; the widgets re-render once the thumb is let go. */
    private fun opacitySlider() = ui.column().apply {
        setPadding(ui.px(18), ui.px(16), ui.px(18), ui.px(12))
        addView(ui.text(getString(R.string.opacity), 16f))
        addView(SeekBar(this@MainActivity).apply {
            max = BaseWidget.PANELS.size - 1
            progress = BaseWidget.panelLevel(this@MainActivity)
            tickMark = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(ui.px(6), ui.px(6))
                color = getColorStateList(R.color.ui_muted)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, level: Int, fromUser: Boolean) {
                    BaseWidget.setPanelLevel(this@MainActivity, level)
                    mock.background = ui.rounded(BaseWidget.PANELS[level], 28)
                }

                override fun onStartTrackingTouch(bar: SeekBar) {}

                override fun onStopTrackingTouch(bar: SeekBar) {
                    thread {
                        BaseWidget.render(this@MainActivity)
                        QuranWidget.render(this@MainActivity) // its Glass background uses the same level
                    }
                }
            })
        }, ui.spaced(12))
    }

    /** The next prayer, on the sample widget. */
    private fun showNext(times: List<LocalTime>) {
        val (next, minutes) = Shalat.next(times, times[0], LocalTime.now())
        val left = if (minutes >= 60) getString(R.string.countdown_hm, minutes / 60, minutes % 60) else getString(R.string.countdown_m, minutes)
        mockName.text = getString(labels[next])
        mockTime.text = "%02d:%02d".format(times[next].hour, times[next].minute)
        mockIn.text = getString(R.string.time_in, left)
    }

    /** Re-render the widgets and show the (new) location and the next prayer. */
    private fun refresh(note: String = "") = thread {
        val (p, k) = Shalat.location(this)
        val times = runCatching {
            val d = LocalDate.now()
            Shalat.times(Shalat.find(Shalat.month(this, d.year, d.monthValue), d)!!)
        }
        BaseWidget.render(this)
        Adhan.scheduleNext(this) // times depend on the location
        Reminder.scheduleNext(this)
        runOnUiThread {
            place.text = "$k, $p"
            province.text = p
            city.text = k
            val a = Shalat.abroad(this)
            abroad.forEach { it.visibility = visibleIf(a != null) }
            a?.let { method.text = it.method.label; asr.text = getString(if (it.hanafi) R.string.asr_hanafi else R.string.asr_shafi) }
            source.setText(if (a != null) R.string.source_abroad else R.string.source_indonesia)
            times.onSuccess(::showNext)
            setStatus(times.exceptionOrNull()?.let { getString(R.string.schedule_failed, it.message) } ?: note)
        }
    }
}
