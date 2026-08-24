package com.dmcdev.yama.map.chrome

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dmcdev.yama.R
import com.dmcdev.yama.ui.CopyableAnnotatedLine
import com.dmcdev.yama.ui.copyableAnnotatedLine
import org.ramani.compose.CameraPosition

@Composable
fun CenterMapTargetIndicator() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val crossColor = Color.Black.copy(alpha = 0.88f)
        val armLength = 18.dp
        val armThickness = 2.dp

        CenterCrossArm(
            modifier = Modifier
                .size(width = armLength, height = armThickness)
                .background(crossColor),
        )
        CenterCrossArm(
            modifier = Modifier
                .size(width = armThickness, height = armLength)
                .background(crossColor),
        )
    }
}

@Composable
private fun CenterCrossArm(modifier: Modifier) {
    Box(modifier = modifier)
}

@Composable
fun BearingBox(
    compassBearing: Double,
    cameraPosition: CameraPosition,
    elevationMeters: Double?,
    userLocation: Location,
    hasUserLocationFix: Boolean,
    currentCanvasName: String?,
    lineTrackingDisplay: String?,
    expanded: Boolean,
    onExpandedChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }
    val mapLine = formatMapLine(cameraPosition)
    val mapElevationLine = formatElevationLine(elevationMeters)
    val locationLine = formatLocationLine(hasUserLocationFix, userLocation)
    val locationAccuracy = formatLocationAccuracy(hasUserLocationFix, userLocation)
    val locationElevationLine = formatLocationElevationLine(hasUserLocationFix, userLocation)

    val secondaryContentColor = MaterialTheme.colorScheme.onSecondary
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
        ),
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 150.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandedChange),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatBearingLine(compassBearing),
                    color = secondaryContentColor,
                    fontSize = 12.sp,
                )
                Icon(
                    imageVector = if (expanded) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) "Collapse bearing box" else "Expand bearing box",
                    tint = secondaryContentColor,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(16.dp),
                )
            }
            currentCanvasName?.let { canvasName ->
                Text(
                    text = canvasName,
                    color = secondaryContentColor,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            lineTrackingDisplay?.let { trackingLine ->
                Text(
                    text = trackingLine,
                    color = secondaryContentColor,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            if (expanded) {
                BearingInfoRow(
                    label = "map:",
                    primaryLine = mapLine,
                    secondaryLine = mapElevationLine,
                    contentColor = secondaryContentColor,
                    onPrimaryClick = {
                        mapLine.copyText?.let { copyText ->
                            clipboardManager.setPrimaryClip(
                                ClipData.newPlainText("map_coordinates", copyText),
                            )
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            Toast.makeText(context, "Copied map coordinates", Toast.LENGTH_LONG)
                                .show()
                        }
                    },
                )
                BearingInfoRow(
                    label = "loc:",
                    primaryLine = locationLine,
                    primarySuffix = locationAccuracy,
                    secondaryLine = locationElevationLine,
                    contentColor = secondaryContentColor,
                    onPrimaryClick = {
                        locationLine.copyText?.let { copyText ->
                            clipboardManager.setPrimaryClip(
                                ClipData.newPlainText("location_coordinates", copyText),
                            )
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            Toast.makeText(
                                context,
                                "Copied location coordinates",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun RouteRecordingStatusIndicator(
    isPaused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Box(
            modifier = Modifier.padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.iconrecord),
                contentDescription = if (isPaused) "Recording paused" else "Recording in progress",
                tint = if (isPaused) Color.Gray else Color.Red,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun FreehandStatusIndicator(
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Box(
            modifier = Modifier.padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Freehand drawing active",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun normalizeBearing(bearing: Double): Double = ((bearing % 360.0) + 360.0) % 360.0

private fun bearingToCardinal(bearing: Double): String {
    val normalizedBearing = normalizeBearing(bearing)
    val cardinalDirections = listOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW",
        "W", "WNW", "NW", "NNW",
    )
    val index = ((normalizedBearing + 11.25) / 22.5).toInt() % cardinalDirections.size
    return cardinalDirections[index]
}

internal fun formatBearingLine(bearing: Double): String {
    val normalizedBearing = normalizeBearing(bearing)
    return "%s    |    %.0f°".format(
        bearingToCardinal(normalizedBearing),
        normalizedBearing,
    )
}

private fun formatMapLine(cameraPosition: CameraPosition): CopyableAnnotatedLine {
    val target = cameraPosition.target
    val zoom = cameraPosition.zoom
    return if (target == null || zoom == null) {
        CopyableAnnotatedLine(annotatedText = AnnotatedString("--"))
    } else {
        val copyText = "%.5f, %.5f".format(target.latitude, target.longitude)
        copyableAnnotatedLine(
            prefix = "",
            copyText = copyText,
            suffix = " (%.2f)".format(zoom),
        )
    }
}

private fun formatLocationLine(
    hasUserLocationFix: Boolean,
    userLocation: Location,
): CopyableAnnotatedLine {
    if (!hasUserLocationFix || userLocation.provider == null) {
        return CopyableAnnotatedLine(annotatedText = AnnotatedString("--"))
    }
    val copyText = "%.5f, %.5f".format(
        userLocation.latitude,
        userLocation.longitude,
    )

    return copyableAnnotatedLine(
        prefix = "",
        copyText = copyText,
    )
}

private fun formatLocationAccuracy(
    hasUserLocationFix: Boolean,
    userLocation: Location,
): String? = formatLocationAccuracyMeters(
    hasUserLocationFix = hasUserLocationFix && userLocation.provider != null,
    hasAccuracy = userLocation.hasAccuracy(),
    accuracyMeters = userLocation.accuracy,
)

internal fun formatLocationAccuracyMeters(
    hasUserLocationFix: Boolean,
    hasAccuracy: Boolean,
    accuracyMeters: Float,
): String? {
    if (!hasUserLocationFix || !hasAccuracy || !accuracyMeters.isFinite() || accuracyMeters < 0f) {
        return null
    }
    return "±%.0fm".format(accuracyMeters)
}

private fun formatLocationElevationLine(
    hasUserLocationFix: Boolean,
    userLocation: Location,
): String {
    val altitudeMeters =
        if (hasUserLocationFix && userLocation.provider != null && userLocation.hasAltitude()) {
            userLocation.altitude
        } else {
            null
        }
    return formatElevationLine(altitudeMeters)
}

private fun formatElevationLine(elevationMeters: Double?): String =
    if (elevationMeters == null) "--" else "%.1f m".format(elevationMeters)

@Composable
private fun BearingInfoRow(
    label: String,
    primaryLine: CopyableAnnotatedLine,
    primarySuffix: String? = null,
    secondaryLine: String,
    contentColor: Color,
    onPrimaryClick: () -> Unit,
) {
    val labelWidth = 32.dp
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.sp,
                modifier = Modifier.width(labelWidth),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = primaryLine.annotatedText,
                    color = contentColor,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(
                        enabled = primaryLine.copyText != null,
                        onClick = onPrimaryClick
                    ),
                )
                primarySuffix?.let { suffix ->
                    Text(
                        text = suffix,
                        color = contentColor,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Spacer(modifier = Modifier.width(labelWidth))
            Text(
                text = secondaryLine,
                color = contentColor,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun rememberCompassBearing(): MutableState<Double> {
    val context = LocalContext.current
    val compassBearing = remember { mutableStateOf(0.0) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || rotationSensor == null) {
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val orientationAngles = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val values = event?.values ?: return
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val azimuthDeg = Math.toDegrees(orientationAngles[0].toDouble())
                    val normalized = (azimuthDeg + 360.0) % 360.0
                    compassBearing.value = normalized
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            sensorManager.registerListener(
                listener,
                rotationSensor,
                SensorManager.SENSOR_DELAY_UI,
            )

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    return compassBearing
}
