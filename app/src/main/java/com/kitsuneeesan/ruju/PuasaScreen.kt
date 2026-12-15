package com.kitsuneeesan.ruju

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** What is open over the Puasa screen. */
private sealed interface Dlg {
    class Day(val date: LocalDate, val period: RamadanPeriod, val missedFirst: Boolean = false) : Dlg
    class Settle(val kind: DoneKind, val editing: Long?) : Dlg
    class Owed(val year: Int) : Dlg
    class Period(val year: Int) : Dlg
    class Delete(val run: () -> Unit) : Dlg
    class Info(val text: String) : Dlg
}

/** One line of the history: a day of Ramadan, days entered by hand, or a made-up day. */
private class Entry(val sort: Long, val key: String, val title: String, val sub: String?, val onClick: () -> Unit, val onDelete: () -> Unit)

private fun qadhaLabel(c: android.content.Context, q: Qadha?) = c.getString(when (q) {
    Qadha.YES -> R.string.puasa_h_to_make_up; Qadha.NO -> R.string.puasa_h_no_qadha; else -> R.string.puasa_h_unsure
})

private fun reasonLabel(c: android.content.Context, r: Reason?) = when (r) {
    Reason.SICK -> R.string.puasa_reason_sick; Reason.MENSTRUATION -> R.string.puasa_reason_menstruation
    Reason.TRAVEL -> R.string.puasa_reason_travel; Reason.OTHER -> R.string.puasa_reason_other; else -> null
}?.let { c.getString(it) }

private fun errorText(c: android.content.Context, e: QadhaError) = c.getString(when (e) {
    QadhaError.RAMADAN -> R.string.puasa_err_ramadan; QadhaError.EID -> R.string.puasa_err_eid; QadhaError.TASHRIQ -> R.string.puasa_err_tashriq
    QadhaError.FUTURE -> R.string.puasa_err_future; QadhaError.DUPLICATE -> R.string.puasa_err_duplicate
})

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

@Composable
private fun Choice(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SwitchRow(title: String, hint: String?, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(on, set)
    }
}

