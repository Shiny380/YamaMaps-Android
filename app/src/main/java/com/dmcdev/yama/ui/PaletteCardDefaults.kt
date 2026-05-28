package com.dmcdev.yama.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

internal val PaletteCardShape: Shape = RoundedCornerShape(20.dp)

private const val PALETTE_CARD_SURFACE_ALPHA = 0.72f

@Composable
internal fun paletteCardColors(): CardColors = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = PALETTE_CARD_SURFACE_ALPHA),
)

@Composable
internal fun paletteCardElevation(): CardElevation = CardDefaults.cardElevation(
    defaultElevation = 0.dp,
)
