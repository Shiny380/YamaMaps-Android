package com.dmcdev.yama.elevation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartRanges
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineFill
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineStroke
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import kotlin.math.round
import kotlin.math.roundToInt

const val ELEVATION_PROFILE_CHART_TEST_TAG = "elevationProfileChart"
const val ELEVATION_PROFILE_NO_DATA_TEXT = "No elevation data available"

@Composable
fun ElevationProfileContent(
    profile: ElevationProfile?,
    modifier: Modifier = Modifier,
    chartTestTag: String? = ELEVATION_PROFILE_CHART_TEST_TAG,
) {
    if (profile != null && profile.samples.size >= 2) {
        ElevationProfileChart(
            profile = profile,
            modifier = modifier,
            testTag = chartTestTag,
        )
    } else {
        Text(
            text = ELEVATION_PROFILE_NO_DATA_TEXT,
            modifier = modifier,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ElevationProfileChart(
    profile: ElevationProfile,
    modifier: Modifier = Modifier,
    testTag: String? = ELEVATION_PROFILE_CHART_TEST_TAG,
) {
    require(profile.samples.size >= 2) { "ElevationProfileChart requires at least 2 samples." }

    val modelProducer = remember { CartesianChartModelProducer() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val markerLabel = rememberAxisLabelComponent(
        style = TextStyle(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
        ),
        background = rememberShapeComponent(
            fill = Fill(MaterialTheme.colorScheme.surfaceContainerHighest),
            shape = RoundedCornerShape(6.dp),
        ),
    )
    val marker = rememberDefaultCartesianMarker(
        label = markerLabel,
        guideline = rememberLineComponent(
            fill = Fill(MaterialTheme.colorScheme.outlineVariant),
            thickness = 1.dp,
        ),
    )
    val line = LineCartesianLayer.Companion.rememberLine(
        fill = LineFill.single(Fill(primaryColor)),
        areaFill = LineCartesianLayer.AreaFill.single(
            Fill(
                Brush.verticalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.3f),
                        Color.Transparent,
                    ),
                ),
            ),
        ),
        stroke = LineStroke.Continuous(
            thickness = 2.dp,
        ),
    )
    val elevationRangeProvider = remember {
        object : CartesianLayerRangeProvider {
            override fun getMinY(
                minY: Double,
                maxY: Double,
                extraStore: com.patrykandpatrick.vico.compose.common.data.ExtraStore,
            ): Double = if (minY == maxY) minY - 1.0 else minY

            override fun getMaxY(
                minY: Double,
                maxY: Double,
                extraStore: com.patrykandpatrick.vico.compose.common.data.ExtraStore,
            ): Double = if (minY == maxY) maxY + 1.0 else maxY
        }
    }
    val lineLayer = rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(line),
        rangeProvider = elevationRangeProvider,
    )
    val elevationItemPlacer = rememberElevationItemPlacer()
    val axisLabel = rememberAxisLabelComponent(
        style = TextStyle(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 8.sp,
        ),
    )
    val startAxis = VerticalAxis.Companion.rememberStart(
        label = axisLabel,
        valueFormatter = elevationAxisValueFormatter(),
        guideline = null,
        itemPlacer = elevationItemPlacer,
    )
    val chart = rememberCartesianChart(
        layers = arrayOf(lineLayer),
        startAxis = startAxis,
        marker = marker,
        getXStep = { 1.0 },
        markerController = CartesianMarkerController.Companion.rememberShowOnPress(
            consumeMoveEvents = true,
        ),
    )
    val xValues = remember(profile) {
        normalizedDistanceXValues(profile.samples)
    }
    val elevationValues = remember(profile) {
        profile.samples.map(ElevationProfileSample::elevationMeters)
    }
    val chartModifier = if (testTag != null) {
        modifier.testTag(testTag)
    } else {
        modifier
    }

    LaunchedEffect(profile) {
        modelProducer.runTransaction {
            lineSeries {
                series(
                    x = xValues,
                    y = elevationValues,
                )
            }
        }
    }

    CartesianChartHost(
        chart = chart,
        modelProducer = modelProducer,
        modifier = chartModifier
            .fillMaxWidth()
            .height(144.dp),
        scrollState = rememberVicoScrollState(false),
        zoomState = rememberVicoZoomState(false),
    )
}