/**
 * The fasting record: today's day in Ramadan, what is left to make up (with a button for each made-up day and a way to
 * add days from earlier Ramadans), what is still undecided, the history (tap to change, hold to delete) and the
 * reminders. [startRecap] opens the recap of a Ramadan that is over. Words are neutral throughout: only what the user
 * confirms counts, and nothing here judges.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun PuasaScreen(startRecap: Boolean, onBack: () -> Unit) {
    val c = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val data = remember(version) { Puasa.load(c) }
    val offset = remember(version) { Hijri.offset(c) }
    val today = remember { LocalDate.now() }
    var recap by rememberSaveable { mutableStateOf(startRecap) }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var later by rememberSaveable { mutableStateOf(false) }
    val format = DateTimeFormatter.ofPattern("d MMM yyyy")
    val cs = MaterialTheme.colorScheme
    BackHandler { if (recap) recap = false else onBack() }
    fun changed() { version++ }
    val subuh by produceState<LocalTime?>(null) { value = withContext(Dispatchers.IO) { Shalat.day(c, today)?.let { Shalat.times(it)[0] } } }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { PuasaReminder.rescheduleAsync(c) }
    fun ensureNotifications() { if (Build.VERSION.SDK_INT >= 33 && !Adhan.canNotify(c)) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }

    val current = Puasa.currentPeriod(today, data.periods, offset)
    val balance = data.balance
    val latestYear = Hijri.lastRamadan(today, offset).first
    val pending = Puasa.pendingRecap(today, data.periods)
    var offer by remember { mutableStateOf(current != null && !Puasa.offered(c)) }

    fun periodOf(year: Int) = Puasa.effective(year, data.periods, offset)
    fun open(date: LocalDate, p: RamadanPeriod, missedFirst: Boolean = false) {
        if (Puasa.recordable(date, today, LocalTime.now(), subuh)) dlg = Dlg.Day(date, p, missedFirst)
    }

    if (recap) {
        val p = pending
        if (p == null) { recap = false } else {
            RecapPage(p, data, today, format, onBack = { recap = false }, onDay = { open(it, p) }, onDone = { Puasa.markReviewed(c, p); recap = false; changed() })
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onBack) { Text("‹") }
                    Text(stringResource(R.string.puasa_title), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
                }
            }
            // Today, in Ramadan.
            if (current != null) item {
                val rec = data.days[today.toEpochDay()]
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cs.primaryContainer)) {
                    Column(Modifier.padding(20.dp)) {
                        Text(stringResource(R.string.puasa_today_title, current.dayOf(today.toEpochDay()), current.year), style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer)
                        Text(stringResource(R.string.puasa_today_question), Modifier.padding(top = 4.dp), color = cs.onPrimaryContainer)
                        rec?.let {
                            Text(c.getString(if (it.status == FastStatus.FASTING) R.string.puasa_status_fasting else R.string.puasa_status_missed) +
                                (it.qadha?.let { q -> " · " + qadhaLabel(c, q) } ?: ""), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer)
                        }
                        if (!Puasa.recordable(today, today, LocalTime.now(), subuh)) {
                            Text(stringResource(R.string.puasa_today_before_fajr), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onPrimaryContainer)
                        } else if (rec == null && later) {
                            Text(stringResource(R.string.puasa_status_none), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer)
                            TextButton({ later = false }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.puasa_today_question)) }
                        } else {
                            Button({ Puasa.record(c, current, today.toEpochDay(), FastStatus.FASTING, null, null); changed() }, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                Text(stringResource(R.string.puasa_today_fasting))
                            }
                            FilledTonalButton({ open(today, current, missedFirst = true) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_today_missed)) }
                            if (rec == null) TextButton({ later = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_today_later)) }
                        }
                    }
                }
            }
            // What is left to make up.
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)) {
                    Column(Modifier.padding(20.dp)) {
                        Text(stringResource(R.string.puasa_balance_title), style = MaterialTheme.typography.titleMedium)
                        if (balance.total == 0) {
                            Text(stringResource(R.string.puasa_balance_empty), Modifier.padding(top = 8.dp), color = cs.onSurfaceVariant)
                        } else {
                            Text(stringResource(R.string.puasa_balance_remaining, balance.remaining), Modifier.padding(top = 8.dp), fontSize = 28.sp)
                            Text(stringResource(R.string.puasa_balance_progress, balance.paid, balance.total), color = cs.onSurfaceVariant)
                            LinearProgressIndicator({ balance.paid / balance.total.toFloat() }, Modifier.fillMaxWidth().padding(top = 12.dp), drawStopIndicator = {})
                            balance.years.forEach {
                                Text(stringResource(R.string.puasa_year_row, it.year, it.paid, it.owed), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (balance.excess > 0) Text(pluralStringResource(R.plurals.puasa_excess, balance.excess, balance.excess), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        Button({ dlg = Dlg.Settle(DoneKind.QADHA, null) }, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text(stringResource(R.string.puasa_log_qadha)) }
                        OutlinedButton({ dlg = Dlg.Owed(latestYear) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_add_owed)) }
                        TextButton({ dlg = Dlg.Settle(DoneKind.OTHER, null) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_other_way)) }
                    }
                }
            }
            // Days confirmed as not fasted but not yet decided about.
            val unsure = data.days.values.filter { it.status == FastStatus.MISSED && it.qadha == Qadha.UNSURE }.sortedBy { it.date }
            if (unsure.isNotEmpty()) item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cs.secondaryContainer)) {
                    Column(Modifier.padding(20.dp)) {
                        Text(stringResource(R.string.puasa_unsure_title, unsure.size), style = MaterialTheme.typography.titleMedium, color = cs.onSecondaryContainer)
                        Text(stringResource(R.string.puasa_unsure_hint), Modifier.padding(top = 2.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSecondaryContainer)
                        unsure.forEach { r ->
                            val date = LocalDate.ofEpochDay(r.date)
                            TextButton({ open(date, periodOf(r.year)) }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                                Text(stringResource(R.string.puasa_h_day, date.format(format), r.year, r.ramadanDay), Modifier.weight(1f), color = cs.onSecondaryContainer)
                            }
                        }
                    }
                }
            }
            // Records a corrected period left outside it: keep or delete, never decided silently.
            val orphans = Puasa.orphans(data.days.values, data.periods)
            if (orphans.isNotEmpty()) item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cs.tertiaryContainer)) {
                    Column(Modifier.padding(20.dp)) {
                        Text(stringResource(R.string.puasa_orphan_title, orphans.size), style = MaterialTheme.typography.titleMedium, color = cs.onTertiaryContainer)
                        Text(stringResource(R.string.puasa_orphan_hint), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = cs.onTertiaryContainer)
                        orphans.forEach { r ->
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.puasa_h_day, LocalDate.ofEpochDay(r.date).format(format), r.year, r.ramadanDay), Modifier.weight(1f), color = cs.onTertiaryContainer)
                                TextButton({ Puasa.keepDay(c, r); changed() }) { Text(stringResource(R.string.puasa_orphan_keep)) }
                                TextButton({ Puasa.clearDay(c, r.date); changed() }) { Text(stringResource(R.string.puasa_orphan_delete)) }
                            }
                        }
                    }
                }
            }
            // History: days of Ramadan, days entered by hand, made-up days; newest first.
            item {
                Text(stringResource(R.string.puasa_history), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.puasa_history_hint), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            val entries = buildList {
                data.days.values.forEach { r ->
                    val date = LocalDate.ofEpochDay(r.date)
                    val outside = data.periods[r.year]?.contains(r.date) == false
                    val sub = listOfNotNull(
                        c.getString(if (r.status == FastStatus.FASTING) R.string.puasa_status_fasting else R.string.puasa_status_missed),
                        r.qadha?.let { qadhaLabel(c, it) }, reasonLabel(c, r.reason), if (outside) c.getString(R.string.puasa_h_outside) else null,
                    ).joinToString(" · ")
                    add(Entry(r.date * 10 + 1, "d${r.date}", c.getString(R.string.puasa_h_day, date.format(format), r.year, r.ramadanDay), sub,
                        { open(date, periodOf(r.year)) }, { dlg = Dlg.Delete { Puasa.clearDay(c, r.date); changed() } }))
                }
                data.owed.forEach { (y, n) ->
                    add(Entry(periodOf(y).end * 10, "o$y", c.resources.getQuantityString(R.plurals.puasa_h_owed, n, y, n), null,
                        { dlg = Dlg.Owed(y) }, { dlg = Dlg.Delete { Puasa.setOwed(c, y, 0); changed() } }))
                }
                data.done.forEach { (e, k) ->
                    val date = LocalDate.ofEpochDay(e).format(format)
                    add(Entry(e * 10 + 2, "s$e", c.getString(if (k == DoneKind.QADHA) R.string.puasa_h_qadha else R.string.puasa_h_other, date), null,
                        { dlg = Dlg.Settle(k, e) }, { dlg = Dlg.Delete { Puasa.removeDone(c, e); changed() } }))
                }
            }.sortedByDescending { it.sort }
            if (entries.isEmpty()) item { Text(stringResource(R.string.puasa_history_empty), color = cs.onSurfaceVariant) }
            else items(entries, key = { it.key }) { e ->
                Column(Modifier.fillMaxWidth().combinedClickable(onClick = e.onClick, onLongClick = e.onDelete).padding(vertical = 6.dp)) {
                    Text(e.title, style = MaterialTheme.typography.bodyLarge)
                    e.sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                }
                HorizontalDivider()
            }
            // Reminders and the period.
            item {
                var daily by remember(version) { mutableStateOf(Puasa.remindDaily(c)) }
                var before by remember(version) { mutableStateOf(Puasa.remindBefore(c)) }
                val minutes = remember(version) { Puasa.remindMinutes(c) }
                Column {
                    Text(stringResource(R.string.puasa_settings_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                    SwitchRow(stringResource(R.string.puasa_remind_daily), stringResource(R.string.puasa_remind_daily_hint), daily) {
                        daily = it; Puasa.setRemindDaily(c, it); if (it) ensureNotifications()
                    }
                    if (daily) TextButton({
                        TimePickerDialog(c, { _, h, m -> Puasa.setRemindMinutes(c, h * 60 + m); changed() }, minutes / 60, minutes % 60, true).show()
                    }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.puasa_remind_time, clock(minutes))) }
                    SwitchRow(stringResource(R.string.puasa_remind_before), stringResource(R.string.puasa_remind_before_hint), before) {
                        before = it; Puasa.setRemindBefore(c, it); if (it) ensureNotifications()
                    }
                    Text(stringResource(R.string.puasa_remind_none), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    val forPeriod = current?.year ?: data.periods.keys.maxOrNull() ?: latestYear
                    OutlinedButton({ dlg = Dlg.Period(forPeriod) }, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text(stringResource(R.string.puasa_period_correct)) }
                }
            }
        }
    }

    // Dialogs.
    when (val d = dlg) {
        is Dlg.Day -> DayDialog(d, data.days[d.date.toEpochDay()], format,
            onSave = { s, q, r -> Puasa.record(c, d.period, d.date.toEpochDay(), s, q, r); dlg = null; changed() },
            onClear = data.days[d.date.toEpochDay()]?.let { { Puasa.clearDay(c, d.date.toEpochDay()); dlg = null; changed() } },
            onDismiss = { dlg = null })
        is Dlg.Settle -> SettleDialog(d, today, data.periods, offset, data.done.keys, d.editing?.let { data.done[it] },
            onSave = { date, kind ->
                if (d.editing != null && d.editing != date.toEpochDay()) Puasa.removeDone(c, d.editing)
                Puasa.setDone(c, date.toEpochDay(), kind); dlg = null; changed()
            }, onDismiss = { dlg = null })
        is Dlg.Owed -> OwedDialog(d.year, latestYear, data.owed,
            onSave = { y, n -> Puasa.setOwed(c, y, n); dlg = null; changed() }, onDismiss = { dlg = null })
        is Dlg.Period -> PeriodDialog(periodOf(d.year), format,
            onSave = { p ->
                Puasa.setPeriod(c, p); dlg = null; changed()
                val left = Puasa.orphans(Puasa.load(c).days.values, mapOf(p.year to p)).size
                if (left > 0) dlg = Dlg.Info(c.resources.getQuantityString(R.plurals.puasa_orphan_info, left, left))
            }, onDismiss = { dlg = null })
        is Dlg.Delete -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(stringResource(R.string.puasa_delete_title)) },
            confirmButton = { TextButton({ d.run(); dlg = null }) { Text(stringResource(R.string.puasa_delete)) } },
            dismissButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_cancel)) } },
        )
        is Dlg.Info -> AlertDialog(
            onDismissRequest = { dlg = null },
            text = { Text(d.text) },
            confirmButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_ok)) } },
        )
        null -> {}
    }
    // Ramadan has begun: the daily reminder is offered once.
    if (offer) AlertDialog(
        onDismissRequest = { offer = false; Puasa.setOffered(c) },
        title = { Text(stringResource(R.string.puasa_offer_title)) },
        text = { Text(stringResource(R.string.puasa_offer_text)) },
        confirmButton = {
            TextButton({
                offer = false; Puasa.setOffered(c); Puasa.setRemindDaily(c, true); ensureNotifications(); changed()
            }) { Text(stringResource(R.string.puasa_offer_yes, clock(Puasa.DEFAULT_REMIND_MINUTES))) }
        },
        dismissButton = { TextButton({ offer = false; Puasa.setOffered(c) }) { Text(stringResource(R.string.puasa_offer_no)) } },
    )
}

/** The status picker for one day of Ramadan, for screens other than this one (the Imsakiyah table); [onDone] after it closes. */
@Composable
internal fun DayRecordDialog(date: LocalDate, period: RamadanPeriod, existing: DayRec?, onDone: () -> Unit) {
    val c = LocalContext.current
    DayDialog(Dlg.Day(date, period), existing, DateTimeFormatter.ofPattern("d MMM yyyy"),
        onSave = { s, q, r -> Puasa.record(c, period, date.toEpochDay(), s, q, r); onDone() },
        onClear = existing?.let { { Puasa.clearDay(c, date.toEpochDay()); onDone() } },
        onDismiss = onDone)
}

