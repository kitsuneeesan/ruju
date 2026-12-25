package com.kitsuneeesan.ruju

import android.Manifest
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.Location
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import kotlin.math.PI
import kotlin.math.atan2
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Where the phone is, in memory only; [precise] when it came from the location sensors rather than the saved city. */
private class Place(val lat: Double, val lon: Double, val precise: Boolean)

/** Instant non-blocking location from OS last-known fix or saved Qibla coordinates. */
private fun fastPlace(c: Context): Place? {
    Shalat.lastKnownLocation(c)?.let {
        Shalat.saveCoords(c, it.latitude, it.longitude, true)
        return Place(it.latitude, it.longitude, true)
    }
    return Shalat.savedCoords(c)?.let { (lat, lon, precise) -> Place(lat, lon, precise) }
}

/** Blocking fresh fix (or Geocoder fallback for saved city) used to refine [fastPlace]. */
private fun freshPlace(c: Context): Place? {
    if (Shalat.hasLocation(c)) {
        Shalat.currentLocation(c, maxAgeMs = 2 * 60_000L, timeoutSec = 4L)?.let {
            Shalat.saveCoords(c, it.latitude, it.longitude, true)
            return Place(it.latitude, it.longitude, true)
        }
    }
    Shalat.abroad(c)?.let { return Place(it.lat, it.lon, false) }
    if (!Geocoder.isPresent()) return null
    val (province, city) = Shalat.location(c)
    @Suppress("DEPRECATION")
    return runCatching { Geocoder(c).getFromLocationName("$city, $province, Indonesia", 1)?.firstOrNull() }.getOrNull()
        ?.let {
            Shalat.saveCoords(c, it.latitude, it.longitude, false)
            Place(it.latitude, it.longitude, false)
        }
}

/**
 * A compass that turns with the phone and shows where the Qibla is; calibration can be opened from the accuracy card.
 */
