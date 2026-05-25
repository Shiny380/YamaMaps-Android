package com.dmcdev.yama.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal data class TextTabOption<T>(
    val value: T,
    val label: String,
)

internal inline fun <reified T : Enum<T>> resolveSavedEnumEntry(
    savedKey: String?,
    defaultValue: T,
): T = enumValues<T>().firstOrNull { it.name == savedKey } ?: defaultValue

@Composable
internal fun <T> TextTabbedSwitch(
    selectedValue: T,
    options: List<TextTabOption<T>>,
    onValueSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = selectedValue == option.value,
                onClick = { onValueSelected(option.value) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = options.size,
                ),
                label = { Text(option.label) },
            )
        }
    }
}
