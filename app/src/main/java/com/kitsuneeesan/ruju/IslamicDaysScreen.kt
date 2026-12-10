package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** "27 Rajab" or "21–29 Ramadan". */
@Composable
internal fun hijriSpan(d: IslamicDays.Day): String {
    val month = stringArrayResource(R.array.hijri_months)[d.month - 1]
    return if (d.from == d.to) "${d.from} $month" else "${d.from}–${d.to} $month"
}

/** "Today", "Tomorrow", "in 26 days", or "Now" while it is running. */
@Composable
internal fun relativeDays(today: LocalDate, o: IslamicDays.Occ): String {
    val n = IslamicDays.daysUntil(today, o)
    return when {
        !today.isBefore(o.start) -> stringResource(R.string.islamic_now)
        n == 1 -> stringResource(R.string.islamic_tomorrow)
        else -> pluralStringResource(R.plurals.islamic_in_days, n, n)
    }
}

@Composable
private fun kindLabel(k: IslamicDays.Kind) = stringResource(when (k) {
    IslamicDays.Kind.DAY -> R.string.kind_day
    IslamicDays.Kind.FAST -> R.string.kind_fast
    IslamicDays.Kind.NIGHT -> R.string.kind_night
})

/** One day: title, a line under it, the kind and (when known) how far away it is; tap to read its note. */
@Composable
private fun DayTile(title: String, line: String, kind: IslamicDays.Kind, away: String?, note: String) {
    var open by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Tile(Modifier.fillMaxWidth(), { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (away != null) Text(away, style = MaterialTheme.typography.labelLarge, color = c.primary)
        }
        Text(listOf(kindLabel(kind), line).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        if (open) Text(note, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** The important days of the coming year (with how far away each is), then what repeats every week or month. */
@Composable
fun IslamicDaysScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val today = LocalDate.now()
    val list = remember { IslamicDays.upcoming(today, Hijri.offset(context)) }
    val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
    val short = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onBack) { Text("‹") }
                Text(stringResource(R.string.islamic_title), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.headlineSmall)
            }
            Text(stringResource(R.string.islamic_hint), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(list) { o ->
            val dates = day.format(o.start) + if (o.end != o.start) " – " + short.format(o.end) else ""
            DayTile(o.day.title.text, "${hijriSpan(o.day)} · $dates", o.day.kind, relativeDays(today, o), o.day.note.text)
        }
        item { Text(stringResource(R.string.islamic_recurring), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
        items(IslamicDays.RECURRING) { r -> DayTile(r.title.text, "", r.kind, null, r.note.text) }
    }
}
