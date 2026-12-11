package com.kitsuneeesan.ruju

import android.Manifest
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import kotlin.math.PI
import kotlin.math.atan2
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Where the phone is, in memory only; [precise] when it came from the location sensors rather than the saved city. */
private class Place(val lat: Double, val lon: Double, val precise: Boolean)

private fun locate(c: Context): Place? {
    if (Shalat.hasLocation(c)) Shalat.currentLocation(c)?.let { return Place(it.latitude, it.longitude, true) }
    if (!Geocoder.isPresent()) return null
    val (province, city) = Shalat.location(c)
    @Suppress("DEPRECATION")
    return runCatching { Geocoder(c).getFromLocationName("$city, $province, Indonesia", 1)?.firstOrNull() }.getOrNull()
        ?.let { Place(it.latitude, it.longitude, false) }
}

/**
 * A compass that turns with the phone and shows where the Qibla is; it buzzes once when you face it. Every visit starts
 * with a figure-8 calibration, while the location is asked for and found.
 */
@Composable
fun QiblaScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var calibrated by rememberSaveable { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var askedPermission by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askedPermission = true; attempt++ }
    var here by remember { mutableStateOf<Place?>(null) }
    var locating by remember { mutableStateOf(true) }
    LaunchedEffect(attempt) {
        // Ask for location first (once); without it the saved city stands in.
        if (!Shalat.hasLocation(context) && !askedPermission) { permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION); return@LaunchedEffect }
        locating = true
        here = withContext(Dispatchers.IO) { locate(context) } ?: here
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
        if (sensor == null) { hasSensor = false; return@DisposableEffect onDispose {} }
        val rotation = FloatArray(9); val remapped = FloatArray(9); val orientation = FloatArray(3)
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
                heading = heading?.let { (it + 0.15 * Qibla.turn(it, now) + 360) % 360 } ?: now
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

    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onBack) { Text("‹") }
            Text(stringResource(R.string.qibla_title), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.headlineSmall)
        }
        when {
            !calibrated && hasSensor -> Calibrate(compass, locating, here, city) { calibrated = true }
            here == null -> Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(if (askedPermission || Shalat.hasLocation(context)) R.string.qibla_no_location else R.string.qibla_locating), textAlign = TextAlign.Center)
                if (!Shalat.hasLocation(context)) Button({ permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.qibla_allow)) }
                else OutlinedButton({ attempt++ }, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.retry)) }
            }
            else -> {
                val q = bearing!!.toInt()
                Text(stringResource(R.string.qibla_bearing, q), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        !hasSensor -> stringResource(R.string.qibla_no_sensor)
                        turn == null -> ""
                        aligned -> stringResource(R.string.qibla_aligned)
                        turn < 0 -> stringResource(R.string.qibla_turn_left, (-turn).toInt())
                        else -> stringResource(R.string.qibla_turn_right, turn.toInt())
                    },
                    Modifier.padding(top = 4.dp), color = if (aligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!here!!.precise) Text(stringResource(R.string.qibla_loc_city, city), Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (hasSensor) Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 24.dp), Alignment.Center) {
                    Dial(trueHeading ?: 0.0, bearing, aligned)
                }
                Text(stringResource(if (hasSensor && compass < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) R.string.qibla_calibrate else R.string.qibla_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                if (hasSensor) TextButton({ calibrated = false }) { Text(stringResource(R.string.qibla_recalibrate)) }
            }
        }
    }
}

/** First step: wave the phone in a figure 8 (shown by an animation) while the location is found; the compass's calibration is shown live. */
@Composable
private fun ColumnScope.Calibrate(compass: Int, locating: Boolean, here: Place?, city: String, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
        FigureEight(Modifier.fillMaxWidth(0.85f).aspectRatio(1.6f))
        Text(stringResource(R.string.qibla_cal_title), Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.qibla_cal_hint), Modifier.padding(top = 8.dp), color = c.onSurfaceVariant, textAlign = TextAlign.Center)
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
    Button(onDone, Modifier.fillMaxWidth(), enabled = !locating) { Text(stringResource(R.string.qibla_cal_done)) }
}

/** A phone sweeping along a figure 8, the motion that calibrates a compass. */
@Composable
private fun FigureEight(modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "eight")
        .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "t")
    val c = MaterialTheme.colorScheme
    Canvas(modifier) {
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

/** A dial that rotates against the phone's [heading]; the Kaaba sits at its [qibla] bearing and the fixed pointer is the phone's top. */
@Composable
private fun Dial(heading: Double, qibla: Double, aligned: Boolean) {
    val c = MaterialTheme.colorScheme
    val ring = c.outline; val accent = if (aligned) c.primary else c.onSurface
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val r = size.minDimension / 2 - 12.dp.toPx()
        val centre = Offset(size.width / 2, size.height / 2)
        rotate(-heading.toFloat(), centre) {
            drawCircle(ring, r, centre, style = Stroke(2.dp.toPx()))
            for (deg in 0 until 360 step 30) {
                val a = Math.toRadians(deg.toDouble())
                val len = if (deg % 90 == 0) 18.dp.toPx() else 9.dp.toPx()
                drawLine(ring, Offset(centre.x + (r - len) * sin(a).toFloat(), centre.y - (r - len) * cos(a).toFloat()),
                    Offset(centre.x + r * sin(a).toFloat(), centre.y - r * cos(a).toFloat()), 2.dp.toPx())
            }
            // North: a small red triangle just inside the ring.
            val north = Path().apply { moveTo(centre.x, centre.y - r + 26.dp.toPx()); lineTo(centre.x - 7.dp.toPx(), centre.y - r + 44.dp.toPx()); lineTo(centre.x + 7.dp.toPx(), centre.y - r + 44.dp.toPx()); close() }
            drawPath(north, Color(0xFFD64541))
            // The Kaaba: a dark cube with a gold band, on the ring at the Qibla bearing.
            rotate(qibla.toFloat(), centre) {
                val top = centre.y - r
                drawLine(c.primary.copy(alpha = if (aligned) 1f else 0.5f), centre, Offset(centre.x, top + 22.dp.toPx()), 4.dp.toPx())
                drawRect(Color(0xFF1B1B1B), Offset(centre.x - 15.dp.toPx(), top - 12.dp.toPx()), androidx.compose.ui.geometry.Size(30.dp.toPx(), 30.dp.toPx()))
                drawRect(Color(0xFFE0B94A), Offset(centre.x - 15.dp.toPx(), top - 4.dp.toPx()), androidx.compose.ui.geometry.Size(30.dp.toPx(), 5.dp.toPx()))
            }
        }
        // The phone's top: a fixed pointer above the dial.
        val tip = Path().apply { moveTo(centre.x, centre.y - r - 8.dp.toPx()); lineTo(centre.x - 8.dp.toPx(), centre.y - r - 26.dp.toPx()); lineTo(centre.x + 8.dp.toPx(), centre.y - r - 26.dp.toPx()); close() }
        drawPath(tip, accent)
    }
}
