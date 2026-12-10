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
import androidx.compose.foundation.Canvas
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

/** Where the phone is, in memory only: true place from the location sensors, else the saved city looked up by name. */
private fun locate(c: Context): Pair<Double, Double>? {
    if (Shalat.hasLocation(c)) Shalat.currentLocation(c)?.let { return it.latitude to it.longitude }
    if (!Geocoder.isPresent()) return null
    val (province, city) = Shalat.location(c)
    @Suppress("DEPRECATION")
    return runCatching { Geocoder(c).getFromLocationName("$city, $province, Indonesia", 1)?.firstOrNull() }.getOrNull()?.let { it.latitude to it.longitude }
}

/** A compass that turns with the phone and shows where the Qibla is; it buzzes once when you face it. */
@Composable
fun QiblaScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var askedPermission by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askedPermission = true; attempt++ }
    val place by produceState<Pair<Double, Double>?>(null, attempt) { value = withContext(Dispatchers.IO) { locate(context) } }
    val here = place
    val bearing = here?.let { Qibla.bearing(it.first, it.second) }
    val declination = here?.let { GeomagneticField(it.first.toFloat(), it.second.toFloat(), 0f, System.currentTimeMillis()).declination.toDouble() } ?: 0.0

    // The heading is smoothed so the dial doesn't jitter; null until the sensor reports.
    var heading by remember { mutableStateOf<Double?>(null) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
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
            override fun onAccuracyChanged(s: Sensor, a: Int) { accuracy = a }
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val trueHeading = heading?.let { (it + declination + 360) % 360 }
    val turn = if (trueHeading != null && bearing != null) Qibla.turn(trueHeading, bearing) else null
    val aligned = turn != null && abs(turn) <= 3
    LaunchedEffect(aligned) { if (aligned) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onBack) { Text("‹") }
            Text(stringResource(R.string.qibla_title), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.headlineSmall)
        }
        when {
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
                if (hasSensor) Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 24.dp), Alignment.Center) {
                    Dial(trueHeading ?: 0.0, bearing, aligned)
                }
                Text(stringResource(if (hasSensor && accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) R.string.qibla_calibrate else R.string.qibla_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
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
