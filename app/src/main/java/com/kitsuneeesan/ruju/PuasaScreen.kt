package com.kitsuneeesan.ruju

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale

/** What is open over the Puasa screen. */
private sealed interface Dlg {
    class Day(val date: LocalDate, val period: RamadanPeriod, val missedFirst: Boolean = false) : Dlg
    class Settle(val kind: DoneKind, val editing: Long?, val initialDate: LocalDate? = null) : Dlg
    class DoneDetail(val date: LocalDate, val kind: DoneKind) : Dlg
    class SunnahDoneDetail(val date: LocalDate) : Dlg
    class PastConfirm(val date: LocalDate) : Dlg
    class Plan(val date: LocalDate, val kind: PlanKind) : Dlg
    class PickFuturePlan(val date: LocalDate) : Dlg
    class TodayPick(val date: LocalDate) : Dlg
    class Owed(val year: Int) : Dlg
    class Period(val year: Int) : Dlg
    data object Settings : Dlg
    data object History : Dlg
    class Delete(val run: () -> Unit) : Dlg
    class Info(val text: String) : Dlg
}

/** One line of the full history (in Settings -> View full history). */
private class Entry(
    val sort: Long,
    val key: String,
    val dot: Color,
    val title: String,
    val sub: String?,
    val onClick: () -> Unit,
    val onDelete: () -> Unit,
)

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