@Composable
private fun elevationAxisValueFormatter(): CartesianValueFormatter = remember {
    CartesianValueFormatter { _, y, _ ->
        formatAxisElevationMeters(y)
    }
}

private fun formatAxisElevationMeters(elevationMeters: Double): String {
    val roundedToTenth = round(elevationMeters * 10.0) / 10.0
    val wholeMeters = roundedToTenth.roundToInt().toDouble()
    return if (roundedToTenth == wholeMeters) {
        wholeMeters.toInt().toString()
    } else {
        roundedToTenth.toString()
    }
}

private fun normalizedDistanceXValues(
    samples: List<ElevationProfileSample>,
): List<Double> {
    if (samples.isEmpty()) {
        return emptyList()
    }
    if (samples.size == 1) {
        return listOf(0.0)
    }
    val totalDistanceMeters = samples.last().distanceMeters
    if (totalDistanceMeters <= 0.0) {
        return List(samples.size) { index ->
            when (index) {
                0 -> 0.0
                samples.lastIndex -> 1.0
                else -> sanitizeChartXValue(index.toDouble() / samples.lastIndex.toDouble())
            }
        }
    }
    return samples.mapIndexed { index, sample ->
        when (index) {
            0 -> 0.0
            samples.lastIndex -> 1.0
            else -> sanitizeChartXValue(sample.distanceMeters / totalDistanceMeters)
        }
    }
}

internal fun sanitizeChartXValue(x: Double): Double =
    round(x * 10_000.0) / 10_000.0

@Composable
private fun rememberElevationItemPlacer(): VerticalAxis.ItemPlacer {
    val delegate = remember {
        VerticalAxis.ItemPlacer.Companion.count({ 4 }, false)
    }
    return remember(delegate) {
        object : VerticalAxis.ItemPlacer {
            override fun getLabelValues(
                context: com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext,
                axisHeight: Float,
                maxLabelHeight: Float,
                position: Axis.Position.Vertical,
            ): List<Double> = exactElevationLabelValues(context.ranges, position)

            override fun getWidthMeasurementLabelValues(
                context: com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext,
                axisHeight: Float,
                maxLabelHeight: Float,
                position: Axis.Position.Vertical,
            ): List<Double> = exactElevationLabelValues(context.ranges, position)

            override fun getHeightMeasurementLabelValues(
                context: com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext,
                position: Axis.Position.Vertical,
            ): List<Double> = exactElevationLabelValues(context.ranges, position)

            override fun getLineValues(
                context: com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext,
                axisHeight: Float,
                maxLabelHeight: Float,
                position: Axis.Position.Vertical,
            ): List<Double> = exactElevationLabelValues(context.ranges, position)

            override fun getTopLayerMargin(
                context: com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext,
                verticalLabelPosition: com.patrykandpatrick.vico.compose.common.Position.Vertical,
                maxLabelHeight: Float,
                maxLineThickness: Float,
            ): Float = delegate.getTopLayerMargin(
                context,
                verticalLabelPosition,
                maxLabelHeight,
                maxLineThickness,
            )

            override fun getBottomLayerMargin(
                context: com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext,
                verticalLabelPosition: com.patrykandpatrick.vico.compose.common.Position.Vertical,
                maxLabelHeight: Float,
                maxLineThickness: Float,
            ): Float = delegate.getBottomLayerMargin(
                context,
                verticalLabelPosition,
                maxLabelHeight,
                maxLineThickness,
            )
        }
    }
}

private fun exactElevationLabelValues(
    ranges: CartesianChartRanges,
    position: Axis.Position.Vertical,
): List<Double> {
    val yRange = ranges.getYRange(position)
    val minY = yRange.minY
    val maxY = yRange.maxY
    if (minY == maxY) {
        return listOf(minY)
    }
    return listOf(minY, maxY)
}
