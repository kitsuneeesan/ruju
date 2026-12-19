package com.kitsuneeesan.ruju

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import java.time.LocalDate

/**
 * Card shown on the home screen for the reading target. When no target is set it invites the user to
 * add one; when a target is active it shows progress, days left and the pace needed to finish on time.
 * Tapping the card opens [BacaSetupDialog].
 */
@Composable
fun BacaQuranTile(modifier: Modifier = Modifier, showDialog: Boolean, onShowDialog: (Boolean) -> Unit) {
    val context = LocalContext.current
    var target by remember { mutableStateOf(BacaQuran.load(context)) }
    val c = MaterialTheme.colorScheme
    val surahs = remember { Surahs.all(context) }

    val t = target
    val tileColor = when {
        t == null -> c.surfaceContainerHigh
        t.finished -> c.tertiaryContainer
        else -> c.surfaceContainerHigh
    }

    Tile(modifier, onClick = { onShowDialog(true) }, color = tileColor) {
        if (t == null) {
            Text(stringResource(R.string.baca_tile_none), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.baca_tile_none_hint), style = MaterialTheme.typography.bodySmall, color = c.primary)
        } else if (t.finished) {
            Text(stringResource(R.string.baca_finished), style = MaterialTheme.typography.titleMedium, color = c.onTertiaryContainer, fontWeight = FontWeight.SemiBold)
            val name = surahs.firstOrNull { it.n == t.toSurah }?.latin ?: ""
            Text("${t.doneSurahs} / ${t.totalSurahs} · ${surahs.firstOrNull { it.n == t.fromSurah }?.latin ?: ""} → $name",
                style = MaterialTheme.typography.bodySmall, color = c.onTertiaryContainer)
        } else {
            val fromName = surahs.firstOrNull { it.n == t.fromSurah }?.latin ?: ""
            val toName = surahs.firstOrNull { it.n == t.toSurah }?.latin ?: ""
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.baca_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.baca_days_left, t.daysLeft), style = MaterialTheme.typography.labelMedium, color = c.primary)
            }
            Text(
                "$fromName → $toName",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            LinearProgressIndicator(
                progress = { t.progress() },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                drawStopIndicator = {},
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.baca_progress, t.doneSurahs, t.totalSurahs), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                Text(stringResource(R.string.baca_pace, t.surahsPerDay()), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            // Next surah up
            val nextSurah = surahs.firstOrNull { it.n == t.lastDone + 1 && it.n <= t.toSurah }
            if (nextSurah != null) {
                Text(stringResource(R.string.baca_next_up, "${nextSurah.n}. ${nextSurah.latin}") + " ›",
                    style = MaterialTheme.typography.bodySmall, color = c.primary, modifier = Modifier.padding(top = 4.dp))
            }
        }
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
 * Create or edit a reading target: what to read (the whole Quran, a range of surahs, one juz), how many days, and a
 * line saying what that comes to per day. Laid out in one tidy column; reset is a quiet link under the buttons.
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
        Surface(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(stringResource(R.string.baca_title), style = MaterialTheme.typography.headlineSmall)

                // What to read.
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.baca_type_label), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                    val types = listOf(BacaType.KHATAM to R.string.baca_type_khatam, BacaType.RANGE to R.string.baca_type_range, BacaType.JUZ to R.string.baca_type_juz)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        types.forEachIndexed { i, (t, label) ->
                            SegmentedButton(type == t, { type = t }, SegmentedButtonDefaults.itemShape(i, types.size)) { Text(stringResource(label), maxLines = 1) }
                        }
                    }
                    when (type) {
                        BacaType.KHATAM -> Text(stringResource(R.string.baca_khatam_label), style = MaterialTheme.typography.bodyMedium)
                        BacaType.RANGE -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.baca_from), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                                SurahDropdown(surahs, fromSurah, fromExpanded, { fromExpanded = true }, { fromExpanded = false },
                                    { fromSurah = it; if (toSurah < it) toSurah = it; fromExpanded = false })
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.baca_to), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                                SurahDropdown(surahs, toSurah, toExpanded, { toExpanded = true }, { toExpanded = false },
                                    { toSurah = it; if (fromSurah > it) fromSurah = it; toExpanded = false })
                            }
                        }
                        BacaType.JUZ -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.baca_juz_label), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                            JuzDropdown(juz, juzExpanded, { juzExpanded = true }, { juzExpanded = false }, { juz = it; juzExpanded = false })
                            Text("${surahs[from - 1].latin} → ${surahs[to - 1].latin}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        }
                    }
                }

                // How long.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.baca_days_label), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                        Text(stringResource(R.string.baca_days_value, d), style = MaterialTheme.typography.titleMedium, color = c.primary)
                    }
                    Slider(days, { days = it.roundToInt().toFloat() }, Modifier.fillMaxWidth(), valueRange = 1f..365f)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7 to R.string.baca_preset_week, 30 to R.string.baca_preset_month, 90 to R.string.baca_preset_3months, 365 to R.string.baca_preset_year).forEach { (n, label) ->
                            val on = d == n
                            Text(
                                stringResource(label), Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) c.secondaryContainer else c.surfaceContainerHighest)
                                    .clickable { days = n.toFloat() }.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium, color = if (on) c.onSecondaryContainer else c.onSurface,
                                textAlign = TextAlign.Center, maxLines = 1,
                            )
                        }
                    }
                }

                // What that comes to.
                Text(if (count >= d) stringResource(R.string.baca_summary, count, d, count.toFloat() / d) else stringResource(R.string.baca_summary_slow, count, d, Math.round(d.toFloat() / count)), Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHighest).padding(14.dp),
                    style = MaterialTheme.typography.bodyMedium)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onDismiss, Modifier.weight(1f)) { Text(stringResource(R.string.baca_cancel), maxLines = 1) }
                    Button({
                        val keepProgress = current != null && current.type == type && current.fromSurah == from && current.toSurah == to
                        onSave(BacaTarget(type, from, to, d, current?.startDay ?: LocalDate.now().toEpochDay(), if (keepProgress) current!!.lastDone else from - 1))
                    }, Modifier.weight(1f)) { Text(stringResource(R.string.baca_set), maxLines = 1) }
                }
                if (current != null) TextButton(onClear, Modifier.align(Alignment.CenterHorizontally), colors = ButtonDefaults.textButtonColors(contentColor = c.error)) {
                    Text(stringResource(R.string.baca_reset))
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
                .padding(12.dp),
            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
                .padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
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