private fun hijriMonthSpan(c: android.content.Context, month: YearMonth, offset: Int): String {
    val names = c.resources.getStringArray(R.array.hijri_months)
    val h1 = Hijri.date(month.atDay(1), offset)
    val h2 = Hijri.date(month.atEndOfMonth(), offset)
    val m1 = names[h1.get(ChronoField.MONTH_OF_YEAR) - 1]
    val y1 = h1.get(ChronoField.YEAR)
    val m2 = names[h2.get(ChronoField.MONTH_OF_YEAR) - 1]
    val y2 = h2.get(ChronoField.YEAR)
    return when {
        m1 == m2 -> "$m1 $y1 H"
        y1 == y2 -> "$m1 – $m2 $y1 H"
        else -> "$m1 $y1 – $m2 $y2 H"
    }
}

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
 * Simple target-and-calendar fasting screen:
 * - Adaptive top card (Ramadan check-in, onboarding debt stepper, or remaining debt + scheduled dates list).
 * - Interactive calendar with an explicit "Edit schedule" mode to avoid accidental taps, capping Qadha plans
 *   to the remaining owed days (gold) while letting users schedule unlimited Sunnah fasts (celestial blue).
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun PuasaScreen(
    startRecap: Boolean,
    missedDay: Long? = null,
    onMissedDayConsumed: () -> Unit = {},
    onBack: () -> Unit,
) {
    val c = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val data = remember(version) { Puasa.load(c) }
    val offset = remember(version) { Hijri.offset(c) }
    val today = remember { LocalDate.now() }
    var visibleMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var recap by rememberSaveable { mutableStateOf(startRecap) }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var later by rememberSaveable { mutableStateOf(false) }
    var editingDebt by rememberSaveable { mutableStateOf(false) }
    var draftOwed by rememberSaveable { mutableIntStateOf(0) }
    var editSchedule by rememberSaveable { mutableStateOf(false) }
    var brushKind by rememberSaveable { mutableStateOf(PlanKind.QADHA) }
    var calFeedback by remember { mutableStateOf<String?>(null) }
    val format = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }
    val shortDate = remember { DateTimeFormatter.ofPattern("d MMM") }
    val cs = MaterialTheme.colorScheme
    BackHandler {
        when {
            recap -> recap = false
            editSchedule -> { editSchedule = false; calFeedback = null }
            else -> onBack()
        }
    }
    fun changed() { version++ }
    val subuh by produceState<LocalTime?>(null) { value = withContext(Dispatchers.IO) { Shalat.day(c, today)?.let { Shalat.times(it)[0] } } }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { PuasaReminder.rescheduleAsync(c) }
    fun ensureNotifications() { if (Build.VERSION.SDK_INT >= 33 && !Adhan.canNotify(c)) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }

    val current = Puasa.currentPeriod(today, data.periods, offset)
    val balance = data.balance
    val latestYear = Hijri.lastRamadan(today, offset).first
    val pending = Puasa.pendingRecap(today, data.periods)
    var offer by remember { mutableStateOf(current != null && !Puasa.offered(c)) }

    val activePlans = remember(data) {
        data.plans.entries
            .filter { (e, _) -> e !in data.done && e !in data.sunnahDone }
            .sortedBy { it.key }
            .map { (e, k) -> LocalDate.ofEpochDay(e) to k }
    }
    val qadhaPlannedCount = remember(activePlans) { activePlans.count { it.second == PlanKind.QADHA } }
    val canAddMoreQadha = balance.remaining > 0 && qadhaPlannedCount < balance.remaining

    fun enterEditSchedule(preferredKind: PlanKind = if (canAddMoreQadha) PlanKind.QADHA else PlanKind.SUNNAH) {
        brushKind = if (preferredKind == PlanKind.QADHA && !canAddMoreQadha) PlanKind.SUNNAH else preferredKind
        editSchedule = true
        calFeedback = null
    }

    fun periodOf(year: Int) = Puasa.effective(year, data.periods, offset)
    fun openRamadanDay(date: LocalDate, p: RamadanPeriod, missedFirst: Boolean = false) {
        if (Puasa.recordable(date, today, LocalTime.now(), subuh)) dlg = Dlg.Day(date, p, missedFirst)
    }

    LaunchedEffect(missedDay) {
        val epoch = missedDay ?: return@LaunchedEffect
        val date = LocalDate.ofEpochDay(epoch)
        val p = Puasa.currentPeriod(date, data.periods, offset) ?: periodOf(Puasa.hijriYear(date, offset))
        visibleMonth = YearMonth.from(date)
        recap = false
        if (p.contains(epoch)) dlg = Dlg.Day(date, p, missedFirst = true)
        onMissedDayConsumed()
    }

    if (recap) {
        val p = pending
        if (p == null) { recap = false } else {
            RecapPage(p, data, today, format, onBack = { recap = false }, onDay = { openRamadanDay(it, p) }, onDone = { Puasa.markReviewed(c, p); recap = false; changed() })
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), onBack)
                    Text(stringResource(R.string.puasa_title), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    HeaderIcon(R.drawable.ic_settings, stringResource(R.string.puasa_settings_title), { dlg = Dlg.Settings })
                }
            }

            // Card 1: Adaptive hero card (Ramadan today / Onboarding stepper / Progress + scheduled list).
            item {
                when {
                    current != null -> RamadanTodayCard(
                        period = current,
                        today = today,
                        rec = data.days[today.toEpochDay()],
                        canRecord = Puasa.recordable(today, today, LocalTime.now(), subuh),
                        later = later,
                        remainingDebt = balance.remaining,
                        onFasted = { Puasa.record(c, current, today.toEpochDay(), FastStatus.FASTING, null, null); changed() },
                        onMissed = { openRamadanDay(today, current, missedFirst = true) },
                        onLater = { later = true },
                        onReopenQuestion = { later = false },
                        onEditDebt = {
                            draftOwed = (data.owed[latestYear] ?: balance.remaining).coerceIn(0, 30)
                            editingDebt = true
                        },
                    )
                    editingDebt || balance.total == 0 -> DebtSetupCard(
                        draftDays = draftOwed,
                        editing = editingDebt,
                        onDraftChange = { draftOwed = it.coerceIn(0, 30) },
                        onSave = {
                            val wasEditing = editingDebt
                            val newDays = draftOwed
                            Puasa.setOwed(c, latestYear, newDays)
                            editingDebt = false
                            draftOwed = 0
                            changed()
                            if (!wasEditing && newDays > 0) {
                                brushKind = PlanKind.QADHA
                                editSchedule = true
                                calFeedback = null
                            }
                        },
                        onCancel = if (editingDebt) ({ editingDebt = false }) else null,
                    )
                    else -> DebtProgressCard(
                        balance = balance,
                        plannedDates = activePlans,
                        qadhaPlannedCount = qadhaPlannedCount,
                        today = today,
                        editMode = editSchedule,
                        onEditDebt = {
                            draftOwed = (data.owed[latestYear] ?: balance.remaining).coerceIn(0, 30)
                            editingDebt = true
                        },
                        onStartScheduling = { enterEditSchedule(PlanKind.QADHA) },
                        onTapPlan = { date, kind ->
                            visibleMonth = YearMonth.from(date)
                            if (!date.isAfter(today)) dlg = Dlg.Plan(date, kind)
                        },
                        onRemovePlan = { date ->
                            Puasa.removePlan(c, date.toEpochDay())
                            calFeedback = c.getString(R.string.puasa_toast_unplanned, date.format(shortDate))
                            changed()
                        },
                    )
                }
            }

            // Card 2: Single unified interactive calendar with explicit Edit Schedule mode.
            item {
                val ramadanFocusYear = current?.year ?: latestYear
                val ramadanFocusMonth = YearMonth.from(LocalDate.ofEpochDay(periodOf(ramadanFocusYear).start))
                val nextRamadanStart = Puasa.nextStart(today, data.periods, offset)
                val nextRamadanYear = Puasa.hijriYear(nextRamadanStart, offset)
                PuasaCalendarCard(
                    month = visibleMonth,
                    today = today,
                    data = data,
                    offset = offset,
                    periodOf = ::periodOf,
                    ramadanFocusYear = ramadanFocusYear,
                    ramadanFocusMonth = ramadanFocusMonth,
                    nextRamadanYear = nextRamadanYear.takeIf { it != ramadanFocusYear },
                    nextRamadanMonth = YearMonth.from(nextRamadanStart),
                    editMode = editSchedule,
                    brushKind = brushKind,
                    qadhaPlannedCount = qadhaPlannedCount,
                    remainingDebt = balance.remaining,
                    showPlansStrip = (current != null || editingDebt || balance.total == 0) && activePlans.isNotEmpty(),
                    activePlans = activePlans,
                    feedback = calFeedback,
                    onToggleEditMode = {
                        if (editSchedule) {
                            editSchedule = false
                            calFeedback = null
                        } else {
                            enterEditSchedule()
                        }
                    },
                    onBrushChange = { brushKind = it; calFeedback = null },
                    onMonthChange = { visibleMonth = it; calFeedback = null },
                    onTapPlanChip = { date, kind ->
                        visibleMonth = YearMonth.from(date)
                        if (!date.isAfter(today)) dlg = Dlg.Plan(date, kind)
                    },
                    onRemovePlanChip = { date ->
                        Puasa.removePlan(c, date.toEpochDay())
                        calFeedback = c.getString(R.string.puasa_toast_unplanned, date.format(shortDate))
                        changed()
                    },
                    onTapDate = { date, ramadanPeriod ->
                        val epoch = date.toEpochDay()
                        val existingDone = data.done[epoch]
                        val sunnahDone = epoch in data.sunnahDone
                        val planKind = data.plans[epoch]?.takeIf { existingDone == null && !sunnahDone }
                        when {
                            ramadanPeriod != null -> {
                                if (Puasa.recordable(date, today, LocalTime.now(), subuh)) {
                                    dlg = Dlg.Day(date, ramadanPeriod)
                                } else {
                                    calFeedback = if (date == today) c.getString(R.string.puasa_today_before_fajr) else c.getString(R.string.puasa_err_future)
                                }
                            }
                            existingDone != null -> dlg = Dlg.DoneDetail(date, existingDone)
                            sunnahDone -> dlg = Dlg.SunnahDoneDetail(date)
                            date.isAfter(today) -> {
                                if (editSchedule) {
                                    if (planKind != null) {
                                        Puasa.removePlan(c, epoch)
                                        calFeedback = c.getString(R.string.puasa_toast_unplanned, date.format(shortDate))
                                        changed()
                                    } else {
                                        val err = Puasa.validPlanDate(date, data.periods, offset, data.done.keys, data.sunnahDone)
                                        if (err != null) {
                                            calFeedback = errorText(c, err)
                                        } else if (brushKind == PlanKind.QADHA && !canAddMoreQadha) {
                                            brushKind = PlanKind.SUNNAH
                                            calFeedback = c.getString(R.string.puasa_qadha_limit_reached)
                                        } else {
                                            val chosen = brushKind
                                            Puasa.addPlan(c, epoch, chosen)
                                            ensureNotifications()
                                            calFeedback = c.getString(
                                                if (chosen == PlanKind.QADHA) R.string.puasa_toast_planned_qadha else R.string.puasa_toast_planned_sunnah,
                                                date.format(shortDate),
                                            )
                                            if (chosen == PlanKind.QADHA && qadhaPlannedCount + 1 >= balance.remaining) {
                                                brushKind = PlanKind.SUNNAH
                                            }
                                            changed()
                                        }
                                    }
                                } else {
                                    if (planKind != null) {
                                        dlg = Dlg.Plan(date, planKind)
                                    } else {
                                        val err = Puasa.validPlanDate(date, data.periods, offset, data.done.keys, data.sunnahDone)
                                        if (err == null) dlg = Dlg.PickFuturePlan(date)
                                        else calFeedback = errorText(c, err)
                                    }
                                }
                            }
                            planKind != null -> dlg = Dlg.Plan(date, planKind)
                            date == today -> {
                                val err = Puasa.validPlanDate(date, data.periods, offset, data.done.keys, data.sunnahDone)
                                if (err == null) dlg = Dlg.TodayPick(date)
                                else calFeedback = errorText(c, err)
                            }
                            else -> {
                                val err = Puasa.validQadhaDate(date, today, data.periods, offset, data.done.keys)
                                if (err == null) dlg = Dlg.PastConfirm(date)
                                else calFeedback = errorText(c, err)
                            }
                        }
                    },
                )
            }

            // Conditional gentle reminders only if unresolved records exist.
            val unsure = data.days.values.filter { it.status == FastStatus.MISSED && it.qadha == Qadha.UNSURE }.sortedBy { it.date }
            if (unsure.isNotEmpty()) item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .flat(cs.secondaryContainer.copy(alpha = 0.42f), cs.secondary.copy(alpha = 0.28f), 18.dp)
                        .padding(16.dp),
                ) {
                    Text(stringResource(R.string.puasa_unsure_title, unsure.size), style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Text(stringResource(R.string.puasa_unsure_hint), Modifier.padding(top = 2.dp, bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    unsure.forEach { r ->
                        val date = LocalDate.ofEpochDay(r.date)
                        TextButton({ openRamadanDay(date, periodOf(r.year)) }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                            Text(stringResource(R.string.puasa_h_day, date.format(format), r.year, r.ramadanDay), Modifier.weight(1f), color = cs.secondary)
                        }
                    }
                }
            }

            val orphans = Puasa.orphans(data.days.values, data.periods)
            if (orphans.isNotEmpty()) item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .flat(cs.tertiaryContainer.copy(alpha = 0.42f), cs.tertiary.copy(alpha = 0.28f), 18.dp)
                        .padding(16.dp),
                ) {
                    Text(stringResource(R.string.puasa_orphan_title, orphans.size), style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    Text(stringResource(R.string.puasa_orphan_hint), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    orphans.forEach { r ->
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.puasa_h_day, LocalDate.ofEpochDay(r.date).format(format), r.year, r.ramadanDay), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton({ Puasa.keepDay(c, r); changed() }) { Text(stringResource(R.string.puasa_orphan_keep)) }
                            TextButton({ Puasa.clearDay(c, r.date); changed() }) { Text(stringResource(R.string.puasa_orphan_delete)) }
                        }
                    }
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
            },
            onDelete = d.editing?.let { e -> { Puasa.removeDone(c, e); dlg = null; changed() } },
            onDismiss = { dlg = null })
        is Dlg.DoneDetail -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.date.format(format)) },
            text = {
                Text(
                    if (d.kind == DoneKind.QADHA) stringResource(R.string.puasa_done_info)
                    else stringResource(R.string.puasa_h_other, d.date.format(format)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            },
            confirmButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_ok)) } },
            dismissButton = {
                TextButton({ Puasa.removeDone(c, d.date.toEpochDay()); dlg = null; changed() }) {
                    Text(stringResource(R.string.puasa_done_undo), color = cs.error)
                }
            },
        )
        is Dlg.SunnahDoneDetail -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.date.format(format)) },
            text = { Text(stringResource(R.string.puasa_sunnah_done_info), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) },
            confirmButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_ok)) } },
            dismissButton = {
                TextButton({ Puasa.removeSunnahDone(c, d.date.toEpochDay()); dlg = null; changed() }) {
                    Text(stringResource(R.string.puasa_done_undo), color = cs.error)
                }
            },
        )
        is Dlg.PastConfirm -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.date.format(format)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.puasa_past_done_prompt), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    if (balance.remaining > 0) {
                        Button({
                            Puasa.setDone(c, d.date.toEpochDay(), DoneKind.QADHA)
                            dlg = null
                            changed()
                        }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_past_done_btn)) }
                    }
                    FilledTonalButton({
                        Puasa.setSunnahDone(c, d.date.toEpochDay())
                        dlg = null
                        changed()
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_past_sunnah_btn)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_cancel)) } },
        )
        is Dlg.PickFuturePlan -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.date.format(format)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.puasa_plan_pick_title), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    if (canAddMoreQadha) {
                        Button({
                            Puasa.addPlan(c, d.date.toEpochDay(), PlanKind.QADHA)
                            ensureNotifications()
                            calFeedback = c.getString(R.string.puasa_toast_planned_qadha, d.date.format(shortDate))
                            dlg = null
                            changed()
                        }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_plan_pick_qadha)) }
                    }
                    FilledTonalButton({
                        Puasa.addPlan(c, d.date.toEpochDay(), PlanKind.SUNNAH)
                        ensureNotifications()
                        calFeedback = c.getString(R.string.puasa_toast_planned_sunnah, d.date.format(shortDate))
                        dlg = null
                        changed()
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_plan_pick_sunnah)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_cancel)) } },
        )
        is Dlg.Plan -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = {
                val kindTag = stringResource(if (d.kind == PlanKind.QADHA) R.string.puasa_kind_qadha else R.string.puasa_kind_sunnah)
                Text("${d.date.format(format)} · $kindTag")
            },
            text = {
                val canConfirm = !d.date.isAfter(today)
                val hintRes = when {
                    d.kind == PlanKind.SUNNAH && canConfirm -> R.string.puasa_plan_sunnah_past_hint
                    d.kind == PlanKind.SUNNAH -> R.string.puasa_plan_sunnah_future_hint
                    canConfirm -> R.string.puasa_plan_past_hint
                    else -> R.string.puasa_plan_future_hint
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(hintRes), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    if (canConfirm) {
                        Button({
                            val err = Puasa.validQadhaDate(d.date, today, data.periods, offset, data.done.keys)
                            if (err == null) {
                                if (d.kind == PlanKind.SUNNAH) Puasa.setSunnahDone(c, d.date.toEpochDay())
                                else Puasa.setDone(c, d.date.toEpochDay(), DoneKind.QADHA)
                                dlg = null
                                changed()
                            } else {
                                dlg = Dlg.Info(errorText(c, err))
                            }
                        }, Modifier.fillMaxWidth()) {
                            Text(stringResource(if (d.kind == PlanKind.SUNNAH) R.string.puasa_plan_mark_done_sunnah else R.string.puasa_plan_mark_done))
                        }
                    }
                    TextButton({
                        Puasa.removePlan(c, d.date.toEpochDay())
                        calFeedback = c.getString(R.string.puasa_toast_unplanned, d.date.format(shortDate))
                        dlg = null
                        changed()
                    }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.puasa_plan_remove), color = cs.error)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_cancel)) } },
        )
        is Dlg.TodayPick -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.date.format(format)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (balance.remaining > 0) {
                        Button({
                            Puasa.setDone(c, d.date.toEpochDay(), DoneKind.QADHA)
                            dlg = null
                            changed()
                        }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_today_done_action)) }
                        if (canAddMoreQadha) {
                            FilledTonalButton({
                                Puasa.addPlan(c, d.date.toEpochDay(), PlanKind.QADHA)
                                ensureNotifications()
                                calFeedback = c.getString(R.string.puasa_toast_planned_qadha, d.date.format(shortDate))
                                dlg = null
                                changed()
                            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_today_plan_action)) }
                        }
                    }
                    FilledTonalButton({
                        Puasa.setSunnahDone(c, d.date.toEpochDay())
                        dlg = null
                        changed()
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_today_sunnah_done)) }
                    OutlinedButton({
                        Puasa.addPlan(c, d.date.toEpochDay(), PlanKind.SUNNAH)
                        ensureNotifications()
                        calFeedback = c.getString(R.string.puasa_toast_planned_sunnah, d.date.format(shortDate))
                        dlg = null
                        changed()
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.puasa_plan_pick_sunnah)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ dlg = null }) { Text(stringResource(R.string.puasa_cancel)) } },
        )
        is Dlg.Owed -> OwedDialog(d.year, latestYear, data.owed,
            onSave = { y, n -> Puasa.setOwed(c, y, n); dlg = null; changed() }, onDismiss = { dlg = null })
        is Dlg.Period -> PeriodDialog(periodOf(d.year), format,
            onSave = { p ->
                Puasa.setPeriod(c, p); dlg = null; changed()
                val left = Puasa.orphans(Puasa.load(c).days.values, mapOf(p.year to p)).size
                if (left > 0) dlg = Dlg.Info(c.resources.getQuantityString(R.plurals.puasa_orphan_info, left, left))
            }, onDismiss = { dlg = null })
        Dlg.Settings -> {
            val forPeriod = current?.year ?: data.periods.keys.maxOrNull() ?: latestYear
            SettingsDialog(
                version = version,
                onChanged = ::changed,
                onEnsureNotifications = ::ensureNotifications,
                onHistory = { dlg = Dlg.History },
                onAddOwed = { dlg = Dlg.Owed(latestYear) },
                onSettleOther = { dlg = Dlg.Settle(DoneKind.OTHER, null) },
                onCorrectPeriod = { dlg = Dlg.Period(forPeriod) },
                onDismiss = { dlg = null },
            )
        }
        Dlg.History -> HistoryDialog(
            data = data,
            format = format,
            periodOf = ::periodOf,
            onEditDay = { date, year -> dlg = null; openRamadanDay(date, periodOf(year)) },
            onEditOwed = { year -> dlg = Dlg.Owed(year) },
            onEditDone = { epoch, kind -> dlg = Dlg.Settle(kind, epoch, LocalDate.ofEpochDay(epoch)) },
            onEditSunnah = { date -> dlg = Dlg.SunnahDoneDetail(date) },
            onDelete = { run -> dlg = Dlg.Delete(run) },
            onDismiss = { dlg = null },
        )
        is Dlg.Delete -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(stringResource(R.string.puasa_delete_title)) },
            confirmButton = { TextButton({ d.run(); dlg = null; changed() }) { Text(stringResource(R.string.puasa_delete)) } },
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