@Composable
fun QiblaScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var calibrated by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var askedPermission by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askedPermission = true; attempt++ }
    var here by remember { mutableStateOf(fastPlace(context)) }
    var locating by remember { mutableStateOf(here == null) }
    LaunchedEffect(attempt) {
        // Ask for location first (once); without it the saved city stands in.
        if (!Shalat.hasLocation(context) && !askedPermission) { permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION); return@LaunchedEffect }
        if (here == null) here = fastPlace(context)
        locating = here == null
        here = withContext(Dispatchers.IO) { freshPlace(context) } ?: here
        locating = false
    }
    val bearing = here?.let { Qibla.bearing(it.lat, it.lon) }
    val declination = here?.let { GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), 0f, System.currentTimeMillis()).declination.toDouble() } ?: 0.0

    // The heading is smoothed so the dial doesn't jitter; null until the sensor reports.
    var heading by remember { mutableStateOf<Double?>(null) }
    // How well the magnetometer is calibrated (SensorManager.SENSOR_STATUS_*).
    var compass by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_UNRELIABLE) }
    var hasSensor by remember { mutableStateOf(true) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        if (sensor == null) { hasSensor = false; return@DisposableEffect onDispose {} }
        val rotation = FloatArray(9); val remapped = FloatArray(9); val orientation = FloatArray(3)
        var filtered: Double? = null
        var lastEventNs = 0L
        var lastPublishNs = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, e.values)
                val (x, y) = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(rotation, x, y, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val now = (Math.toDegrees(orientation[0].toDouble()) + 360) % 360
                val dt = if (lastEventNs == 0L) 0.0 else ((e.timestamp - lastEventNs) / 1e9).coerceIn(0.0, 0.25)
                lastEventNs = e.timestamp
                val alpha = if (dt <= 0.0) 1.0 else (1.0 - exp(-dt / 0.08))
                val next = filtered?.let { (it + alpha * Qibla.turn(it, now) + 360) % 360 } ?: now
                filtered = next
                if (lastPublishNs == 0L || e.timestamp - lastPublishNs >= 16_000_000L) {
                    lastPublishNs = e.timestamp
                    heading = next
                }
            }
            override fun onAccuracyChanged(s: Sensor, a: Int) {}
        }
        val magnet = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val magnetListener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { compass = e.accuracy }
            override fun onAccuracyChanged(s: Sensor, a: Int) { compass = a }
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        if (magnet != null) sm.registerListener(magnetListener, magnet, SensorManager.SENSOR_DELAY_UI) else compass = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
        onDispose { sm.unregisterListener(listener); sm.unregisterListener(magnetListener) }
    }

    val trueHeading = heading?.let { (it + declination + 360) % 360 }
    val turn = if (trueHeading != null && bearing != null) Qibla.turn(trueHeading, bearing) else null
    val aligned = calibrated && turn != null && abs(turn) <= 3
    LaunchedEffect(aligned) { if (aligned) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    val city = remember { Shalat.location(context).second }
    val c = MaterialTheme.colorScheme
    val accent = if (aligned) c.tertiary else c.secondary

    Column(Modifier.fillMaxSize().padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeaderIcon(R.drawable.ic_chevron_left, stringResource(R.string.hafalan_back), onBack)
            Text(stringResource(R.string.qibla_title), Modifier.padding(start = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
        when {
            !calibrated && hasSensor -> Calibrate(compass, locating, here, city, askedPermission,
                onLocation = { if (here == null) permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) else attempt++ },
                onDone = { calibrated = true })
            here == null -> Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(if (askedPermission || Shalat.hasLocation(context)) R.string.qibla_no_location else R.string.qibla_locating), textAlign = TextAlign.Center)
                if (!Shalat.hasLocation(context)) Button({ permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.qibla_allow)) }
                else OutlinedButton({ attempt++ }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.retry)) }
            }
            else -> {
                val q = bearing!!.roundToInt()
                val distanceKm = remember(here) {
                    val result = FloatArray(1)
                    Location.distanceBetween(here!!.lat, here!!.lon, 21.4225, 39.8262, result)
                    (result[0] / 1000).roundToInt()
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Overline(stringResource(R.string.qibla_direction_label), Modifier.padding(top = 28.dp), spacing = .18f)
                    Text("$q°", Modifier.padding(top = 2.dp), fontSize = 56.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light, letterSpacing = (-.02).em)
                    Text(stringResource(R.string.qibla_city_distance, city, distanceKm), fontSize = 13.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                    if (hasSensor) {
                        Dial(trueHeading, bearing, accent, Modifier.padding(top = 30.dp).widthIn(max = 300.dp).fillMaxWidth())
                        val turnText = when {
                            turn == null -> stringResource(R.string.qibla_no_sensor)
                            aligned -> stringResource(R.string.qibla_aligned)
                            turn < 0 -> stringResource(R.string.qibla_turn_left, (-turn).roundToInt())
                            else -> stringResource(R.string.qibla_turn_right, turn.roundToInt())
                        }
                        Row(Modifier.padding(top = 30.dp).height(40.dp).flat(accent.copy(alpha = .07f), accent.copy(alpha = .2f), 20.dp).padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // The arrow turns the way to turn; none once facing the Qibla.
                            if (!aligned) Icon(painterResource(R.drawable.ic_rotate), null, Modifier.size(16.dp).graphicsLayer { scaleX = if ((turn ?: 0.0) < 0) -1f else 1f }, tint = accent)
                            Text(turnText, fontSize = 13.sp)
                        }
                    } else {
                        Text(stringResource(R.string.qibla_no_sensor), Modifier.padding(top = 22.dp), color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
                val level = when (compass) {
                    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.qibla_acc_high
                    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.qibla_acc_medium
                    else -> R.string.qibla_acc_low
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).border(1.dp, c.onSurface.copy(alpha = .06f), RoundedCornerShape(18.dp))
                    .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.qibla_cal_accuracy, stringResource(level)), fontSize = 13.sp)
                        Text(stringResource(if (compass < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) R.string.qibla_calibrate else R.string.qibla_hint),
                            fontSize = 11.sp, lineHeight = 15.sp, color = c.onSurfaceVariant)
                    }
                    if (hasSensor) TextButton({ calibrated = false }, Modifier.heightIn(min = 44.dp)) { Text(stringResource(R.string.qibla_recalibrate), fontSize = 12.sp, color = accent) }
                }
            }
        }
    }
}

