package com.dmcdev.yama.map.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.record.RecordedRouteStatsContent
import com.dmcdev.yama.ui.DialogStatsSection
import com.dmcdev.yama.ui.PaletteTextButton

private val RecordingInfoStatsPlaceholderMinHeight = 160.dp

@Composable
internal fun RecordingInfoStatsFooter(
    state: RecordingInfoStatsState,
    onLoad: () -> Unit,
) {
    DialogStatsSection(title = "Stats") {
        when (state) {
            RecordingInfoStatsState.Unloaded -> {
                RecordingInfoStatsPlaceholder {
                    PaletteTextButton(onClick = onLoad) {
                        Text("Load")
                    }
                }
            }

            RecordingInfoStatsState.Loading -> {
                RecordingInfoStatsPlaceholder {
                    Text(
                        text = "Loading stats...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PaletteTextButton(
                        onClick = onLoad,
                        enabled = false,
                    ) {
                        Text("Load")
                    }
                }
            }

            is RecordingInfoStatsState.Loaded -> {
                RecordedRouteStatsContent(
                    recordedDurationMillis = state.recordedDurationMillis,
                    stats = state.stats,
                    elevationProfile = state.elevationProfile,
                )
            }

            RecordingInfoStatsState.Failed -> {
                RecordingInfoStatsPlaceholder {
                    Text(
                        text = "Couldn't load stats.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    PaletteTextButton(onClick = onLoad) {
                        Text("Load")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingInfoStatsPlaceholder(
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RecordingInfoStatsPlaceholderMinHeight),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}