/** Onboarding / quick-edit debt stepper card with tactile -/+ controls and preset day chips. */
@Composable
private fun DebtSetupCard(
    draftDays: Int,
    editing: Boolean,
    onDraftChange: (Int) -> Unit,
    onSave: () -> Unit,
    onCancel: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .flat(cs.surfaceContainerHigh, cs.onSurface.copy(alpha = 0.07f), 22.dp)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Overline(stringResource(if (editing) R.string.puasa_debt_label else R.string.puasa_setup_kicker), fontSize = 11.sp)
        Text(stringResource(R.string.puasa_setup_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(stringResource(R.string.puasa_setup_hint), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            StepCircle("−", enabled = draftDays > 0) { onDraftChange(draftDays - 1) }
            Text(
                stringResource(R.string.baca_days_value, draftDays),
                Modifier.widthIn(min = 84.dp),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.secondary,
                textAlign = TextAlign.Center,
            )
            StepCircle("+", enabled = draftDays < 30) { onDraftChange(draftDays + 1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3, 5, 7, 10).forEach { n ->
                val on = draftDays == n
                Text(
                    stringResource(R.string.baca_days_value, n),
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) cs.secondary.copy(alpha = 0.20f) else cs.onSurface.copy(alpha = 0.06f))
                        .clickable { onDraftChange(n) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                    color = if (on) cs.secondary else cs.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onCancel != null) {
                OutlinedButton(onCancel, Modifier.weight(1f)) {
                    Text(stringResource(R.string.puasa_cancel), maxLines = 1)
                }
            }
            Button(onSave, Modifier.weight(1f), enabled = editing || draftDays > 0) {
                Text(stringResource(if (editing) R.string.puasa_save else R.string.puasa_setup_cta), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun StepCircle(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(cs.onSurface.copy(alpha = if (enabled) 0.08f else 0.03f))
            .border(1.dp, cs.onSurface.copy(alpha = if (enabled) 0.14f else 0.05f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 20.sp, color = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.35f))
    }
}

/** Compact progress hero card with color-coded scrollable list of scheduled Qadha (gold) & Sunnah (blue) dates. */
@Composable
private fun DebtProgressCard(
    balance: Puasa.Balance,
    plannedDates: List<Pair<LocalDate, PlanKind>>,
    qadhaPlannedCount: Int,
    today: LocalDate,
    editMode: Boolean,
    onEditDebt: () -> Unit,
    onStartScheduling: () -> Unit,
    onTapPlan: (LocalDate, PlanKind) -> Unit,
    onRemovePlan: (LocalDate) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .flat(cs.surfaceContainerHigh, cs.onSurface.copy(alpha = 0.07f), 22.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.puasa_debt_label), Modifier.weight(1f), fontSize = 11.sp)
            Text(
                stringResource(R.string.puasa_edit_debt),
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onEditDebt)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = cs.primary,
            )
        }
        if (balance.remaining == 0 && balance.total > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.puasa_debt_done_all), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = cs.tertiary)
                Text("${balance.paid}/${balance.total}", style = MaterialTheme.typography.labelLarge, color = cs.tertiary)
            }
        } else {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.puasa_debt_remaining, balance.remaining), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (balance.total > 0) {
                    Text(stringResource(R.string.puasa_balance_progress, balance.paid, balance.total), Modifier.padding(bottom = 2.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
        if (balance.total > 0) {
            LinearProgressIndicator(
                progress = { balance.paid / balance.total.toFloat() },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = if (balance.remaining == 0) cs.tertiary else cs.secondary,
                trackColor = cs.onSurface.copy(alpha = 0.10f),
                drawStopIndicator = {},
            )
        }
        if (plannedDates.isNotEmpty()) {
            ScheduledDatesRow(
                plannedDates = plannedDates,
                today = today,
                editMode = editMode,
                onTapPlan = onTapPlan,
                onRemovePlan = onRemovePlan,
            )
        }
        if (balance.remaining > 0) {
            val needMore = (balance.remaining - qadhaPlannedCount).coerceAtLeast(0)
            if (needMore > 0) {
                Text(
                    pluralStringResource(R.plurals.puasa_guide_pick_more, needMore, needMore),
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.secondary.copy(alpha = 0.12f))
                        .clickable(onClick = onStartScheduling)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = cs.secondary,
                )
            }
        }
        if (balance.excess > 0) {
            Text(pluralStringResource(R.plurals.puasa_excess, balance.excess, balance.excess), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
}

/** Horizontally scrollable chip list showing every scheduled Qadha (gold) and Sunnah (blue) date. */
@Composable
private fun ScheduledDatesRow(
    plannedDates: List<Pair<LocalDate, PlanKind>>,
    today: LocalDate,
    editMode: Boolean,
    onTapPlan: (LocalDate, PlanKind) -> Unit,
    onRemovePlan: (LocalDate) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val locale = remember { Locale.getDefault() }
    val sameYearFmt = remember(locale) { DateTimeFormatter.ofPattern("EEE, d MMM", locale) }
    val otherYearFmt = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(plannedDates, key = { it.first.toEpochDay() }) { (date, kind) ->
            val past = date.isBefore(today)
            val baseColor = if (kind == PlanKind.QADHA) cs.secondary else cs.primary
            val tint = if (past) baseColor.copy(alpha = 0.72f) else baseColor
            val bg = if (past) baseColor.copy(alpha = 0.06f) else baseColor.copy(alpha = 0.12f)
            val border = if (past) baseColor.copy(alpha = 0.30f) else baseColor.copy(alpha = 0.45f)
            val label = date.format(if (date.year == today.year) sameYearFmt else otherYearFmt)
                .replaceFirstChar { it.titlecase(locale) }
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(12.dp))
                    .clickable { onTapPlan(date, kind) }
                    .padding(start = 10.dp, end = if (editMode) 6.dp else 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).border(1.3.dp, tint, CircleShape))
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tint, maxLines = 1)
                if (editMode) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable { onRemovePlan(date) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.puasa_plan_remove), Modifier.size(12.dp), tint = tint.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

/** Daily check-in card shown at the top during Ramadan. */
@Composable
private fun RamadanTodayCard(
    period: RamadanPeriod,
    today: LocalDate,
    rec: DayRec?,
    canRecord: Boolean,
    later: Boolean,
    remainingDebt: Int,
    onFasted: () -> Unit,
    onMissed: () -> Unit,
    onLater: () -> Unit,
    onReopenQuestion: () -> Unit,
    onEditDebt: () -> Unit,
) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .flat(cs.primaryContainer.copy(alpha = 0.45f), cs.primary.copy(alpha = 0.28f), 22.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline(stringResource(R.string.puasa_today_title, period.dayOf(today.toEpochDay()), period.year), fontSize = 11.sp)
                Text(
                    rec?.let {
                        c.getString(if (it.status == FastStatus.FASTING) R.string.puasa_status_fasting else R.string.puasa_status_missed) +
                            (it.qadha?.let { q -> " · " + qadhaLabel(c, q) } ?: "")
                    } ?: stringResource(R.string.puasa_today_question),
                    Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                )
            }
            if (rec == null && !later && canRecord) {
                TextButton(onLater, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(stringResource(R.string.puasa_today_later), fontSize = 12.sp)
                }
            }
        }
        if (!canRecord) {
            Text(stringResource(R.string.puasa_today_before_fajr), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        } else if (rec == null && later) {
            TextButton(onReopenQuestion, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.puasa_today_question)) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onFasted, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
                    Text(stringResource(R.string.puasa_status_fasting), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(onMissed, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
                    Text(stringResource(R.string.puasa_status_missed), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (remainingDebt > 0) {
            HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.puasa_debt_remaining, remainingDebt), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Text(stringResource(R.string.puasa_edit_debt), Modifier.clickable(onClick = onEditDebt), fontSize = 12.sp, color = cs.primary)
            }
        }
    }
}

/**
 * Interactive monthly fasting calendar with an explicit Edit Schedule mode:
 * - Green: Completed fasts (Ramadan, Qadha, or Sunnah)
 * - Gold: Qadha / owed fasts (gold outline = scheduled, gold fill = Ramadan missed day)
 * - Blue: Scheduled Sunnah fasts
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PuasaCalendarCard(
    month: YearMonth,
    today: LocalDate,
    data: Puasa.Data,
    offset: Int,
    periodOf: (Int) -> RamadanPeriod,
    ramadanFocusYear: Int,
    ramadanFocusMonth: YearMonth,
    nextRamadanYear: Int?,
    nextRamadanMonth: YearMonth,
    editMode: Boolean,
    brushKind: PlanKind,
    qadhaPlannedCount: Int,
    remainingDebt: Int,
    showPlansStrip: Boolean,
    activePlans: List<Pair<LocalDate, PlanKind>>,
    feedback: String?,
    onToggleEditMode: () -> Unit,
    onBrushChange: (PlanKind) -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onTapPlanChip: (LocalDate, PlanKind) -> Unit,
    onRemovePlanChip: (LocalDate) -> Unit,
    onTapDate: (LocalDate, RamadanPeriod?) -> Unit,
) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val locale = remember { Locale.getDefault() }
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMMM yyyy", locale) }
    val hijriSub = remember(month, offset) { hijriMonthSpan(c, month, offset) }
    val periodsInMonth = remember(month, data.periods, offset) {
        val y1 = Puasa.hijriYear(month.atDay(1), offset)
        val y2 = Puasa.hijriYear(month.atEndOfMonth(), offset)
        ((y1 - 1)..(y2 + 1)).map(periodOf).distinctBy { it.year }
    }
    val hasRamadanInMonth = remember(month, periodsInMonth) {
        val start = month.atDay(1).toEpochDay()
        val end = month.atEndOfMonth().toEpochDay()
        periodsInMonth.any { it.start <= end && it.end >= start }
    }

    val cardBorder = if (editMode) {
        (if (brushKind == PlanKind.QADHA) cs.secondary else cs.primary).copy(alpha = 0.45f)
    } else {
        cs.onSurface.copy(alpha = 0.07f)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .flat(cs.surfaceContainerHigh, cardBorder, 22.dp)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Month header with prev/next arrows and Hijri subtitle.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onMonthChange(month.minusMonths(1)) }, Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_chevron_left), null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    month.atDay(1).format(monthFormatter).replaceFirstChar { it.titlecase(locale) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    hijriSub,
                    fontSize = 11.sp,
                    color = if (hasRamadanInMonth) cs.secondary else cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton({ onMonthChange(month.plusMonths(1)) }, Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
            }
        }

        // Quick-jump pills + explicit Edit Schedule toggle.
        val todayMonth = YearMonth.from(today)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (month != todayMonth) {
                    JumpPill(stringResource(R.string.puasa_cal_today), active = false) { onMonthChange(todayMonth) }
                }
                JumpPill("${stringResource(R.string.puasa_cal_ramadan)} $ramadanFocusYear", active = month == ramadanFocusMonth) {
                    onMonthChange(ramadanFocusMonth)
                }
                if (nextRamadanYear != null && month != nextRamadanMonth) {
                    JumpPill("${stringResource(R.string.puasa_cal_ramadan)} $nextRamadanYear", active = false) {
                        onMonthChange(nextRamadanMonth)
                    }
                }
            }
            Text(
                stringResource(if (editMode) R.string.puasa_edit_schedule_done else R.string.puasa_edit_schedule),
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (editMode) cs.primary else cs.primary.copy(alpha = 0.14f))
                    .clickable(onClick = onToggleEditMode)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (editMode) cs.onPrimary else cs.primary,
                maxLines = 1,
            )
        }

        // Edit-mode brush selector: Qadha (capped to remaining debt, gold) vs Sunnah (unlimited, blue).
        if (editMode) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val qadhaEnabled = remainingDebt > 0
                val qadhaSelected = brushKind == PlanKind.QADHA && qadhaEnabled
                val qadhaLabel = if (remainingDebt > 0) {
                    "${stringResource(R.string.puasa_kind_qadha)} ($qadhaPlannedCount/$remainingDebt)"
                } else {
                    "${stringResource(R.string.puasa_kind_qadha)} (0)"
                }
                KindSelectorPill(
                    label = qadhaLabel,
                    accent = cs.secondary,
                    selected = qadhaSelected,
                    enabled = qadhaEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = { onBrushChange(PlanKind.QADHA) },
                )
                KindSelectorPill(
                    label = stringResource(R.string.puasa_kind_sunnah),
                    accent = cs.primary,
                    selected = brushKind == PlanKind.SUNNAH,
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onClick = { onBrushChange(PlanKind.SUNNAH) },
                )
            }
        }

        if (showPlansStrip) {
            ScheduledDatesRow(
                plannedDates = activePlans,
                today = today,
                editMode = editMode,
                onTapPlan = onTapPlanChip,
                onRemovePlan = onRemovePlanChip,
            )
        }

        // Weekday strip (Mon .. Sun).
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { dow ->
                Text(
                    dow.getDisplayName(java.time.format.TextStyle.SHORT, locale).take(3),
                    Modifier.weight(1f),
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }

        // Day grid.
        val firstDay = month.atDay(1)
        val leadingEmpty = firstDay.dayOfWeek.value - 1
        val totalDays = month.lengthOfMonth()
        val rows = ((leadingEmpty + totalDays + 6) / 7)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0 until rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0 until 7) {
                        val dayNum = row * 7 + col - leadingEmpty + 1
                        if (dayNum !in 1..totalDays) {
                            Spacer(Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val date = month.atDay(dayNum)
                            val epoch = date.toEpochDay()
                            val dayRec = data.days[epoch]
                            val doneKind = data.done[epoch]
                            val sunnahDone = epoch in data.sunnahDone
                            val planKind = data.plans[epoch]?.takeIf { doneKind == null && !sunnahDone }
                            val ramadanPeriod = periodsInMonth.firstOrNull { it.contains(epoch) }
                            val isToday = date == today
                            val isFuture = date.isAfter(today)
                            val isPast = date.isBefore(today)

                            val fillColor: Color
                            val borderColor: Color
                            val textColor: Color
                            val dotColor: Color?
                            var hollowDot = false
                            when {
                                // Completed fast (Ramadan, Qadha, or Sunnah): emerald green.
                                dayRec?.status == FastStatus.FASTING || doneKind != null || sunnahDone -> {
                                    fillColor = cs.tertiary.copy(alpha = 0.22f)
                                    borderColor = cs.tertiary.copy(alpha = 0.50f)
                                    textColor = cs.tertiary
                                    dotColor = cs.tertiary
                                }
                                // Planned Qadha fast: warm gold outline.
                                planKind == PlanKind.QADHA && !isPast -> {
                                    fillColor = cs.secondary.copy(alpha = 0.14f)
                                    borderColor = cs.secondary.copy(alpha = 0.85f)
                                    textColor = cs.secondary
                                    dotColor = cs.secondary
                                    hollowDot = true
                                }
                                planKind == PlanKind.QADHA && isPast -> {
                                    fillColor = cs.secondary.copy(alpha = 0.06f)
                                    borderColor = cs.secondary.copy(alpha = 0.38f)
                                    textColor = cs.secondary.copy(alpha = 0.78f)
                                    dotColor = cs.secondary.copy(alpha = 0.55f)
                                    hollowDot = true
                                }
                                // Planned Sunnah fast: celestial blue outline.
                                planKind == PlanKind.SUNNAH && !isPast -> {
                                    fillColor = cs.primary.copy(alpha = 0.14f)
                                    borderColor = cs.primary.copy(alpha = 0.85f)
                                    textColor = cs.primary
                                    dotColor = cs.primary
                                    hollowDot = true
                                }
                                planKind == PlanKind.SUNNAH && isPast -> {
                                    fillColor = cs.primary.copy(alpha = 0.06f)
                                    borderColor = cs.primary.copy(alpha = 0.38f)
                                    textColor = cs.primary.copy(alpha = 0.78f)
                                    dotColor = cs.primary.copy(alpha = 0.55f)
                                    hollowDot = true
                                }
                                dayRec?.status == FastStatus.MISSED && dayRec.qadha == Qadha.YES -> {
                                    fillColor = cs.secondary.copy(alpha = 0.22f)
                                    borderColor = cs.secondary.copy(alpha = 0.52f)
                                    textColor = cs.secondary
                                    dotColor = cs.secondary
                                }
                                dayRec?.status == FastStatus.MISSED && dayRec.qadha == Qadha.UNSURE -> {
                                    fillColor = cs.secondary.copy(alpha = 0.08f)
                                    borderColor = cs.secondary.copy(alpha = 0.65f)
                                    textColor = cs.secondary
                                    dotColor = cs.secondary.copy(alpha = 0.65f)
                                    hollowDot = true
                                }
                                dayRec?.status == FastStatus.MISSED -> {
                                    fillColor = cs.onSurface.copy(alpha = 0.08f)
                                    borderColor = Color.Transparent
                                    textColor = cs.onSurfaceVariant
                                    dotColor = cs.onSurfaceVariant.copy(alpha = 0.65f)
                                }
                                ramadanPeriod != null -> {
                                    fillColor = cs.secondary.copy(alpha = 0.06f)
                                    borderColor = cs.secondary.copy(alpha = 0.20f)
                                    textColor = if (isFuture) cs.onSurface.copy(alpha = 0.50f) else cs.onSurface
                                    dotColor = null
                                }
                                else -> {
                                    fillColor = Color.Transparent
                                    borderColor = Color.Transparent
                                    textColor = if (isFuture) cs.onSurface.copy(alpha = if (editMode) 0.88f else 0.68f) else cs.onSurface
                                    dotColor = null
                                }
                            }
                            val finalBorder = if (isToday) cs.onSurface.copy(alpha = 0.80f) else borderColor
                            val borderWidth = if (isToday) 1.5.dp else 1.dp
                            val shape = RoundedCornerShape(12.dp)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(shape)
                                    .background(fillColor)
                                    .then(if (finalBorder != Color.Transparent) Modifier.border(borderWidth, finalBorder, shape) else Modifier)
                                    .clickable { onTapDate(date, ramadanPeriod) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(
                                        "$dayNum",
                                        fontSize = 13.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = if (isToday || dotColor != null) FontWeight.SemiBold else FontWeight.Normal,
                                        color = textColor,
                                    )
                                    if (dotColor != null) {
                                        val dotMod = if (hollowDot) {
                                            Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).border(1.2.dp, dotColor, CircleShape)
                                        } else {
                                            Modifier.padding(top = 2.dp).size(4.5.dp).clip(CircleShape).background(dotColor)
                                        }
                                        Box(dotMod)
                                    } else if (ramadanPeriod != null) {
                                        Text(
                                            "${ramadanPeriod.dayOf(epoch)}",
                                            fontSize = 8.sp,
                                            lineHeight = 9.sp,
                                            color = cs.secondary.copy(alpha = if (isFuture) 0.55f else 0.85f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clean 3-color legend (Done / Qadha / Sunnah) + mode-aware feedback line.
        HorizontalDivider(color = cs.onSurface.copy(alpha = 0.06f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
            LegendItem(cs.tertiary, stringResource(R.string.puasa_legend_done))
            LegendItem(cs.secondary, stringResource(R.string.puasa_kind_qadha), hollow = true)
            LegendItem(cs.primary, stringResource(R.string.puasa_kind_sunnah), hollow = true)
        }
        val defaultHint = stringResource(if (editMode) R.string.puasa_edit_mode_hint else R.string.puasa_browse_hint)
        val bannerAccent = if (brushKind == PlanKind.QADHA) cs.secondary else cs.primary
        Text(
            feedback ?: defaultHint,
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (feedback != null) bannerAccent.copy(alpha = 0.11f) else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = if (feedback != null) 6.dp else 0.dp),
            fontSize = 11.sp,
            color = if (feedback != null) bannerAccent else cs.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun KindSelectorPill(
    label: String,
    accent: Color,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val fg = when {
        !enabled -> cs.onSurfaceVariant.copy(alpha = 0.40f)
        selected -> accent
        else -> cs.onSurfaceVariant
    }
    val bg = when {
        !enabled -> cs.onSurface.copy(alpha = 0.03f)
        selected -> accent.copy(alpha = 0.16f)
        else -> cs.onSurface.copy(alpha = 0.05f)
    }
    val border = if (selected && enabled) accent.copy(alpha = 0.70f) else Color.Transparent
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .then(if (border != Color.Transparent) Modifier.border(1.dp, border, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).border(1.4.dp, fg, CircleShape))
        Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun JumpPill(label: String, active: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        label,
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) cs.primary.copy(alpha = 0.16f) else cs.onSurface.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        color = if (active) cs.primary else cs.onSurfaceVariant,
        maxLines = 1,
    )
}

@Composable
private fun LegendItem(color: Color, label: String, hollow: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val mod = if (hollow) {
            Modifier.size(7.5.dp).clip(CircleShape).border(1.4.dp, color, CircleShape)
        } else {
            Modifier.size(7.dp).clip(CircleShape).background(color)
        }
        Box(mod)
        Text(label, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1)
    }
}

/** Reminders and advanced fasting tools neatly organized behind the top-right Settings icon. */
@Composable
private fun SettingsDialog(
    version: Int,
    onChanged: () -> Unit,
    onEnsureNotifications: () -> Unit,
    onHistory: () -> Unit,
    onAddOwed: () -> Unit,
    onSettleOther: () -> Unit,
    onCorrectPeriod: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var daily by remember(version) { mutableStateOf(Puasa.remindDaily(c)) }
    var before by remember(version) { mutableStateOf(Puasa.remindBefore(c)) }
    val minutes = remember(version) { Puasa.remindMinutes(c) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.puasa_settings_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SwitchRow(stringResource(R.string.puasa_remind_daily), stringResource(R.string.puasa_remind_daily_hint), daily) {
                    daily = it; Puasa.setRemindDaily(c, it); if (it) onEnsureNotifications()
                }
                if (daily) TextButton({
                    TimePickerDialog(c, { _, h, m -> Puasa.setRemindMinutes(c, h * 60 + m); onChanged() }, minutes / 60, minutes % 60, true).show()
                }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.puasa_remind_time, clock(minutes))) }
                SwitchRow(stringResource(R.string.puasa_remind_before), stringResource(R.string.puasa_remind_before_hint), before) {
                    before = it; Puasa.setRemindBefore(c, it); if (it) onEnsureNotifications()
                }
                Text(stringResource(R.string.puasa_remind_none), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = cs.onSurface.copy(alpha = 0.08f))
                Overline(stringResource(R.string.puasa_settings_advanced), Modifier.padding(bottom = 4.dp), fontSize = 11.sp)
                SettingsLink(stringResource(R.string.puasa_view_history), onHistory)
                SettingsLink(stringResource(R.string.puasa_add_owed), onAddOwed)
                SettingsLink(stringResource(R.string.puasa_other_way), onSettleOther)
                SettingsLink(stringResource(R.string.puasa_period_correct), onCorrectPeriod)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.puasa_ok)) } },
    )
}

