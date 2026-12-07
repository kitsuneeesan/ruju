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
    val (start, length) = nextRamadanStart(today, offset)
    val year = HijrahDate.from(start.plusDays(offset.toLong())).get(ChronoField.YEAR)
    val rows by produceState<List<ImsakRow>?>(null) {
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
            Text(stringResource(R.string.imsakiyah_title, year), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
        }
        val heads = listOf(R.string.imsak, R.string.subuh, R.string.maghrib, R.string.isya)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(stringResource(R.string.imsakiyah_day), Modifier.weight(1.6f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            heads.forEach { Text(stringResource(it), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center) }
        }
        HorizontalDivider()
        val list = rows
        if (list == null) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("…") }
        else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            itemsIndexed(list) { _, r ->
                Row(
                    Modifier.fillMaxWidth().background(if (r.date == today) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${r.hijriDay} · ${r.date.format(format)}", Modifier.weight(1.6f), fontSize = 14.sp)
                    (r.cells ?: List(4) { "–" }).forEach { Text(it, Modifier.weight(1f), fontSize = 14.sp, textAlign = TextAlign.Center) }
                }
                HorizontalDivider()
            }
        }
    }
}
