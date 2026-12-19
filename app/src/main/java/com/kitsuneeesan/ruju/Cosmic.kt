package com.kitsuneeesan.ruju

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** A flat card: [fill] behind a [width] [line] border with [radius] corners; never elevated. */
internal fun Modifier.flat(fill: Color, line: Color, radius: Dp = 18.dp, width: Dp = 1.dp): Modifier =
    RoundedCornerShape(radius).let { clip(it).background(fill).border(width, line, it) }

/** The mockups' 52 dp pill: filled with the accent, or outlined. */
@Composable
internal fun PillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val m = modifier.fillMaxWidth().height(52.dp)
    if (filled) Button(onClick, m) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    else OutlinedButton(onClick, m, border = BorderStroke(1.dp, c.onSurface.copy(alpha = .12f))) { Text(label, fontSize = 14.sp, color = c.onSurface) }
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