@Composable
private fun SettingsLink(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Full chronological fasting history accessible from Settings -> View full history. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryDialog(
    data: Puasa.Data,
    format: DateTimeFormatter,
    periodOf: (Int) -> RamadanPeriod,
    onEditDay: (LocalDate, Int) -> Unit,
    onEditOwed: (Int) -> Unit,
    onEditDone: (Long, DoneKind) -> Unit,
    onEditSunnah: (LocalDate) -> Unit,
    onDelete: (() -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val entries = buildList {
        data.days.values.forEach { r ->
            val date = LocalDate.ofEpochDay(r.date)
            val outside = data.periods[r.year]?.contains(r.date) == false
            val sub = listOfNotNull(
                c.getString(if (r.status == FastStatus.FASTING) R.string.puasa_status_fasting else R.string.puasa_status_missed),
                r.qadha?.let { qadhaLabel(c, it) }, reasonLabel(c, r.reason), if (outside) c.getString(R.string.puasa_h_outside) else null,
            ).joinToString(" · ")
            val dot = when {
                r.status == FastStatus.FASTING -> cs.tertiary
                r.qadha == Qadha.YES || r.qadha == Qadha.UNSURE -> cs.secondary
                else -> cs.onSurfaceVariant
            }
            add(Entry(r.date * 10 + 1, "d${r.date}", dot, c.getString(R.string.puasa_h_day, date.format(format), r.year, r.ramadanDay), sub,
                { onEditDay(date, r.year) }, { onDelete { Puasa.clearDay(c, r.date) } }))
        }
        data.owed.forEach { (y, n) ->
            add(Entry(periodOf(y).end * 10, "o$y", cs.secondary, c.resources.getQuantityString(R.plurals.puasa_h_owed, n, y, n), null,
                { onEditOwed(y) }, { onDelete { Puasa.setOwed(c, y, 0) } }))
        }
        data.done.forEach { (e, k) ->
            val date = LocalDate.ofEpochDay(e)
            add(Entry(e * 10 + 2, "s$e", cs.tertiary, c.getString(if (k == DoneKind.QADHA) R.string.puasa_h_qadha else R.string.puasa_h_other, date.format(format)), null,
                { onEditDone(e, k) }, { onDelete { Puasa.removeDone(c, e) } }))
        }
        data.sunnahDone.forEach { e ->
            val date = LocalDate.ofEpochDay(e)
            add(Entry(e * 10 + 3, "n$e", cs.primary, c.getString(R.string.puasa_h_sunnah, date.format(format)), null,
                { onEditSunnah(date) }, { onDelete { Puasa.removeSunnahDone(c, e) } }))
        }
    }.sortedByDescending { it.sort }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.puasa_history))
                Text(stringResource(R.string.puasa_history_hint), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        },
        text = {
            if (entries.isEmpty()) {
                Text(stringResource(R.string.puasa_history_empty), color = cs.onSurfaceVariant)
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(entries, key = { it.key }) { e ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = e.onClick, onLongClick = e.onDelete)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(e.dot))
                            Column(Modifier.weight(1f)) {
                                Text(e.title, style = MaterialTheme.typography.bodyMedium)
                                e.sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                            }
                        }
                        HorizontalDivider(color = cs.onSurface.copy(alpha = 0.06f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.puasa_ok)) } },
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