/** A day of Ramadan: fasting or not; if not, whether it needs making up, and a reason if wanted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayDialog(d: Dlg.Day, existing: DayRec?, format: DateTimeFormatter, onSave: (FastStatus, Qadha?, Reason?) -> Unit, onClear: (() -> Unit)?, onDismiss: () -> Unit) {
    var status by remember { mutableStateOf(existing?.status ?: if (d.missedFirst) FastStatus.MISSED else null) }
    var qadha by remember { mutableStateOf(existing?.qadha) }
    var reason by remember { mutableStateOf(existing?.reason ?: Reason.NONE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.puasa_day_label, d.period.dayOf(d.date.toEpochDay()), d.date.format(format))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Choice(status == FastStatus.FASTING, stringResource(R.string.puasa_status_fasting)) { status = FastStatus.FASTING; qadha = null }
                Choice(status == FastStatus.MISSED, stringResource(R.string.puasa_status_missed)) { status = FastStatus.MISSED }
                if (status == FastStatus.MISSED) {
                    Text(stringResource(R.string.puasa_qadha_question), Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
                    Choice(qadha == Qadha.YES, stringResource(R.string.puasa_qadha_yes)) { qadha = Qadha.YES }
                    Choice(qadha == Qadha.NO, stringResource(R.string.puasa_qadha_no)) { qadha = Qadha.NO }
                    Choice(qadha == Qadha.UNSURE, stringResource(R.string.puasa_qadha_unsure)) { qadha = Qadha.UNSURE }
                    Text(stringResource(R.string.puasa_reason), Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Reason.SICK to R.string.puasa_reason_sick, Reason.MENSTRUATION to R.string.puasa_reason_menstruation, Reason.TRAVEL to R.string.puasa_reason_travel,
                            Reason.OTHER to R.string.puasa_reason_other, Reason.NONE to R.string.puasa_reason_none,
                        ).forEach { (r, label) -> FilterChip(reason == r, { reason = r }, label = { Text(stringResource(label)) }) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(status!!, qadha.takeIf { status == FastStatus.MISSED }, reason.takeIf { status == FastStatus.MISSED }) }, enabled = status == FastStatus.FASTING || (status == FastStatus.MISSED && qadha != null)) {
                Text(stringResource(R.string.puasa_save))
            }
        },
        dismissButton = {
            Row {
                onClear?.let { TextButton(it) { Text(stringResource(R.string.puasa_clear_day)) } }
                TextButton(onDismiss) { Text(stringResource(R.string.puasa_cancel)) }
            }
        },
    )
}

/** A made-up day (a qadha fast, or settled another way) on a date that is checked (see [Puasa.validQadhaDate]) before it is kept. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettleDialog(d: Dlg.Settle, today: LocalDate, saved: Map<Int, RamadanPeriod>, offset: Int, done: Set<Long>, existing: DoneKind?, onSave: (LocalDate, DoneKind) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContext.current
    val start = (d.editing?.let(LocalDate::ofEpochDay) ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = start)
    var kind by remember { mutableStateOf(existing ?: d.kind) }
    var error by remember { mutableStateOf<QadhaError?>(null) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                val ms = state.selectedDateMillis ?: return@TextButton
                val date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                val err = Puasa.validQadhaDate(date, today, saved, offset, done, d.editing)
                if (err == null) onSave(date, kind) else error = err
            }) { Text(stringResource(R.string.puasa_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.puasa_cancel)) } },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(kind == DoneKind.QADHA, { kind = DoneKind.QADHA }, label = { Text(stringResource(R.string.puasa_settle_qadha)) })
                FilterChip(kind == DoneKind.OTHER, { kind = DoneKind.OTHER }, label = { Text(stringResource(R.string.puasa_settle_other)) })
            }
            if (kind == DoneKind.OTHER) Text(stringResource(R.string.puasa_other_note), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodySmall)
            error?.let { Text(errorText(c, it), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            DatePicker(state, title = null, showModeToggle = false)
        }
    }
}

/** Days owed from an earlier Ramadan, by Hijri year; saving a year again replaces what was entered for it. */
@Composable
private fun OwedDialog(year0: Int, latest: Int, existing: Map<Int, Int>, onSave: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var year by remember { mutableIntStateOf(year0) }
    var text by remember(year) { mutableStateOf(existing[year]?.toString().orEmpty()) }
    val days = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.puasa_owed_title)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ year-- }, enabled = year > latest - 40) { Text("−") }
                    Text(stringResource(R.string.puasa_owed_year, year), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    OutlinedButton({ year++ }, enabled = year < latest) { Text("+") }
                }
                OutlinedTextField(text, { text = it.filter(Char::isDigit).take(2) }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
                    label = { Text(stringResource(R.string.puasa_owed_days)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text(stringResource(R.string.puasa_owed_hint), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ onSave(year, days!!) }, enabled = days != null && days in 1..30) { Text(stringResource(R.string.puasa_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.puasa_cancel)) } },
    )
}

