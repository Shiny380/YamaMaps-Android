package com.dmcdev.yama.draw.savedplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.isSharedPlan
import com.dmcdev.yama.draw.cloud.isSharedWith

enum class PlanOwnershipFilter(val label: String) {
    ALL("All"),
    MINE("Mine"),
    SHARED("Shared"),
}

fun SavedCanvas.matchesPlanOwnershipFilter(filter: PlanOwnershipFilter): Boolean = when (filter) {
    PlanOwnershipFilter.ALL -> true
    PlanOwnershipFilter.MINE -> !isSharedPlan()
    PlanOwnershipFilter.SHARED -> isSharedPlan()
}

fun GeoJsonPrivateDocumentListItem.matchesPlanOwnershipFilter(
    filter: PlanOwnershipFilter,
    currentUserId: String?,
): Boolean = when (filter) {
    PlanOwnershipFilter.ALL -> true
    PlanOwnershipFilter.MINE -> !isSharedWith(currentUserId)
    PlanOwnershipFilter.SHARED -> isSharedWith(currentUserId)
}

@Composable
fun PlanOwnershipFilterChips(
    selected: PlanOwnershipFilter,
    onSelected: (PlanOwnershipFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlanOwnershipFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelected(filter) },
                label = { Text(filter.label) },
            )
        }
    }
}

@Composable
fun SharedPlanIndicator(
    permission: GeoJsonDocumentPermission,
    isLinkAccess: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isLinkAccess) Icons.Default.Link else Icons.Default.Group,
            contentDescription = if (isLinkAccess) "Shared via link" else "Shared directly",
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = permission.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
