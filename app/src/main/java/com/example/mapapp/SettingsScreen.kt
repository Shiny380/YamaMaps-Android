package com.example.mapapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mapapp.ui.theme.ActiveColorPreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier, topBar = {
            TopAppBar(title = { Text("Settings") })
        }) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            LazyColumn {
                item {
                    ListItem(
                        headlineContent = { Text("Main action button position") },
                        trailingContent = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FabPositionOption(
                                    label = "Left",
                                    selected = actionDockPosition == ActionDockPosition.BOTTOM_LEFT,
                                    onClick = {
                                        onActionDockPositionChange(ActionDockPosition.BOTTOM_LEFT)
                                    },
                                )
                                FabPositionOption(
                                    label = "Right",
                                    selected = actionDockPosition == ActionDockPosition.BOTTOM_RIGHT,
                                    onClick = {
                                        onActionDockPositionChange(ActionDockPosition.BOTTOM_RIGHT)
                                    },
                                )
                            }
                        },
                    )
                }
                item { Divider() }
                item {
                    ListItem(
                        headlineContent = { Text("Active button colour") },
                        supportingContent = {
                            Column {
                                Text("Also used as the app primary colour")
                                ActiveColorPreset.entries.forEach { preset ->
                                    FabPositionOption(
                                        label = preset.label,
                                        selected = activeColorPreset == preset,
                                        onClick = { onActiveColorPresetChange(preset) },
                                    )
                                }
                            }
                        },
                    )
                }
                item { Divider() }
                item {
                    ListItem(
                        headlineContent = { Text("Logout") },
                        modifier = Modifier.clickable(onClick = onSignOut),
                    )
                }
            }
        }
    }
}

@Composable
private fun FabPositionOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(min = 84.dp)
            .heightIn(min = 40.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
        )
        Text(text = label)
    }
}