/** Correct one Ramadan: a day earlier or later, 29 or 30 days. It changes nothing else, and no record moves. */
@Composable
private fun PeriodDialog(p: RamadanPeriod, format: DateTimeFormatter, onSave: (RamadanPeriod) -> Unit, onDismiss: () -> Unit) {
    var start by remember { mutableLongStateOf(p.start) }
    var length by remember { mutableIntStateOf(p.length) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.puasa_period_title, p.year)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ start-- }) { Text("−") }
                    Text(stringResource(R.string.puasa_period_start, LocalDate.ofEpochDay(start).format(format)), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    OutlinedButton({ start++ }) { Text("+") }
                }
                Text(stringResource(R.string.puasa_period_length), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                Choice(length == 29, stringResource(R.string.puasa_period_days, 29)) { length = 29 }
                Choice(length == 30, stringResource(R.string.puasa_period_days, 30)) { length = 30 }
                Text(stringResource(R.string.puasa_period_hint), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ onSave(p.copy(start = start, length = length)) }) { Text(stringResource(R.string.puasa_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.puasa_cancel)) } },
    )
}

/**
 * After Ramadan: what was recorded, by kind, and the days still to go through (not decided, not recorded). The balance
 * has counted from the days as they were recorded, so this is for reviewing and correcting, not a gate.
 */
