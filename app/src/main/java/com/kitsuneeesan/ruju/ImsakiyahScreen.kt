package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.LocalTime
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField

private class ImsakRow(val date: LocalDate, val hijriDay: Int, val cells: List<String>?)

/** The month's fasting table: imsak, subuh, maghrib and isya for every day of Ramadan (this year's, or the coming one). */
@Composable
fun ImsakiyahScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val today = LocalDate.now()
    val offset = Hijri.offset(context)
    var version by remember { mutableIntStateOf(0) }
    val record = remember(version) { Puasa.load(context) }
    // This Ramadan's period as kept (it may have been corrected), else the coming one as the calendar puts it.
    val (calStart, calLength) = nextRamadanStart(today, offset)
    val year = HijrahDate.from(calStart.plusDays(offset.toLong())).get(ChronoField.YEAR)
    val period = Puasa.currentPeriod(today, record.periods, offset) ?: Puasa.effective(year, record.periods, offset)
    val start = LocalDate.ofEpochDay(period.start)
    val length = period.length
    var picking by remember { mutableStateOf<LocalDate?>(null) }
    val subuh by produceState<LocalTime?>(null) { value = withContext(Dispatchers.IO) { Shalat.day(context, today)?.let { Shalat.times(it)[0] } } }
    val rows by produceState<List<ImsakRow>?>(null, period) {
        value = withContext(Dispatchers.IO) {
            List(length) { i ->
                val d = start.plusDays(i.toLong())
                val day = Shalat.day(context, d)
                ImsakRow(d, i + 1, day?.let { x ->
                    (listOf(Shalat.imsak(x)) + Shalat.times(x).filterIndexed { k, _ -> k == 0 || k >= 3 }).map { "%02d:%02d".format(it.hour, it.minute) }
                })
            }
        }
    }
    val format = DateTimeFormatter.ofPattern("d MMM")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack) { Text("‹") }
            Text(stringResource(R.string.imsakiyah_title, period.year), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
        }
        val heads = listOf(R.string.imsak, R.string.subuh, R.string.maghrib, R.string.isya)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(stringResource(R.string.imsakiyah_day), Modifier.weight(1.6f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.width(20.dp))
            heads.forEach { Text(stringResource(it), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center) }
        }
        HorizontalDivider()
        val list = rows
        if (list == null) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("…") }
        else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            itemsIndexed(list) { _, r ->
                val rec = record.days[r.date.toEpochDay()]
                val canRecord = Puasa.recordable(r.date, today, LocalTime.now(), subuh)
                Row(
                    Modifier.fillMaxWidth().background(if (r.date == today) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .let { if (canRecord) it.clickable { picking = r.date } else it }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${r.hijriDay} · ${r.date.format(format)}", Modifier.weight(1.6f), fontSize = 14.sp)
                    // Your own record of the day: ✓ fasted, • not fasted, nothing yet.
                    Text(when (rec?.status) { FastStatus.FASTING -> "✓"; FastStatus.MISSED -> "•"; null -> "" }, Modifier.width(20.dp), fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    (r.cells ?: List(4) { "–" }).forEach { Text(it, Modifier.weight(1f), fontSize = 14.sp, textAlign = TextAlign.Center) }
                }
                HorizontalDivider()
            }
        }
    }
    picking?.let { d -> DayRecordDialog(d, period, record.days[d.toEpochDay()]) { picking = null; version++ } }
}
