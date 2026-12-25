package com.kitsuneeesan.ruju

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Zakat al-fitr, on income and on wealth, in the Fasting screen's look: the answer stays on top and follows every keystroke. */
@Composable
fun ZakatScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var fitrah by remember { mutableStateOf(Zakat.load(context, Zakat.Figure.FITRAH)) }
    var nisab by remember { mutableStateOf(Zakat.load(context, Zakat.Figure.INCOME)) }
    var gold by remember { mutableStateOf(Zakat.load(context, Zakat.Figure.GOLD)) }
    // What the user owns or earns lives only as long as the screen does.
    var people by rememberSaveable { mutableIntStateOf(1) }
    var salary by rememberSaveable { mutableStateOf("") }
    var bonus by rememberSaveable { mutableStateOf("") }
    var money by rememberSaveable { mutableStateOf("") }
    var grams by rememberSaveable { mutableStateOf("") }
    var silver by rememberSaveable { mutableStateOf("") }
    var shares by rememberSaveable { mutableStateOf("") }
    var business by rememberSaveable { mutableStateOf("") }
    var debts by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf(false) }
    fun n(s: String) = s.toLongOrNull() ?: 0

    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), onBack)
            Text(stringResource(R.string.zakat_title), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        PillTabs(listOf(R.string.zakat_fitrah, R.string.zakat_income, R.string.zakat_wealth), tab) { tab = it }
        // In plain words, for someone who has never paid zakat.
        Text(stringResource(listOf(R.string.zakat_fitrah_what, R.string.zakat_income_what, R.string.zakat_wealth_what)[tab]), Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        when (tab) {
            0 -> Hero(Zakat.rupiah(people * fitrah.amount), stringResource(R.string.zakat_fitrah_rice, decimal(Zakat.riceTenths(people)))) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    StepCircle("−", people > 1) { people-- }
                    Text(pluralStringResource(R.plurals.zakat_people, people, people), Modifier.widthIn(min = 84.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    StepCircle("+", people < 99) { people++ }
                }
            }
            1 -> ResultHero(Zakat.income(n(salary), n(bonus), nisab.amount))
            else -> {
                val r = Zakat.wealth(Zakat.milligrams(grams) ?: 0, gold.amount, listOf(money, silver, shares, business).map(::n), n(debts))
                when {
                    r.nisab == 0L -> Hero(Zakat.rupiah(0), stringResource(R.string.zakat_need_gold))
                    r.reached && !year -> Hero(stringResource(R.string.zakat_not_yet), stringResource(R.string.zakat_need_year))
                    else -> ResultHero(r)
                }
            }
        }
        // One scroll position per tab.
        key(tab) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (tab) {
                    0 -> {
                        FlatCard { FigureRow(R.string.zakat_per_person, Zakat.Figure.FITRAH, fitrah) { fitrah = it } }
                        How(R.string.zakat_fitrah_note)
                    }
                    1 -> {
                        FlatCard {
                            Money(R.string.zakat_salary, salary) { salary = it }
                            CardLine()
                            Money(R.string.zakat_bonus, bonus) { bonus = it }
                            CardLine()
                            FigureRow(R.string.zakat_income_nisab, Zakat.Figure.INCOME, nisab) { nisab = it }
                        }
                        How(R.string.zakat_income_note)
                    }
                    else -> {
                        // The rarer kinds stay folded away, unless one of them is part of the sum.
                        var more by rememberSaveable { mutableStateOf(listOf(silver, shares, business, debts).any { it.isNotEmpty() }) }
                        FlatCard {
                            FigureRow(R.string.zakat_gold_price, Zakat.Figure.GOLD, gold) { gold = it }
                            CardLine()
                            Money(R.string.zakat_money, money) { money = it }
                            CardLine()
                            Entry(R.string.zakat_gold, grams, Grams, KeyboardType.Decimal, "0 g") { if (Zakat.milligrams(it) != null) grams = it }
                            CardLine()
                            if (more) {
                                Money(R.string.zakat_silver, silver) { silver = it }
                                CardLine()
                                Money(R.string.zakat_shares, shares) { shares = it }
                                CardLine()
                                Money(R.string.zakat_business, business, hint = stringResource(R.string.zakat_business_hint)) { business = it }
                                CardLine()
                                Money(R.string.zakat_debts, debts, hint = stringResource(R.string.zakat_debts_hint)) { debts = it }
                                CardLine()
                            } else {
                                Text(stringResource(R.string.zakat_more), Modifier.fillMaxWidth().clickable { more = true }.padding(horizontal = 18.dp, vertical = 16.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = cs.primary)
                                CardLine()
                            }
                            Row(Modifier.fillMaxWidth().toggleable(year, role = Role.Switch) { year = it }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.zakat_year), Modifier.weight(1f).padding(end = 12.dp), fontSize = 14.sp)
                                Switch(year, null)
                            }
                        }
                        How(R.string.zakat_wealth_note)
                    }
                }
            }
        }
    }
}

/** Tenths as "7.5" or "7,5", without a needless ",0". */
private fun decimal(tenths: Int) = "${tenths / 10}" + if (tenths % 10 == 0) "" else "${DecimalFormatSymbols.getInstance().decimalSeparator}${tenths % 10}"