/** First step: wave the phone in a figure 8 (shown by an animation) while the location is found; the compass's calibration is shown live. */
@Composable
private fun ColumnScope.Calibrate(compass: Int, locating: Boolean, here: Place?, city: String, askedPermission: Boolean,
                                  onLocation: () -> Unit, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        FigureEight(Modifier.fillMaxWidth(0.85f).aspectRatio(1.6f))
        Text(stringResource(R.string.qibla_cal_title), Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.qibla_cal_hint), Modifier.padding(top = 8.dp), color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        if (here == null && !locating) OutlinedButton(onLocation, Modifier.padding(top = 10.dp)) {
            Text(stringResource(if (askedPermission) R.string.retry else R.string.qibla_allow))
        }
        val level = when (compass) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.qibla_acc_high
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.qibla_acc_medium
            else -> R.string.qibla_acc_low
        }
        Text(stringResource(R.string.qibla_cal_accuracy, stringResource(level)), Modifier.padding(top = 24.dp),
            color = if (compass == SensorManager.SENSOR_STATUS_ACCURACY_HIGH) c.primary else c.onSurface, style = MaterialTheme.typography.titleSmall)
        Text(
            when {
                locating -> stringResource(R.string.qibla_loc_finding)
                here == null -> stringResource(R.string.qibla_loc_none)
                here.precise -> stringResource(R.string.qibla_loc_found)
                else -> stringResource(R.string.qibla_loc_city, city)
            },
            Modifier.padding(top = 6.dp), color = if (here?.precise == true) c.primary else c.onSurfaceVariant, style = MaterialTheme.typography.titleSmall,
        )
    }
    Button(onDone, Modifier.fillMaxWidth(), enabled = here != null) { Text(stringResource(R.string.qibla_cal_done)) }
}

