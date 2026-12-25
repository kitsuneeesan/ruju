package com.kitsuneeesan.ruju

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.delay
import kotlin.random.Random

internal object RujuColors {
    val bg = Color(0xFF05070F)
    val surface = Color(0xFF0D111C)
    val border = Color(0xFF252B39)
    val onBg = Color(0xFFE9ECF5)
    val muted = Color(0xFFB5BED2)
    val faint = Color(0xFFA3ADC4)
    val accent = Color(0xFFA9C3F0)
    val gold = Color(0xFFF2D9A6)
    val success = Color(0xFFB8E3D0)
    val error = Color(0xFFF2A7A7)
    val inactive = Color(0xFF5D6680)
}

/** Fixed night and dawn palettes, following the device appearance unless [dark] says otherwise. */
@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = RujuColors
    val scheme = if (dark) darkColorScheme(
        primary = c.accent, onPrimary = c.bg, primaryContainer = Color(0xFF1B2A42), onPrimaryContainer = c.accent,
        secondary = c.gold, onSecondary = c.bg, secondaryContainer = Color(0xFF30291C), onSecondaryContainer = c.gold,
        tertiary = c.success, onTertiary = c.bg, tertiaryContainer = Color(0xFF1A2D28), onTertiaryContainer = c.success,
        background = c.bg, onBackground = c.onBg, surface = c.bg, onSurface = c.onBg,
        surfaceVariant = c.surface, onSurfaceVariant = c.muted,
        surfaceContainer = c.surface, surfaceContainerHigh = Color(0xFF121725), surfaceContainerLow = c.bg,
        outline = c.border, outlineVariant = c.border, error = c.error, onError = c.bg,
    ) else lightColorScheme(
        primary = Color(0xFF3F608F), onPrimary = Color.White,
        primaryContainer = Color(0xFFDDE8F7), onPrimaryContainer = Color(0xFF233B5C),
        secondary = Color(0xFF795A20), onSecondary = Color.White,
        secondaryContainer = Color(0xFFF4EBD7), onSecondaryContainer = Color(0xFF463512),
        tertiary = Color(0xFF34715A), onTertiary = Color.White,
        tertiaryContainer = Color(0xFFDDEFE7), onTertiaryContainer = Color(0xFF204B3A),
        background = Color(0xFFF5F7FB), onBackground = Color(0xFF182236),
        surface = Color(0xFFF9FAFC), onSurface = Color(0xFF182236),
        surfaceVariant = Color(0xFFE9EDF4), onSurfaceVariant = Color(0xFF4E5B70),
        surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF0F3F8), surfaceContainerLow = Color(0xFFFBFCFE),
        outline = Color(0xFFC9D1DE), outlineVariant = Color(0xFFDCE2EB),
        error = Color(0xFFA63F46), onError = Color.White,
    )
    val typography = Typography(
        displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 52.sp, lineHeight = 60.sp),
        headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 34.sp),
        titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 20.sp),
        titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp),
        bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 21.sp),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 19.sp),
        labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 11.sp, letterSpacing = 1.5.sp),
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

/** True when the system asks for no animation ("Remove animations"): screens then show their final state at once. */
@Composable
internal fun reduceMotion(): Boolean {
    val c = LocalContext.current
    return remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** The mockups' ease for content rising in: cubic-bezier(.2, .7, .2, 1). */
internal val RiseEasing = CubicBezierEasing(.2f, .7f, .2f, 1f)

/** The mockups' "rise": fade in while moving up 14 dp over 0.7 s, [delayMs] after the screen opens; played once. */
@Composable
internal fun Modifier.rise(delayMs: Int = 0): Modifier {
    val still = reduceMotion()
    val p = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { delay(delayMs.toLong()); p.animateTo(1f, tween(700, easing = RiseEasing)) } }
    return graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 14.dp.toPx() }
}

/**
 * Quiet points behind each app screen: 18 from a fixed seed (radius 0.7–1.2 dp, opacity 0.25–0.7), every fifth one
 * twinkling slowly (opacity 0.35–1 over 4 s). Only the draw phase reads the twinkle, so nothing recomposes.
 */
@Composable
internal fun StarField(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val star = if (dark) Color.White else Color(0xFF51627C)
    val dim = if (dark) 1f else .5f
    val stars = remember {
        val random = Random(731)
        List(18) { floatArrayOf(random.nextFloat(), random.nextFloat(), .7f + random.nextFloat() * .5f, .25f + random.nextFloat() * .45f) }
    }
    val twinkle = if (reduceMotion()) null else rememberInfiniteTransition(label = "starfield").animateFloat(
        .35f, 1f, infiniteRepeatable(tween(4_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "twinkle",
    )
    Canvas(modifier.fillMaxSize().clearAndSetSemantics {}) {
        stars.forEachIndexed { i, (x, y, radius, alpha) ->
            val a = if (i % 5 == 1) twinkle?.value ?: alpha else alpha
            drawCircle(star.copy(alpha = a * dim), radius * density, Offset(x * size.width, y * size.height))
        }
    }
}