@Composable
private fun RecapPage(p: RamadanPeriod, data: Puasa.Data, today: LocalDate, format: DateTimeFormatter, onBack: () -> Unit, onDay: (LocalDate) -> Unit, onDone: () -> Unit) {
    val r = Puasa.recap(p, data.days.values)
    val cs = MaterialTheme.colorScheme
    val toDo = (p.start..p.end).filter { e ->
        val rec = data.days[e]
        e <= today.toEpochDay() && (rec == null || rec.qadha == Qadha.UNSURE)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack) { Text("‹") }
                Text(stringResource(R.string.puasa_recap_title, p.year), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
            }
            Text(stringResource(R.string.puasa_recap_hint), Modifier.padding(top = 12.dp), color = cs.onSurfaceVariant)
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        R.string.puasa_recap_fasting to r.fasting, R.string.puasa_recap_yes to r.yes, R.string.puasa_recap_no to r.no,
                        R.string.puasa_recap_unsure to r.unsure, R.string.puasa_recap_unrecorded to r.unrecorded,
                    ).forEach { (label, n) ->
                        Row { Text(stringResource(label), Modifier.weight(1f)); Text(pluralStringResource(R.plurals.puasa_days, n, n)) }
                    }
                }
            }
        }
        if (toDo.isNotEmpty()) {
            item { Text(stringResource(R.string.puasa_recap_to_do), style = MaterialTheme.typography.titleMedium) }
            items(toDo, key = { it }) { e ->
                val date = LocalDate.ofEpochDay(e)
                val rec = data.days[e]
                Column(Modifier.fillMaxWidth().clickable { onDay(date) }.padding(vertical = 6.dp)) {
                    Text(stringResource(R.string.puasa_h_day, date.format(format), p.year, p.dayOf(e)), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(if (rec == null) R.string.puasa_status_none else R.string.puasa_h_unsure), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
        item { Button(onDone, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.puasa_recap_done)) } }
    }
}
