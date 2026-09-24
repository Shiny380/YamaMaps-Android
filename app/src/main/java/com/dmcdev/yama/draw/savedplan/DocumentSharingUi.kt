package com.dmcdev.yama.draw.savedplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMember
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMemberUser
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMembersResponse
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonUserSearchResult
import com.dmcdev.yama.draw.cloud.isSharedPlan
import com.dmcdev.yama.draw.cloud.isSharedWith
import com.dmcdev.yama.profile.profileInitials
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    modifier: Modifier = Modifier,
) {
    Icon(
        imageVector = Icons.Default.Group,
        contentDescription = "Shared plan",
        modifier = modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun GeoJsonSharingSection(
    documentId: String,
    currentUserId: String,
    dataSource: GeoJsonSharingCloudDataSource,
    avatarUrlForPath: (String?) -> String?,
    onMembershipChanged: () -> Unit = {},
    onLeftPlan: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var roster by remember(documentId) { mutableStateOf<GeoJsonDocumentMembersResponse?>(null) }
    var isLoading by remember(documentId) { mutableStateOf(true) }
    var errorMessage by remember(documentId) { mutableStateOf<String?>(null) }
    var query by remember(documentId) { mutableStateOf("") }
    var searchResults by remember(documentId) { mutableStateOf<List<GeoJsonUserSearchResult>>(emptyList()) }
    var isSearching by remember(documentId) { mutableStateOf(false) }
    var editingMember by remember(documentId) { mutableStateOf<GeoJsonDocumentMember?>(null) }
    var addingUser by remember(documentId) { mutableStateOf<GeoJsonUserSearchResult?>(null) }
    var showAddPeople by remember(documentId) { mutableStateOf(false) }
    var actionRunning by remember(documentId) { mutableStateOf(false) }

    fun refreshRoster() {
        scope.launch {
            isLoading = true
            errorMessage = null
            runCatching { dataSource.listDocumentMembers(documentId) }
                .onSuccess { roster = it }
                .onFailure { errorMessage = it.message ?: "Couldn't load sharing details." }
            isLoading = false
        }
    }

    LaunchedEffect(documentId) {
        isLoading = true
        errorMessage = null
        runCatching { dataSource.listDocumentMembers(documentId) }
            .onSuccess { roster = it }
            .onFailure { errorMessage = it.message ?: "Couldn't load sharing details." }
        isLoading = false
    }

    val currentRoster = roster
    val isOwner = currentRoster?.owner?.userId == currentUserId
    val currentMember = currentRoster?.members?.firstOrNull { it.user.userId == currentUserId }
    val canManage = isOwner || currentMember?.permission?.canManageSharing == true
    val excludedUserIds = currentRoster?.let { response ->
        buildSet {
            add(response.owner.userId)
            response.members.forEach { add(it.user.userId) }
        }
    }.orEmpty()

    LaunchedEffect(query, excludedUserIds, showAddPeople) {
        val normalized = query.trim()
        searchResults = emptyList()
        isSearching = false
        if (!canManage || !showAddPeople || normalized.length < 3) return@LaunchedEffect
        delay(600)
        isSearching = true
        runCatching { dataSource.searchUsers(normalized) }
            .onSuccess { results ->
                searchResults = results.filterNot { it.userId in excludedUserIds }
            }
            .onFailure { errorMessage = it.message ?: "Couldn't search users." }
        isSearching = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Sharing", style = MaterialTheme.typography.titleMedium)
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }

        errorMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = ::refreshRoster) { Text("Retry") }
        }

        currentRoster?.let { response ->
            if (!isOwner) {
                SharingUserRow(
                    user = response.owner,
                    roleLabel = "Owner",
                    avatarUrlForPath = avatarUrlForPath,
                )
            }

            GeoJsonDocumentPermission.entries.reversed().forEach { permission ->
                val members = response.members
                    .filter { it.permission == permission }
                    .sortedBy { it.user.displayName?.lowercase() ?: it.user.username?.lowercase().orEmpty() }
                if (members.isNotEmpty()) {
                    Text(
                        text = permission.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    members.forEach { member ->
                        SharingUserRow(
                            user = member.user,
                            roleLabel = if (member.user.userId == currentUserId) {
                                "You · ${member.permission.label}"
                            } else {
                                member.permission.label
                            },
                            avatarUrlForPath = avatarUrlForPath,
                            onRoleClick = if (canManage && member.user.userId != currentUserId) {
                                { editingMember = member }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            if (canManage) {
                Spacer(modifier = Modifier.size(2.dp))
                TextButton(
                    enabled = !actionRunning,
                    onClick = {
                        query = ""
                        searchResults = emptyList()
                        errorMessage = null
                        showAddPeople = true
                    },
                ) {
                    Text("Add")
                }
            }

            if (!isOwner) {
                TextButton(
                    enabled = !actionRunning,
                    onClick = {
                        scope.launch {
                            actionRunning = true
                            runCatching { dataSource.deleteDocumentMember(documentId, currentUserId) }
                                .onSuccess {
                                    onMembershipChanged()
                                    onLeftPlan()
                                }
                                .onFailure { errorMessage = it.message ?: "Couldn't leave this plan." }
                            actionRunning = false
                        }
                    },
                ) {
                    Text("Leave plan", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showAddPeople) {
        AlertDialog(
            onDismissRequest = {
                showAddPeople = false
                query = ""
                searchResults = emptyList()
            },
            title = { Text("Add people") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Search people") },
                        supportingText = {
                            Text(
                                if (isSearching) {
                                    "Searching…"
                                } else {
                                    "Search by username, display name or email."
                                },
                            )
                        },
                    )
                    searchResults.forEach { result ->
                        SharingUserRow(
                            user = GeoJsonDocumentMemberUser(
                                userId = result.userId,
                                username = result.username,
                                displayName = result.displayName,
                                avatarPath = result.avatarPath,
                            ),
                            roleLabel = "Add",
                            avatarUrlForPath = avatarUrlForPath,
                            onRoleClick = {
                                showAddPeople = false
                                addingUser = result
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddPeople = false
                        query = ""
                        searchResults = emptyList()
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    addingUser?.let { candidate ->
        PermissionPickerDialog(
            title = "Add ${candidate.displayName ?: "@${candidate.username}"}",
            initialPermission = GeoJsonDocumentPermission.VIEWER,
            includeRemove = false,
            actionRunning = actionRunning,
            onDismiss = {
                addingUser = null
                query = ""
                searchResults = emptyList()
            },
            onPermission = { permission ->
                scope.launch {
                    actionRunning = true
                    runCatching {
                        dataSource.putDocumentMember(documentId, candidate.userId, permission)
                    }.onSuccess {
                        addingUser = null
                        query = ""
                        searchResults = emptyList()
                        onMembershipChanged()
                        refreshRoster()
                    }.onFailure {
                        addingUser = null
                        errorMessage = it.message ?: "Couldn't add this member."
                    }
                    actionRunning = false
                }
            },
            onRemove = {},
        )
    }

    editingMember?.let { member ->
        PermissionPickerDialog(
            title = member.user.displayName ?: member.user.username?.let { "@$it" } ?: "Member",
            initialPermission = member.permission,
            includeRemove = true,
            actionRunning = actionRunning,
            onDismiss = { editingMember = null },
            onPermission = { permission ->
                scope.launch {
                    actionRunning = true
                    runCatching {
                        dataSource.putDocumentMember(documentId, member.user.userId, permission)
                    }.onSuccess {
                        editingMember = null
                        onMembershipChanged()
                        refreshRoster()
                    }.onFailure {
                        editingMember = null
                        errorMessage = it.message ?: "Couldn't update this member."
                    }
                    actionRunning = false
                }
            },
            onRemove = {
                scope.launch {
                    actionRunning = true
                    runCatching {
                        dataSource.deleteDocumentMember(documentId, member.user.userId)
                    }.onSuccess {
                        editingMember = null
                        onMembershipChanged()
                        if (member.user.userId == currentUserId) onLeftPlan()
                        else refreshRoster()
                    }.onFailure {
                        editingMember = null
                        errorMessage = it.message ?: "Couldn't remove this member."
                    }
                    actionRunning = false
                }
            },
        )
    }
}

@Composable
private fun SharingUserRow(
    user: GeoJsonDocumentMemberUser,
    roleLabel: String,
    avatarUrlForPath: (String?) -> String?,
    onRoleClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SharingAvatar(
            model = avatarUrlForPath(user.avatarPath),
            fallback = user.displayName ?: user.username.orEmpty(),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName ?: user.username?.let { "@$it" } ?: "Yama user",
                style = MaterialTheme.typography.bodyMedium,
            )
            user.username?.takeIf { user.displayName != null }?.let {
                Text(
                    text = "@$it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onRoleClick != null) {
            TextButton(onClick = onRoleClick) { Text(roleLabel) }
        } else {
            Text(
                text = roleLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SharingAvatar(
    model: Any?,
    fallback: String,
) {
    Surface(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = profileInitials(fallback),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun PermissionPickerDialog(
    title: String,
    initialPermission: GeoJsonDocumentPermission,
    includeRemove: Boolean,
    actionRunning: Boolean,
    onDismiss: () -> Unit,
    onPermission: (GeoJsonDocumentPermission) -> Unit,
    onRemove: () -> Unit,
) {
    var selectedPermission by remember(title, initialPermission) {
        mutableStateOf(initialPermission)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Permission",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GeoJsonDocumentPermission.entries.forEach { permission ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedPermission == permission,
                            enabled = !actionRunning,
                            onClick = { selectedPermission = permission },
                        )
                        TextButton(
                            enabled = !actionRunning,
                            onClick = { selectedPermission = permission },
                        ) {
                            Text(permission.label)
                        }
                    }
                }
                if (includeRemove) {
                    TextButton(
                        enabled = !actionRunning,
                        onClick = onRemove,
                    ) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !actionRunning,
                onClick = { onPermission(selectedPermission) },
            ) {
                Text(if (includeRemove) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !actionRunning,
                onClick = onDismiss,
            ) {
                Text("Cancel")
            }
        },
    )
}
