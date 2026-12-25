package com.kitsuneeesan.ruju

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** A flat card: [fill] behind a [width] [line] border with [radius] corners; never elevated. */
internal fun Modifier.flat(fill: Color, line: Color, radius: Dp = 18.dp, width: Dp = 1.dp): Modifier =
    RoundedCornerShape(radius).let { clip(it).background(fill).border(width, line, it) }

/**
 * A screen's main action, as a flat card rather than Material's solid button: tinted with the accent, or neutral when not
 * [filled]. A small [label] can say above it what it does. Without the [arrow] (side by side with another) the text is centred.
 */
@Composable
internal fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true, label: String? = null, arrow: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val ink = if (filled) c.primary else c.onSurface
    Row(modifier.fillMaxWidth().flat(ink.copy(alpha = if (filled) .12f else .05f), ink.copy(alpha = if (filled) .28f else .12f), 22.dp)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = if (arrow) 18.dp else 8.dp, vertical = if (label == null) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = if (arrow) Alignment.Start else Alignment.CenterHorizontally) {
            if (label != null) Overline(label, fontSize = 11.sp)
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink, textAlign = if (arrow) TextAlign.Start else TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (arrow) Box(Modifier.padding(start = 12.dp).size(36.dp).clip(CircleShape).background(ink.copy(alpha = if (filled) .16f else .08f)), Alignment.Center) {
            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = ink)
        }
    }
}

/** A 44 dp header action (back ‹ or close ✕) in the muted colour. */
@Composable
internal fun HeaderIcon(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    IconButton(onClick, modifier.size(44.dp)) { Icon(painterResource(icon), label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }

/** A small uppercase label in the muted colour, widely spaced ("RECITATION", "QIBLA DIRECTION"). */
@Composable
internal fun Overline(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 12.sp, spacing: Float = .14f) =
    Text(text.uppercase(), modifier, MaterialTheme.colorScheme.onSurfaceVariant, fontSize = fontSize, letterSpacing = spacing.em)

/**
 * Segmented progress, 3 dp high: segments before [current] in the accent, [current] in [now] (growing in over 0.8 s
 * after 0.2 s when [fill]), the rest faint. Decorative; a counter beside it says the same.
 */
@Composable
internal fun SegmentBar(count: Int, current: Int, now: Color, modifier: Modifier = Modifier, gap: Dp = 6.dp, fill: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val still = reduceMotion()
    val grow = remember(current) { Animatable(if (still || !fill) 1f else 0f) }
    LaunchedEffect(current) { if (grow.value < 1f) { delay(200); grow.animateTo(1f, tween(800, easing = RiseEasing)) } }
    Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(gap)) {
        repeat(count) { i ->
            Box(Modifier.weight(1f).height(3.dp)
                .graphicsLayer { if (i == current) { scaleX = grow.value; transformOrigin = TransformOrigin(0f, .5f) } }
                .clip(RoundedCornerShape(2.dp))
                .background(when { i < current -> c.primary; i == current -> now; else -> c.onSurface.copy(alpha = .1f) }))
        }
    }
}
