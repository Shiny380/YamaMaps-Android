package com.dmcdev.yama.map.layer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dmcdev.yama.ColorScaleLegend
import com.dmcdev.yama.ColorScaleLegendItem
import com.dmcdev.yama.ColorWheelLegend
import com.dmcdev.yama.ColorWheelLegendItem
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.legendTextColor
import com.dmcdev.yama.parseLegendColor
import com.dmcdev.yama.selectFirstVisibleLegend
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class LayerGroupItem(
    val source: LayerGroup,
    val content: @Composable () -> Unit,
)

@Composable
fun VisibleLegendOverlay(visibleSourceLegends: List<TileSource>) {
    val legend = selectFirstVisibleLegend(visibleSourceLegends) ?: return

    Box(modifier = Modifier.fillMaxSize()) {
        when (legend) {
            is ColorScaleLegend -> ColorScaleLegendOverlay(
                legend = legend,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 16.dp),
            )

            is ColorWheelLegend -> ColorWheelLegendOverlay(
                legend = legend,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 16.dp),
            )
        }
    }
}

@Composable
private fun ColorScaleLegendOverlay(
    legend: ColorScaleLegend,
    modifier: Modifier = Modifier,
) {
    ColorScaleLegendColumn(
        items = legend.items,
        modifier = modifier,
    )
}

@Composable
private fun ColorScaleLegendColumn(
    items: List<ColorScaleLegendItem>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(6.dp)),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        items.forEach { item ->
            ColorScaleLegendSwatch(item = item)
        }
    }
}

@Composable
private fun ColorScaleLegendSwatch(
    item: ColorScaleLegendItem,
    modifier: Modifier = Modifier,
) {
    val fallbackColor = MaterialTheme.colorScheme.surfaceVariant
    val backgroundColor = remember(item.color, fallbackColor) {
        parseLegendColor(item.color) ?: fallbackColor
    }
    val contentColor = remember(backgroundColor) {
        legendTextColor(backgroundColor)
    }

    Box(
        modifier = modifier
            .size(30.dp)
            .background(color = backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = item.label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            lineHeight = 11.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun ColorWheelLegendOverlay(
    legend: ColorWheelLegend,
    modifier: Modifier = Modifier,
) {
    ColorWheelLegendContent(
        items = legend.items,
        modifier = modifier,
    )
}

@Composable
private fun ColorWheelLegendContent(
    items: List<ColorWheelLegendItem>,
    modifier: Modifier = Modifier,
) {
    val segments = remember(items) { buildColorWheelSegments(items) }
    val fallbackColor = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)

    BoxWithConstraints(
        modifier = modifier.size(96.dp),
        contentAlignment = Alignment.Center,
    ) {
        val sizePx = constraints.maxWidth.toFloat()
        val labelRadius = sizePx * 0.27f

        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            segments.forEach { segment ->
                val backgroundColor = parseLegendColor(segment.item.color) ?: fallbackColor
                drawArc(
                    color = backgroundColor,
                    startAngle = segment.startAngle,
                    sweepAngle = segment.sweepAngle,
                    useCenter = true,
                )
            }
            drawCircle(
                color = outlineColor,
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        segments.forEach { segment ->
            val backgroundColor = remember(segment.item.color, fallbackColor) {
                parseLegendColor(segment.item.color) ?: fallbackColor
            }
            val contentColor = remember(backgroundColor) {
                legendTextColor(backgroundColor)
            }
            val radians = Math.toRadians(segment.midAngle.toDouble())
            val offsetX = (cos(radians) * labelRadius).roundToInt()
            val offsetY = (sin(radians) * labelRadius).roundToInt()

            Text(
                text = segment.item.label,
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(offsetX, offsetY) },
            )
        }
    }
}

internal data class ColorWheelSegment(
    val item: ColorWheelLegendItem,
    val startAngle: Float,
    val sweepAngle: Float,
) {
    val midAngle: Float
        get() = startAngle + (sweepAngle / 2f)
}

internal fun buildColorWheelSegments(items: List<ColorWheelLegendItem>): List<ColorWheelSegment> {
    if (items.isEmpty()) return emptyList()

    val sweepAngle = 360f / items.size
    val startOffset = -90f - (sweepAngle / 2f)
    return items.mapIndexed { index, item ->
        ColorWheelSegment(
            item = item,
            startAngle = startOffset + (index * sweepAngle),
            sweepAngle = sweepAngle,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerSelection(
    items: List<LayerGroupItem>,
    sheetState: SheetState,
    onDismiss: () -> Unit = {},
    allowLayering: Boolean,
    onAllowLayeringChange: (Boolean) -> Unit,
    baseMaps: List<MapStyle>,
    selectedBaseMap: MapStyle?,
    baseMapSelectionEnabled: Boolean,
    onBaseMapSelected: (MapStyle) -> Unit,
) {
    val nonOverlapItems = remember(items) { items.filterNot { it.source.avoidOverlap } }
    val overlapItems = remember(items) { items.filter { it.source.avoidOverlap } }
    val hasOverlapItems = overlapItems.isNotEmpty()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text("Base Maps", style = MaterialTheme.typography.titleMedium)
            }
            items(baseMaps) { mapStyle ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = baseMapSelectionEnabled) {
                            onBaseMapSelected(mapStyle)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = mapStyle.id == selectedBaseMap?.id,
                        onClick = if (baseMapSelectionEnabled) {
                            { onBaseMapSelected(mapStyle) }
                        } else {
                            null
                        },
                    )
                    Text(text = mapStyle.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
            item {
                Text("Layers", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(nonOverlapItems) { _, item ->
                item.content()
            }
            if (nonOverlapItems.isNotEmpty() && overlapItems.isNotEmpty()) {
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }
            }
            if (hasOverlapItems) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = allowLayering,
                            onCheckedChange = onAllowLayeringChange,
                        )
                        Text(
                            text = "Allow layering",
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            itemsIndexed(overlapItems) { _, item ->
                item.content()
            }
        }
    }
}