/** A phone sweeping along a figure 8, the motion that calibrates a compass. */
@Composable
private fun FigureEight(modifier: Modifier) {
    val sweep = if (reduceMotion()) null else rememberInfiniteTransition(label = "eight")
        .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "t")
    val c = MaterialTheme.colorScheme
    Canvas(modifier.clearAndSetSemantics {}) {
        val t = sweep?.value ?: (PI / 4).toFloat()
        val a = size.width / 2 - 28.dp.toPx()
        fun at(s: Float) = Offset(center.x + a * sin(s), center.y + a * sin(s) * cos(s))
        val track = Path().apply {
            moveTo(center.x, center.y)
            for (k in 1..120) at(k * 2 * PI.toFloat() / 120).let { lineTo(it.x, it.y) }
        }
        drawPath(track, c.outlineVariant, style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))))
        // The phone tilts with the direction it is moving in.
        val p = at(t)
        val w = 22.dp.toPx(); val h = 38.dp.toPx()
        rotate(Math.toDegrees(atan2(cos(2 * t).toDouble(), cos(t).toDouble())).toFloat() * 0.5f, p) {
            drawRoundRect(c.primary, Offset(p.x - w / 2, p.y - h / 2), Size(w, h), CornerRadius(5.dp.toPx()))
            drawRoundRect(c.primaryContainer, Offset(p.x - w / 2 + 3.dp.toPx(), p.y - h / 2 + 5.dp.toPx()), Size(w - 6.dp.toPx(), h - 10.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
    }
}

/** The dial's timeline: the needle swings in and settles, −38° → 6° → −2° → 0, over 1.8 s after 0.3 s. */
private val SettleEasing = CubicBezierEasing(.3f, .7f, .3f, 1f)

/**
 * The compass (Kiblat mockup, in a 300 dp frame): a ticked card turning with the phone under a fixed dashed heading
 * line, and the Qibla needle with its marker on the outer ring, a wedge filling the turn still to make. The heading
 * follows the sensor on a spring, the short way round past north. Decorative; the pill under it says the same.
 */
@Composable
private fun Dial(heading: Double?, qibla: Double, accent: Color, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val still = reduceMotion()
    val latestHeading by rememberUpdatedState(heading)
    var spin by remember { mutableFloatStateOf((heading ?: 0.0).toFloat()) }
    var initialized by remember { mutableStateOf(heading != null) }
    // Frame-paced smoothing never cancels/restarts when high-rate sensors (100+ Hz) report every frame.
    LaunchedEffect(still) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val target = latestHeading
                if (target != null) {
                    if (!initialized || still || lastNanos == 0L) {
                        spin = if (!initialized) target.toFloat() else spin + Qibla.turn(spin.toDouble(), target).toFloat()
                        initialized = true
                    } else {
                        val dt = ((frameNanos - lastNanos) / 1e9).coerceIn(0.0, 0.1)
                        val diff = Qibla.turn(spin.toDouble(), target)
                        val step = 1.0 - exp(-dt / 0.09)
                        spin = (spin + diff * step).toFloat()
                    }
                }
                lastNanos = frameNanos
            }
        }
    }
    val settle = remember { Animatable(if (still) 0f else -38f) }
    LaunchedEffect(Unit) {
        if (!still) { delay(300); settle.animateTo(0f, keyframes { durationMillis = 1800; -38f at 0 using SettleEasing; 6f at 1080 using SettleEasing; -2f at 1440 using SettleEasing }) }
    }
    val halo = if (still) null else rememberInfiniteTransition(label = "qibla-halo")
        .animateFloat(.14f, .32f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "halo")
    val points = stringArrayResource(R.array.qibla_points)
    BoxWithConstraints(modifier.aspectRatio(1f).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        val unit = maxWidth / 300f
        Canvas(Modifier.fillMaxSize()) {
            val u = unit.toPx()
            val o = center
            fun at(deg: Float, r: Float) = Math.toRadians(deg.toDouble()).let { Offset(o.x + r * u * sin(it).toFloat(), o.y - r * u * cos(it).toFloat()) }
            val line = 1.dp.toPx()
            drawCircle(c.onSurface.copy(alpha = .05f), 140 * u, o, style = Stroke(line))
            drawCircle(c.onSurface.copy(alpha = .015f), 130 * u, o)
            drawCircle(c.onSurface.copy(alpha = .08f), 130 * u, o, style = Stroke(line))
            val card = -spin
            for (deg in 0 until 360 step 5) drawLine(c.onSurface.copy(alpha = .28f), at(card + deg, 130f), at(card + deg, if (deg % 30 == 0) 114f else 122f), line)
            // Fixed: where the phone points.
            drawLine(c.onSurface.copy(alpha = .35f), o, at(0f, 116f), line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * u, 4 * u)))
            drawPath(Path().apply { val t = at(0f, 144f); moveTo(t.x, t.y); lineTo(t.x - 5 * u, t.y + 9 * u); lineTo(t.x + 5 * u, t.y + 9 * u); close() }, c.onSurfaceVariant)
            val needle = Qibla.turn(spin.toDouble(), qibla).toFloat() + settle.value
            drawArc(accent.copy(alpha = .1f), -90f, needle, true, Offset(o.x - 90 * u, o.y - 90 * u), Size(180 * u, 180 * u))
            drawLine(accent, o, at(needle, 128f), 1.5.dp.toPx())
            val mark = at(needle, 142f)
            drawCircle(accent.copy(alpha = halo?.value ?: .2f), 12 * u, mark)
            rotate(needle, mark) { drawRoundRect(accent, mark - Offset(5 * u, 5 * u), Size(10 * u, 10 * u), CornerRadius(1.5f * u)) }
            drawCircle(c.background, 5 * u, o)
            drawCircle(accent, 5 * u, o, style = Stroke(1.5.dp.toPx()))
        }
        // Upright letters riding the card.
        points.forEachIndexed { i, label ->
            Text(label, Modifier.offset {
                val a = Math.toRadians((i * 90 - spin).toDouble())
                val r = 100 * unit.toPx()
                IntOffset((r * sin(a)).roundToInt(), (-r * cos(a)).roundToInt())
            }, fontSize = 13.sp, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal, color = if (i == 0) c.onSurface else c.onSurfaceVariant)
        }
    }
}
