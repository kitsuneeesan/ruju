package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/** Tile background color for a reading target: highlighted when finished, surfaceContainerHigh otherwise. */
@Composable
internal fun bacaTileColor(target: BacaTarget?): androidx.compose.ui.graphics.Color {
    val c = MaterialTheme.colorScheme
    return if (target != null && target.finished) c.tertiaryContainer else c.surfaceContainerHigh
}

/** Content of the reading target card, adapted to [size] ([CardSize.SMALL], [CardSize.WIDE], or [CardSize.LARGE]). */
@Composable
internal fun BacaQuranCardBody(target: BacaTarget?, size: CardSize) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val surahs = remember { Surahs.all(context) }
    val t = target
    if (t == null) {
        Text(
            stringResource(R.string.baca_tile_none),
            style = if (size == CardSize.SMALL) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.baca_tile_none_hint),
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    } else if (t.finished) {
        Text(
            stringResource(R.string.baca_finished),
            style = if (size == CardSize.SMALL) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            color = c.onTertiaryContainer,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val fromName = surahs.firstOrNull { it.n == t.fromSurah }?.latin ?: ""
        val toName = surahs.firstOrNull { it.n == t.toSurah }?.latin ?: ""
        Text(
            if (size == CardSize.SMALL) "${t.doneSurahs}/${t.totalSurahs} · $toName" else "${t.doneSurahs}/${t.totalSurahs} · $fromName → $toName",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = c.onTertiaryContainer.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        val percent = (t.progress() * 100f).roundToInt()
        val daysLeftText = stringResource(R.string.baca_days_left, t.daysLeft)
        val paceShort = stringResource(R.string.baca_pace_short, t.surahsPerDay())
        val track = c.onSurface.copy(alpha = 0.10f)
        when (size) {
            CardSize.SMALL -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.baca_quick),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("$percent%", style = MaterialTheme.typography.labelMedium, color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                LinearProgressIndicator(
                    progress = { t.progress() },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                    trackColor = track,
                    drawStopIndicator = {},
                )
                Text(
                    "${t.doneSurahs}/${t.totalSurahs} · $daysLeftText",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CardSize.WIDE -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.baca_title),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${t.doneSurahs}/${t.totalSurahs}",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                LinearProgressIndicator(
                    progress = { t.progress() },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).height(5.dp).clip(RoundedCornerShape(3.dp)),
                    trackColor = track,
                    drawStopIndicator = {},
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "$daysLeftText · $paceShort",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("$percent%", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
            CardSize.LARGE -> {
                val fromName = surahs.firstOrNull { it.n == t.fromSurah }?.latin ?: ""
                val toName = surahs.firstOrNull { it.n == t.toSurah }?.latin ?: ""
                val nextSurah = surahs.firstOrNull { it.n == t.lastDone + 1 && it.n <= t.toSurah }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.baca_title),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("$percent%", style = MaterialTheme.typography.titleSmall, color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "$fromName → $toName · $daysLeftText",
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { t.progress() },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    trackColor = track,
                    drawStopIndicator = {},
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val leftLabel = if (nextSurah != null) stringResource(R.string.baca_next_up, nextSurah.latin) else "${t.doneSurahs}/${t.totalSurahs}"
                    Text(
                        leftLabel,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (nextSurah != null) c.primary else c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${t.doneSurahs}/${t.totalSurahs} · $paceShort",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun date(day: Long) = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(LocalDate.ofEpochDay(day))

/** The reading target, in the Zakat and Fasting screens' look: how far along it is, or, without one (or when changing it), what to read and by when. */
@Composable
fun BacaScreen(onBack: () -> Unit, onRead: (surah: Int, ayah: Int) -> Unit) {
    val context = LocalContext.current
    var target by remember { mutableStateOf(BacaQuran.load(context)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val leave = { if (editing && target != null) editing = false else onBack() }
    BackHandler(onBack = leave)
    fun save(t: BacaTarget) { BacaQuran.save(context, t); target = t }
    // The same ending as a lesson's, once; after that a finished target is just a full bar.
    var star by rememberSaveable { mutableStateOf(BacaQuran.celebrate(context)) }
    val done = target
    if (star && done != null) {
        val surahs = remember { Surahs.all(context) }
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Done("${surahs[done.fromSurah - 1].latin} → ${surahs[done.toSurah - 1].latin}", onBack, R.string.learn_finish, overline = stringResource(R.string.baca_title),
                title = stringResource(R.string.baca_finished), next = stringResource(R.string.baca_new), onNext = { star = false; editing = true })
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), leave)
            Text(stringResource(R.string.baca_title), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val t = target
            if (t == null || editing) Setup(t, fresh = t?.finished != false) { save(it); editing = false }
            else Progress(t, onRead, onChange = { editing = true }) { BacaQuran.clear(context); target = null }
        }
    }
}

@Composable
private fun Progress(t: BacaTarget, onRead: (Int, Int) -> Unit, onChange: () -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val surahs = remember { Surahs.all(context) }
    var asking by remember { mutableStateOf(false) }
    val range = "${surahs[t.fromSurah - 1].latin} → ${surahs[t.toSurah - 1].latin}"
    Hero(stringResource(R.string.baca_progress, t.doneSurahs, t.totalSurahs), range, stringResource(if (t.finished) R.string.baca_finished else R.string.baca_read_label)) {
        LinearProgressIndicator({ t.progress() }, Modifier.fillMaxWidth().padding(top = 8.dp).height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = if (t.finished) cs.tertiary else cs.secondary, trackColor = cs.onSurface.copy(alpha = .1f), drawStopIndicator = {})
    }
    FlatCard {
        InfoRow(stringResource(R.string.baca_last), t.lastRead?.let { (s, a) -> stringResource(R.string.baca_verse, surahs[s - 1].latin, a) } ?: stringResource(R.string.baca_not_started))
        CardLine()
        if (!t.finished) {
            InfoRow(stringResource(R.string.baca_pace_label), pace(t.toSurah - t.lastDone, t.daysLeft.coerceAtLeast(1)))
            CardLine()
        }
        InfoRow(stringResource(R.string.baca_deadline), date(t.deadlineDay) + if (t.finished) "" else " · " + stringResource(R.string.baca_days_left, t.daysLeft))
    }
    if (t.finished) PillButton(stringResource(R.string.baca_new), onChange)
    else {
        val next = surahs[t.lastDone]
        PillButton(stringResource(R.string.baca_verse, next.latin, t.ayah + 1), { onRead(next.n, t.ayah + 1) }, label = stringResource(if (t.lastRead == null) R.string.baca_open else R.string.baca_continue))
        Text(stringResource(R.string.baca_step_hint), Modifier.fillMaxWidth(), fontSize = 12.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    FlatCard {
        if (!t.finished) {
            InfoRow(stringResource(R.string.baca_change), "›", onClick = onChange)
            CardLine()
        }
        InfoRow(stringResource(R.string.baca_remove), "", cs.error) { asking = true }
    }
    if (asking) AlertDialog({ asking = false },
        confirmButton = { TextButton({ asking = false; onClear() }) { Text(stringResource(R.string.baca_remove), color = cs.error) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.baca_cancel)) } },
        title = { Text(stringResource(R.string.baca_remove)) }, text = { Text(stringResource(R.string.baca_remove_hint)) })
}

/** "About 4 surahs a day", or for a slow pace "1 surah every 3 days". */
@Composable
private fun pace(surahs: Int, days: Int) =
    if (surahs <= days && surahs * 2 > days) stringResource(R.string.baca_pace_one)
    else if (surahs > days) stringResource(R.string.baca_pace_day, (surahs.toFloat() / days).let { if (it >= 10 || it % 1 == 0f) "${it.roundToInt()}" else "%.1f".format(it) })
    else stringResource(R.string.baca_pace_slow, days / surahs)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Setup(current: BacaTarget?, fresh: Boolean, onSave: (BacaTarget) -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val surahs = remember { Surahs.all(context) }
    var tab by rememberSaveable { mutableIntStateOf((current?.type ?: BacaType.KHATAM).ordinal) }
    var first by rememberSaveable { mutableIntStateOf(current?.fromSurah ?: 1) }
    var last by rememberSaveable { mutableIntStateOf(current?.toSurah ?: 10) }
    var juz by rememberSaveable { mutableIntStateOf((1..30).firstOrNull { current?.type == BacaType.JUZ && BacaQuran.juzRange(it) == current.fromSurah to current.toSurah } ?: 1) }
    var days by rememberSaveable { mutableIntStateOf(current?.days ?: 30) }
    val type = BacaType.entries[tab]
    val (from, to) = when (type) {
        BacaType.KHATAM -> BacaQuran.KHATAM_RANGE
        BacaType.RANGE -> first to last
        BacaType.JUZ -> BacaQuran.juzRange(juz)
    }
    val next = BacaQuran.target(current.takeUnless { fresh }, type, from, to, days, LocalDate.now().toEpochDay())

    PillTabs(listOf(R.string.baca_type_khatam, R.string.baca_type_range, R.string.baca_type_juz), tab) { tab = it }
    Text(stringResource(listOf(R.string.baca_khatam_what, R.string.baca_range_what, R.string.baca_juz_what)[tab]), Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    Hero(stringResource(R.string.baca_days_value, days), stringResource(R.string.baca_done_by, date(next.deadlineDay)), stringResource(R.string.baca_finish_in)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StepCircle("−", days > 1) { days-- }
            // A hairline and a dot, instead of Material's bar and handle.
            Slider(days.toFloat(), { days = it.roundToInt() }, Modifier.weight(1f), valueRange = 1f..365f,
                thumb = { Box(Modifier.size(20.dp), Alignment.Center) { Box(Modifier.size(14.dp).clip(CircleShape).background(cs.secondary)) } },
                track = {
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = .1f))) {
                        Box(Modifier.fillMaxWidth((days - 1) / 364f).height(3.dp).background(cs.secondary))
                    }
                })
            StepCircle("+", days < 365) { days++ }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(7 to R.string.baca_preset_week, 30 to R.string.baca_preset_month, 90 to R.string.baca_preset_3months, 365 to R.string.baca_preset_year).forEach { (n, label) ->
                val on = days == n
                Text(stringResource(label), Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) cs.secondary.copy(alpha = .2f) else cs.onSurface.copy(alpha = .06f)).clickable { days = n }.padding(vertical = 7.dp),
                    fontSize = 12.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, color = if (on) cs.secondary else cs.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
    FlatCard {
        val names = surahs.map { "${it.n}. ${it.latin}" }
        when (type) {
            BacaType.KHATAM -> Unit
            BacaType.RANGE -> {
                PickRow(stringResource(R.string.baca_from), names, first) { first = it; if (last < it) last = it }
                CardLine()
                PickRow(stringResource(R.string.baca_to), names, last) { last = it; if (first > it) first = it }
                CardLine()
            }
            BacaType.JUZ -> {
                PickRow(stringResource(R.string.baca_type_juz), (1..30).map { stringResource(R.string.baca_juz_name, it) }, juz) { juz = it }
                CardLine()
                InfoRow(stringResource(R.string.baca_type_range), "${surahs[from - 1].latin} → ${surahs[to - 1].latin}")
                CardLine()
            }
        }
        InfoRow(stringResource(R.string.baca_pace_label), pace(to - next.lastDone.coerceAtMost(to - 1), next.daysLeft.coerceAtLeast(1)))
    }
    PillButton(stringResource(if (fresh) R.string.baca_set else R.string.puasa_save), { onSave(next) })
}

/** A line of a card: what it is on the left, its value on the right. */
@Composable
private fun InfoRow(label: String, value: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, onClick: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), fontSize = 14.sp, color = color, fontWeight = if (onClick != null) FontWeight.Medium else FontWeight.Normal)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (onClick != null) MaterialTheme.colorScheme.onSurfaceVariant else color)
    }

/** An [InfoRow] that opens a list; [selected] and the picked number count from 1. */
@Composable
private fun PickRow(label: String, items: List<String>, selected: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.CenterEnd) {
        InfoRow(label, items[selected - 1] + "  ›") { open = true }
        Box {
            DropdownMenu(open, { open = false }, Modifier.heightIn(max = 360.dp)) {
                items.forEachIndexed { i, item -> DropdownMenuItem({ Text(item) }, { open = false; onPick(i + 1) }) }
            }
        }
    }
}
