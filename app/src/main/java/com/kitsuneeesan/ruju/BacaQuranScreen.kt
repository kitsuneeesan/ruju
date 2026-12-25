package com.kitsuneeesan.ruju

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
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

/**
 * Card shown on the home screen for the reading target. When no target is set it invites the user to
 * add one; when a target is active it shows progress, days left and the pace needed to finish on time.
 * Tapping the card opens [BacaSetupDialog].
 */
@Composable
fun BacaQuranTile(modifier: Modifier = Modifier, showDialog: Boolean, onShowDialog: (Boolean) -> Unit) {
    val context = LocalContext.current
    var target by remember { mutableStateOf(BacaQuran.load(context)) }

    Tile(modifier, onClick = { onShowDialog(true) }, color = bacaTileColor(target)) {
        BacaQuranCardBody(target, CardSize.LARGE)
    }

    if (showDialog) {
        BacaSetupDialog(
            current = target,
            onDismiss = { onShowDialog(false) },
            onSave = { t2 -> BacaQuran.save(context, t2); target = BacaQuran.load(context); onShowDialog(false) },
            onClear = { BacaQuran.clear(context); target = null; onShowDialog(false) },
        )
    }
}

/**
 * Compact dialog to create or edit a reading target: scope (Khatam, Surah range, or Juz), duration with presets,
 * and an inline live pace indicator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BacaSetupDialog(
    current: BacaTarget?,
    onDismiss: () -> Unit,
    onSave: (BacaTarget) -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    val surahs = remember { Surahs.all(context) }

    var type by remember { mutableStateOf(current?.type ?: BacaType.KHATAM) }
    var fromSurah by remember { mutableIntStateOf(current?.fromSurah ?: 1) }
    var toSurah by remember { mutableIntStateOf(current?.toSurah ?: 10) }
    var juz by remember {
        mutableIntStateOf(current?.takeIf { it.type == BacaType.JUZ }?.let { t -> (1..30).firstOrNull { BacaQuran.juzRange(it) == (t.fromSurah to t.toSurah) } } ?: 1)
    }
    var days by remember { mutableFloatStateOf((current?.days ?: 30).toFloat()) }
    var fromExpanded by remember { mutableStateOf(false) }
    var toExpanded by remember { mutableStateOf(false) }
    var juzExpanded by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme

    val (from, to) = when (type) {
        BacaType.KHATAM -> BacaQuran.KHATAM_RANGE
        BacaType.RANGE -> fromSurah to toSurah
        BacaType.JUZ -> BacaQuran.juzRange(juz)
    }
    val count = to - from + 1
    val d = days.roundToInt().coerceAtLeast(1)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = c.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.heightIn(max = 580.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.baca_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (current != null) {
                        TextButton(onClear, colors = ButtonDefaults.textButtonColors(contentColor = c.error)) {
                            Text(stringResource(R.string.baca_reset), maxLines = 1)
                        }
                    }
                }

                // Scope: Khatam / Range / Juz.
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val types = listOf(BacaType.KHATAM to R.string.baca_type_khatam, BacaType.RANGE to R.string.baca_type_range, BacaType.JUZ to R.string.baca_type_juz)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        types.forEachIndexed { i, (t, label) ->
                            SegmentedButton(type == t, { type = t }, SegmentedButtonDefaults.itemShape(i, types.size)) {
                                Text(stringResource(label), maxLines = 1)
                            }
                        }
                    }
                    when (type) {
                        BacaType.KHATAM -> Unit
                        BacaType.RANGE -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.baca_from), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                                SurahDropdown(surahs, fromSurah, fromExpanded, { fromExpanded = true }, { fromExpanded = false },
                                    { fromSurah = it; if (toSurah < it) toSurah = it; fromExpanded = false })
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.baca_to), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                                SurahDropdown(surahs, toSurah, toExpanded, { toExpanded = true }, { toExpanded = false },
                                    { toSurah = it; if (fromSurah > it) fromSurah = it; toExpanded = false })
                            }
                        }
                        BacaType.JUZ -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) {
                                JuzDropdown(juz, juzExpanded, { juzExpanded = true }, { juzExpanded = false }, { juz = it; juzExpanded = false })
                            }
                            Text(
                                "${surahs[from - 1].latin} → ${surahs[to - 1].latin}",
                                Modifier.weight(1.2f),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Duration + inline live pace.
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val paceLine = if (count >= d) {
                        stringResource(R.string.baca_pace_short, count.toFloat() / d)
                    } else {
                        stringResource(R.string.baca_summary_slow, count, d, Math.round(d.toFloat() / count))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.baca_days_value, d), style = MaterialTheme.typography.titleMedium, color = c.primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(paceLine, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Slider(days, { days = it.roundToInt().toFloat() }, Modifier.fillMaxWidth(), valueRange = 1f..365f)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7 to R.string.baca_preset_week, 30 to R.string.baca_preset_month, 90 to R.string.baca_preset_3months, 365 to R.string.baca_preset_year).forEach { (n, label) ->
                            val on = d == n
                            Text(
                                stringResource(label),
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (on) c.secondaryContainer else c.surfaceContainerHighest)
                                    .clickable { days = n.toFloat() }
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                                color = if (on) c.onSecondaryContainer else c.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onDismiss) { Text(stringResource(R.string.baca_cancel), maxLines = 1) }
                    Button({
                        val keepProgress = current != null && current.type == type && current.fromSurah == from && current.toSurah == to
                        onSave(BacaTarget(type, from, to, d, current?.startDay ?: LocalDate.now().toEpochDay(), if (keepProgress) current!!.lastDone else from - 1))
                    }) { Text(stringResource(R.string.baca_set), maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun SurahDropdown(
    surahs: List<SurahInfo>,
    selected: Int,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val selectedInfo = surahs.firstOrNull { it.n == selected }
    Column {
        Text(
            selectedInfo?.let { "${it.n}. ${it.latin}" } ?: "",
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceContainerHighest)
                .clickable(onClick = onExpand)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.heightIn(max = 300.dp)) {
            surahs.forEach { s ->
                DropdownMenuItem(
                    text = { Text("${s.n}. ${s.latin}") },
                    onClick = { onPick(s.n) },
                )
            }
        }
    }
}

@Composable
private fun JuzDropdown(
    selected: Int,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column {
        Text(
            stringResource(R.string.baca_juz_name, selected),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceContainerHighest)
                .clickable(onClick = onExpand)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.heightIn(max = 300.dp)) {
            (1..30).forEach { juz ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.baca_juz_name, juz)) },
                    onClick = { onPick(juz) },
                )
            }
        }
    }
}