/**
 * Simplified Ramadan day picker: 1-tap Fasted or Missed (to make up), with optional "More options" for no-qadha,
 * unsure, and reason so the common flow stays effortless without losing fiqh flexibility.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayDialog(d: Dlg.Day, existing: DayRec?, format: DateTimeFormatter, onSave: (FastStatus, Qadha?, Reason?) -> Unit, onClear: (() -> Unit)?, onDismiss: () -> Unit) {
    var expanded by remember {
        mutableStateOf(
            d.missedFirst || (existing?.status == FastStatus.MISSED && (existing.qadha != Qadha.YES || (existing.reason != null && existing.reason != Reason.NONE))),
        )
    }
    var qadha by remember { mutableStateOf(existing?.qadha ?: Qadha.YES) }
    var reason by remember { mutableStateOf(existing?.reason ?: Reason.NONE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.puasa_day_label, d.period.dayOf(d.date.toEpochDay()), d.date.format(format))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!expanded) {
                    Button({ onSave(FastStatus.FASTING, null, null) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.puasa_status_fasting))
                    }
                    FilledTonalButton({ onSave(FastStatus.MISSED, Qadha.YES, Reason.NONE) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.puasa_ramadan_missed_qadha))
                    }
                    TextButton({ expanded = true }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.puasa_ramadan_more_options), fontSize = 12.sp)
                    }
                } else {
                    Text(stringResource(R.string.puasa_qadha_question), style = MaterialTheme.typography.titleSmall)
                    Choice(qadha == Qadha.YES, stringResource(R.string.puasa_qadha_yes)) { qadha = Qadha.YES }
                    Choice(qadha == Qadha.NO, stringResource(R.string.puasa_qadha_no)) { qadha = Qadha.NO }
                    Choice(qadha == Qadha.UNSURE, stringResource(R.string.puasa_qadha_unsure)) { qadha = Qadha.UNSURE }
                    Text(stringResource(R.string.puasa_reason), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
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
            if (expanded) {
                TextButton({ onSave(FastStatus.MISSED, qadha, reason) }) { Text(stringResource(R.string.puasa_save)) }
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

/** Date-picker settlement dialog (used from Settings -> Settled another way, or editing from full history). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettleDialog(
    d: Dlg.Settle,
    today: LocalDate,
    saved: Map<Int, RamadanPeriod>,
    offset: Int,
    done: Set<Long>,
    existing: DoneKind?,
    onSave: (LocalDate, DoneKind) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val c = LocalContext.current
    val baseDate = d.initialDate ?: d.editing?.let(LocalDate::ofEpochDay) ?: today
    val start = baseDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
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
        dismissButton = {
            Row {
                onDelete?.let { TextButton(it) { Text(stringResource(R.string.puasa_delete), color = MaterialTheme.colorScheme.error) } }
                TextButton(onDismiss) { Text(stringResource(R.string.puasa_cancel)) }
            }
        },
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

/** Days owed from an earlier Ramadan, by Hijri year. */
@Composable
private fun OwedDialog(year0: Int, latest: Int, existing: Map<Int, Int>, onSave: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var year by remember { mutableIntStateOf(year0) }
    var text by remember(year) { mutableStateOf((existing[year] ?: 0).takeIf { it > 0 }?.toString().orEmpty()) }
    val days = text.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.puasa_owed_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ year-- }, enabled = year > latest - 40) { Text("−") }
                    Text(stringResource(R.string.puasa_owed_year, year), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    OutlinedButton({ year++ }, enabled = year < latest) { Text("+") }
                }
                OutlinedTextField(
                    text,
                    { text = it.filter(Char::isDigit).take(2) },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.puasa_owed_days)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text(stringResource(R.string.puasa_owed_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ onSave(year, days.coerceIn(0, 30)) }, enabled = days in 0..30) { Text(stringResource(R.string.puasa_save)) } },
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
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), onBack)
                Text(stringResource(R.string.puasa_recap_title, p.year), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(stringResource(R.string.puasa_recap_hint), Modifier.padding(top = 8.dp), color = cs.onSurfaceVariant)
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .flat(cs.surfaceContainerHigh, cs.onSurface.copy(alpha = 0.06f), 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    R.string.puasa_recap_fasting to r.fasting, R.string.puasa_recap_yes to r.yes, R.string.puasa_recap_no to r.no,
                    R.string.puasa_recap_unsure to r.unsure, R.string.puasa_recap_unrecorded to r.unrecorded,
                ).forEach { (label, n) ->
                    Row { Text(stringResource(label), Modifier.weight(1f)); Text(pluralStringResource(R.plurals.puasa_days, n, n)) }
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
                HorizontalDivider(color = cs.onSurface.copy(alpha = 0.06f))
            }
        }
        item { Button(onDone, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.puasa_recap_done)) } }
    }
}