/** The choices across the top of a screen, as pills. */
@Composable
internal fun PillTabs(labels: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            val on = selected == i
            Text(stringResource(label), Modifier.weight(1f).clip(RoundedCornerShape(50))
                .background(if (on) cs.primary.copy(alpha = .16f) else cs.onSurface.copy(alpha = .06f))
                .selectable(on, role = Role.Tab) { onPick(i) }.padding(vertical = 11.dp),
                fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) cs.primary else cs.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
internal fun FlatCard(content: @Composable ColumnScope.() -> Unit) = MaterialTheme.colorScheme.let { cs ->
    Column(Modifier.fillMaxWidth().flat(cs.surfaceContainerHigh, cs.onSurface.copy(alpha = .07f), 22.dp), content = content)
}

@Composable
internal fun CardLine() = HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = .07f))

/** The answer, centred in the card on top. */
@Composable
internal fun Hero(main: String, line: String, label: String = stringResource(R.string.zakat_due), extra: @Composable ColumnScope.() -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().flat(cs.surfaceContainerHigh, cs.onSurface.copy(alpha = .07f), 22.dp).padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Overline(label, fontSize = 11.sp)
        Text(main, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = cs.secondary, textAlign = TextAlign.Center)
        Text(line, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        extra()
    }
}

/** The 2.5%, or how far there is to go to the nisab. */
@Composable
private fun ResultHero(r: Zakat.Result) =
    if (r.reached) Hero(Zakat.rupiah(r.due), stringResource(R.string.zakat_how, Zakat.rupiah(r.base), Zakat.rupiah(r.nisab)))
    else Hero(Zakat.rupiah(0), stringResource(R.string.zakat_short, Zakat.rupiah(r.short))) {
        val cs = MaterialTheme.colorScheme
        LinearProgressIndicator({ (r.base.toDouble() / r.nisab).toFloat() }, Modifier.fillMaxWidth().padding(top = 8.dp).height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = cs.secondary, trackColor = cs.onSurface.copy(alpha = .1f), drawStopIndicator = {})
    }

/** What the sum rests on, folded away; under it, always, that it is an estimate. */
@Composable
private fun How(note: Int) {
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.zakat_estimate), fontSize = 12.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(stringResource(R.string.zakat_how_title), Modifier.clip(RoundedCornerShape(50)).clickable { open = !open }.padding(horizontal = 14.dp, vertical = 10.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cs.primary)
        AnimatedVisibility(open) { Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center) }
    }
}

/** One line of a card: what it is on the left, the number typed on the right; the whole line is the field. */
@Composable
private fun Entry(label: Int, value: String, look: VisualTransformation, keyboard: KeyboardType, empty: String, hint: String? = null, warn: Boolean = false, onChange: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, visualTransformation = look,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface, fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), cursorBrush = SolidColor(cs.primary)) { field ->
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(label), fontSize = 14.sp)
                if (hint != null) Text(hint, Modifier.padding(top = 1.dp), fontSize = 12.sp, lineHeight = 16.sp, color = if (warn) cs.error else cs.onSurfaceVariant)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty()) Text(empty, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant.copy(alpha = .5f))
                field()
            }
        }
    }
}

/** Rupiah: only digits are kept, shown grouped as they are typed. */
@Composable
private fun Money(label: Int, value: String, max: Int = 12, empty: Long = 0, hint: String? = null, warn: Boolean = false, onChange: (String) -> Unit) =
    Entry(label, value, Rupiah, KeyboardType.Number, Zakat.rupiah(empty), hint, warn) { onChange(Zakat.digits(it, max)) }

private val Rupiah = VisualTransformation { text ->
    val n = text.length
    if (n == 0) TransformedText(text, OffsetMapping.Identity)
    else TransformedText(AnnotatedString(Zakat.rupiah(text.text.toLong())), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = 2 + Zakat.toGrouped(n, offset)
        override fun transformedToOriginal(offset: Int) = Zakat.fromGrouped(n, (offset - 2).coerceAtLeast(0))
    })
}

private val Grams = VisualTransformation { text ->
    if (text.isEmpty()) TransformedText(text, OffsetMapping.Identity)
    else TransformedText(text + AnnotatedString(" g"), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = offset
        override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(text.length)
    })
}

/** One of the figures the sums need, saying whose it is and from when, and warning once its year is over. */
@Composable
private fun FigureRow(label: Int, figure: Zakat.Figure, value: Zakat.Value, onChange: (Zakat.Value) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(value.amount.takeIf { it > 0 }?.toString().orEmpty()) }
    val old = value.amount > 0 && value.old(LocalDate.now())
    val source = when {
        value.on != null -> stringResource(R.string.zakat_own, DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(value.on))
        figure.baznas > 0 -> stringResource(R.string.zakat_baznas, Zakat.YEAR)
        else -> stringResource(R.string.zakat_gold_hint)
    }
    Money(label, text, 9, figure.baznas, if (old) source + ". " + stringResource(R.string.zakat_old) else source, old) {
        text = it
        onChange(Zakat.save(context, figure, it.toLongOrNull() ?: 0))
    }
}
