package com.dmcdev.yama.map.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.map.featureTypel.CameraModeCustom
import com.dmcdev.yama.tutorial.MapTutorials
import com.dmcdev.yama.tutorial.tutorialTarget

@Composable
fun MapActionDock(
    dockOnLeft: Boolean,
    expanded: Boolean,
    canDraw: Boolean,
    canRecord: Boolean,
    canDownloadRegion: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onMainMenuClick: () -> Unit,
    onCanvasPickerClick: () -> Unit,
    onRecordingsClick: () -> Unit,
    onDrawClick: () -> Unit,
    onCollabPlanClick: () -> Unit,
    onRecordClick: () -> Unit,
    onDownloadRegionClick: () -> Unit,
    utilityButtons: @Composable ColumnScope.() -> Unit,
) {
    Column(
        horizontalAlignment = if (dockOnLeft) Alignment.Start else Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (expanded) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Menus",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(
                        modifier = Modifier.tutorialTarget(MapTutorials.mapMenuViewTarget),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DockActionButton(
                            icon = R.drawable.iconsearchlist,
                            label = "Main menu",
                            onClick = {
                                onMainMenuClick()
                                onExpandedChange(false)
                            },
                        )
                        DockActionButton(
                            icon = R.drawable.iconcanvasfolder,
                            label = "Plans",
                            enabled = canDraw,
                            onClick = {
                                onCanvasPickerClick()
                                onExpandedChange(false)
                            },
                        )
                        DockActionButton(
                            icon = R.drawable.iconrecord,
                            label = stringResource(R.string.route_recordings_dock_label),
                            enabled = canRecord,
                            onClick = {
                                if (canRecord) {
                                    onRecordingsClick()
                                }
                                onExpandedChange(false)
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tools",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(
                        modifier = Modifier.tutorialTarget(MapTutorials.mapMenuModesTarget),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DockActionButton(
                            icon = R.drawable.iconrecord,
                            label = stringResource(R.string.route_recording_dock_label),
                            enabled = canRecord,
                            onClick = {
                                if (canRecord) {
                                    onRecordClick()
                                }
                                onExpandedChange(false)
                            },
                        )
                        DockActionButton(
                            iconVector = Icons.Default.Edit,
                            label = "Plan",
                            enabled = canDraw,
                            onClick = {
                                if (canDraw) {
                                    onDrawClick()
                                }
                                onExpandedChange(false)
                            },
                        )
                        DockActionButton(
                            iconVector = Icons.Default.Edit,
                            label = "Collab Plan",
                            enabled = canDraw,
                            onClick = {
                                if (canDraw) {
                                    onCollabPlanClick()
                                }
                                onExpandedChange(false)
                            },
                        )
                    }
                    DockActionButton(
                        icon = R.drawable.icondownload,
                        label = "Download region",
                        enabled = canDownloadRegion,
                        onClick = {
                            onDownloadRegionClick()
                            onExpandedChange(false)
                        },
                    )
                }
            }
        }

        if (!expanded) {
            Column(
                horizontalAlignment = if (dockOnLeft) Alignment.Start else Alignment.End,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                utilityButtons()
            }
        }

        FloatingActionButton(
            onClick = { onExpandedChange(!expanded) },
            modifier = Modifier.tutorialTarget(MapTutorials.mapToolsTarget),
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Menu,
                contentDescription = if (expanded) "Close action dock" else "Open action dock",
            )
        }
    }
}

@Composable
private fun DockActionButton(
    label: String,
    icon: Int? = null,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val secondaryContentColor = MaterialTheme.colorScheme.onSecondary
    FloatingActionButton(
        onClick = { if (enabled) onClick() },
        modifier = Modifier.size(width = 180.dp, height = 44.dp),
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = if (enabled) secondaryContentColor else secondaryContentColor.copy(alpha = 0.45f),
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = label,
                    modifier = Modifier.requiredSize(18.dp),
                )
            } else if (icon != null) {
                Icon(
                    painter = painterResource(id = icon),
                    contentDescription = label,
                    modifier = Modifier.requiredSize(18.dp),
                )
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun OverlayVisibilityButton(
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val secondaryContentColor = MaterialTheme.colorScheme.onSecondary
    SmallFloatingActionButton(
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = if (enabled && isVisible) secondaryContentColor else secondaryContentColor.copy(
            alpha = 0.45f
        ),
    ) {
        Icon(
            imageVector = if (isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = if (isVisible) "Hide map overlays" else "Show map overlays",
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun UserLocationButton(
    cameraModeCustom: CameraModeCustom,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val image = painterResource(
        id = when (cameraModeCustom) {
            CameraModeCustom.NONE -> R.drawable.iconlocationoutline
            CameraModeCustom.TRACKING -> R.drawable.iconlocationfilled
            CameraModeCustom.TRACKING_COMPASS -> R.drawable.iconlocationlocked
        },
    )
    val secondaryContentColor = MaterialTheme.colorScheme.onSecondary
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor =
            if (cameraModeCustom == CameraModeCustom.NONE) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.primary
            },
        contentColor =
            if (cameraModeCustom == CameraModeCustom.NONE) {
                secondaryContentColor.copy(alpha = 0.45f)
            } else {
                Color.White
            },
    ) {
        Icon(
            painter = image,
            contentDescription = "Center on user location",
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun StopLineTrackingButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.icontoolline),
            contentDescription = "Stop line tracking",
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun LayerSelectButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.iconlayers),
            contentDescription = "Open map layers",
            modifier = Modifier.size(24.dp),
        )
    }
}
