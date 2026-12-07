package com.savsir.namazvakitleri.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface as AndroidSurface
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savsir.namazvakitleri.data.Qibla
import com.savsir.namazvakitleri.data.QiblaLocation
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Kıble yönüne bu kadar derece yakınken "yöndesiniz" sayılır. */
private const val ALIGN_TOLERANCE = 3f
private const val ALIGN_EXIT_TOLERANCE = 5.5f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QiblaSheet(
    location: QiblaLocation?,
    loading: Boolean,
    hasPermission: Boolean,
    onLocate: () -> Unit,
    onRequestPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(hasPermission) { onLocate() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Kıble pusulası",
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 16.dp),
            )

            when {
                location != null -> QiblaCompass(location)
                loading -> {
                    Spacer(Modifier.height(48.dp))
                    LoadingIndicator(Modifier.size(56.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Konum alınıyor…", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(48.dp))
                }
                else -> {
                    Spacer(Modifier.height(24.dp))
                    Icon(
                        Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (hasPermission) "Konum alınamadı. Konum servislerinin açık olduğundan emin olun."
                        else "Kıble yönünü hesaplayabilmek için konumunuza ihtiyaç var.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = if (hasPermission) onLocate else onRequestPermission) {
                        Text(if (hasPermission) "Tekrar dene" else "İzin ver")
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QiblaCompass(location: QiblaLocation) {
    val qibla = remember(location) { Qibla.bearing(location.latitude, location.longitude).toFloat() }
    val distance = remember(location) { Qibla.distanceKm(location.latitude, location.longitude) }
    val compass = rememberCompassHeading(location)
    val colors = MaterialTheme.colorScheme

    if (!compass.available) {
        Text(
            "Cihazınızda pusula sensörü bulunmuyor.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Kıble, kuzeyden saat yönünde ${qibla.roundToInt()}° yönündedir.",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        return
    }

    val heading = compass.heading
    // Telefonun baktığı yöne göre kıblenin açısı (-180..180, pozitif: sağda)
    val offset = ((qibla - heading) % 360f + 540f) % 360f - 180f
    var aligned by remember { mutableStateOf(false) }
    LaunchedEffect(qibla) {
        snapshotFlow { ((qibla - compass.heading) % 360f + 540f) % 360f - 180f }
            .collect { currentOffset ->
                val next = if (aligned) abs(currentOffset) <= ALIGN_EXIT_TOLERANCE else abs(currentOffset) <= ALIGN_TOLERANCE
                if (next != aligned) aligned = next
            }
    }

    val haptic = LocalHapticFeedback.current
    LaunchedEffect(aligned) {
        if (aligned) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    val accent by animateColorAsState(if (aligned) colors.tertiary else colors.primary, label = "accent")
    val dialColor by animateColorAsState(
        if (aligned) colors.tertiaryContainer else colors.surfaceContainerHigh,
        label = "dial",
    )

    CompassDial(
        heading = heading,
        qibla = qibla,
        pitchDeg = compass.pitchDeg,
        rollDeg = compass.rollDeg,
        isTilted = compass.isTilted,
        accent = accent,
        dialColor = dialColor,
        modifier = Modifier
            .size(300.dp)
            .semantics { contentDescription = "Kıble pusulası" },
    )

    Spacer(Modifier.height(24.dp))
    Text(
        when {
            aligned -> "Kıble yönündesiniz"
            offset > 0 -> "Sağa ${abs(offset).roundToInt()}° dönün"
            else -> "Sola ${abs(offset).roundToInt()}° dönün"
        },
        style = MaterialTheme.typography.headlineMediumEmphasized,
        color = accent,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        "Kıble açısı ${qibla.roundToInt()}° · Kâbe'ye ${String.format(Locale.forLanguageTag("tr-TR"), "%,d", distance.roundToInt())} km",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )

    AnimatedVisibility(compass.needsCalibration) {
        Notice("Pusula hassasiyeti düşük. Telefonu havada 8 çizer gibi birkaç kez hareket ettirin.")
    }
    AnimatedVisibility(compass.isTilted) {
        Notice("Doğru ölçüm için telefonu yere paralel tutun.")
    }
    if (location.fromCache) {
        Notice("Güncel konum alınamadı; son kayıtlı konumunuza göre hesaplandı.")
    }

    Text(
        "Telefonu yere paralel tutun; mıknatıs ve metal eşyalardan uzak durun.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun Notice(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---- Pusula çizimi ----------------------------------------------------------------------------

@Composable
private fun CompassDial(
    heading: Float,
    qibla: Float,
    pitchDeg: Float,
    rollDeg: Float,
    isTilted: Boolean,
    accent: Color,
    dialColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    val cardinalLabels = remember(
        textMeasurer,
        labelStyle,
        colors.error,
        colors.onSurface,
        density.density,
        density.fontScale,
    ) {
        listOf("K" to 0f, "D" to 90f, "G" to 180f, "B" to 270f).map { (label, deg) ->
            val style = labelStyle.copy(
                color = if (deg == 0f) colors.error else colors.onSurface,
                fontSize = 18.sp,
            )
            deg to textMeasurer.measure(label, style)
        }
    }

    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Kadran zemini
        drawCircle(dialColor, radius = radius * 0.92f, center = center)

        // Telefonun baktığı yönü gösteren sabit üçgen (kadranın üstünde)
        val tip = Path().apply {
            moveTo(center.x, center.y - radius)
            lineTo(center.x - radius * 0.06f, center.y - radius * 0.86f)
            lineTo(center.x + radius * 0.06f, center.y - radius * 0.86f)
            close()
        }
        drawPath(tip, accent)

        // Kadran, telefonun yönüne göre ters döner: kuzey her zaman gerçek kuzeyi gösterir
        rotate(-heading, center) {
            for (deg in 0 until 360 step 5) {
                val major = deg % 30 == 0
                rotate(deg.toFloat(), center) {
                    drawLine(
                        color = if (major) colors.onSurface else colors.outline,
                        start = Offset(center.x, center.y - radius * 0.88f),
                        end = Offset(center.x, center.y - radius * (if (major) 0.78f else 0.83f)),
                        strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            cardinalLabels.forEach { (deg, layout) ->
                drawLabel(layout, center, radius * 0.66f, deg)
            }

            // Kadran üzerinde Kâbe işareti
            rotate(qibla, center) {
                drawKaaba(Offset(center.x, center.y - radius * 0.66f), radius * 0.13f, accent)
            }
        }

        // Kıbleyi gösteren ibre
        rotate(qibla - heading, center) {
            val needle = Path().apply {
                moveTo(center.x, center.y - radius * 0.5f)
                lineTo(center.x - radius * 0.07f, center.y)
                lineTo(center.x, center.y + radius * 0.08f)
                lineTo(center.x + radius * 0.07f, center.y)
                close()
            }
            drawPath(needle, accent)
        }
        drawCircle(colors.surface, radius = radius * 0.05f, center = center)
        drawCircle(accent, radius = radius * 0.05f, center = center, style = Stroke(2.dp.toPx()))

        // Yataylık göstergesi (su terazisi halkası ve kabarcık noktası)
        val levelTint = if (isTilted) colors.error else accent.copy(alpha = 0.5f)
        drawCircle(
            color = levelTint,
            radius = radius * 0.14f,
            center = center,
            style = Stroke(1.5.dp.toPx()),
        )
        val maxBubbleOffset = radius * 0.10f
        val rawDx = (-rollDeg / 45f) * maxBubbleOffset
        val rawDy = (pitchDeg / 45f) * maxBubbleOffset
        val dist = hypot(rawDx, rawDy)
        val scale = if (dist > maxBubbleOffset) maxBubbleOffset / dist else 1f
        val bubbleCenter = Offset(center.x + rawDx * scale, center.y + rawDy * scale)
        drawCircle(
            color = levelTint,
            radius = 3.5.dp.toPx(),
            center = bubbleCenter,
        )
    }
}

/** Yön harfini kadran üzerinde, üstü dışa bakacak şekilde çizer. */
private fun DrawScope.drawLabel(
    layout: TextLayoutResult,
    center: Offset,
    distance: Float,
    deg: Float,
) {
    val rad = Math.toRadians(deg.toDouble())
    val x = center.x + distance * kotlin.math.sin(rad).toFloat()
    val y = center.y - distance * kotlin.math.cos(rad).toFloat()
    rotate(deg, Offset(x, y)) {
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f))
    }
}

/** Basit Kâbe simgesi: koyu küp ve altın kuşak. */
private fun DrawScope.drawKaaba(center: Offset, half: Float, accent: Color) {
    translate(center.x - half, center.y - half) {
        drawRoundRect(Color(0xFF1F1F1F), size = Size(half * 2, half * 2), cornerRadius = CornerRadius(half * 0.2f))
        drawRect(Color(0xFFD4AF37), topLeft = Offset(0f, half * 0.45f), size = Size(half * 2, half * 0.28f))
        drawRoundRect(
            accent,
            size = Size(half * 2, half * 2),
            cornerRadius = CornerRadius(half * 0.2f),
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

// ---- Sensör -----------------------------------------------------------------------------------

private class CompassState {
    var available by mutableStateOf(true)
    /** Coğrafi kuzeye göre telefonun baktığı yön; 360'ı aşabilir (sarma yok, animasyon zıplamasın diye). */
    var heading by mutableFloatStateOf(0f)
    var pitchDeg by mutableFloatStateOf(0f)
    var rollDeg by mutableFloatStateOf(0f)
    var accuracy by mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
    val needsCalibration: Boolean
        get() = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
    val isTilted: Boolean
        get() = abs(pitchDeg) > 30f || abs(rollDeg) > 30f
}

@Composable
private fun rememberCompassHeading(location: QiblaLocation): CompassState {
    val context = LocalContext.current
    val state = remember { CompassState() }
    val currentLocation by rememberUpdatedState(location)

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotationSensor == null && (accelSensor == null || magSensor == null)) {
            state.available = false
            return@DisposableEffect onDispose { }
        }

        val rotation = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasGeomagnetic = false
        var initialized = false

        fun declination(): Float {
            val loc = currentLocation
            return GeomagneticField(
                loc.latitude.toFloat(), loc.longitude.toFloat(), 0f, System.currentTimeMillis(),
            ).declination
        }
        var declination = declination()
        var declinationFor = currentLocation

        fun update() {
            when (displayRotation(context)) {
                AndroidSurface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                    rotation, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remapped,
                )
                AndroidSurface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                    rotation, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remapped,
                )
                AndroidSurface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                    rotation, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remapped,
                )
                else -> rotation.copyInto(remapped)
            }
            SensorManager.getOrientation(remapped, orientation)

            if (declinationFor != currentLocation) {
                declination = declination()
                declinationFor = currentLocation
            }
            // Manyetik kuzey -> coğrafi kuzey
            val target = Math.toDegrees(orientation[0].toDouble()).toFloat() + declination
            val rawPitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            val rawRoll = Math.toDegrees(orientation[2].toDouble()).toFloat()

            if (!initialized) {
                state.heading = (target + 360f) % 360f
                state.pitchDeg = rawPitch
                state.rollDeg = rawRoll
                initialized = true
                return
            }
            // En kısa yoldan, yumuşatarak yaklaş
            val delta = ((target - state.heading) % 360f + 540f) % 360f - 180f
            state.heading += delta * 0.15f
            state.pitchDeg += (rawPitch - state.pitchDeg) * 0.15f
            state.rollDeg += (rawRoll - state.rollDeg) * 0.15f
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotation, event.values)
                        update()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        lowPass(event.values, gravity, hasGravity); hasGravity = true
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        lowPass(event.values, geomagnetic, hasGeomagnetic); hasGeomagnetic = true
                    }
                }
                if (rotationSensor == null && hasGravity && hasGeomagnetic &&
                    event.sensor.type != Sensor.TYPE_ROTATION_VECTOR &&
                    SensorManager.getRotationMatrix(rotation, null, gravity, geomagnetic)
                ) {
                    update()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    state.accuracy = accuracy
                }
            }
        }

        val delay = SensorManager.SENSOR_DELAY_UI
        if (rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, delay)
            // Kalibrasyon durumu manyetometreden gelir
            magSensor?.let { sensorManager.registerListener(listener, it, delay) }
        } else {
            sensorManager.registerListener(listener, accelSensor, delay)
            sensorManager.registerListener(listener, magSensor, delay)
        }

        onDispose { sensorManager.unregisterListener(listener) }
    }
    return state
}

private fun lowPass(input: FloatArray, output: FloatArray, initialized: Boolean) {
    for (i in input.indices.take(3)) {
        output[i] = if (initialized) output[i] + 0.2f * (input[i] - output[i]) else input[i]
    }
}

@Suppress("DEPRECATION")
private fun displayRotation(context: Context): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { context.display.rotation }.getOrDefault(AndroidSurface.ROTATION_0)
    } else {
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
    }
