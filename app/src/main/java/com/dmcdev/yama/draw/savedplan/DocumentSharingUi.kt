package com.dmcdev.yama.draw.savedplan

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.cloud.GEOJSON_DOCUMENT_RESTRICTION_COPY
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMember
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMemberUser
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentMembersResponse
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentShareLink
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonSharingEntitlementPolicy
import com.dmcdev.yama.draw.cloud.GeoJsonSharingProFeature
import com.dmcdev.yama.draw.cloud.GeoJsonSharingServerRestriction
import com.dmcdev.yama.draw.cloud.GeoJsonUserSearchResult
import com.dmcdev.yama.draw.cloud.buildGeoJsonShareUrl
import com.dmcdev.yama.draw.cloud.geoJsonSharingServerRestriction
import com.dmcdev.yama.ui.PublishedAuthorSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds

private fun sharingActionFailureMessage(
    error: Throwable,
    isOwner: Boolean,
    feature: GeoJsonSharingProFeature,
    onProFeatureRequired: (GeoJsonSharingProFeature) -> Unit,
    fallbackMessage: String,
): String? {
    val restriction = error.geoJsonSharingServerRestriction()
    val matchesFeature = when (feature) {
        GeoJsonSharingProFeature.DIRECT_SHARING ->
            restriction == GeoJsonSharingServerRestriction.MEMBER_LIMIT_REACHED

        GeoJsonSharingProFeature.SHARE_LINKS ->
            restriction == GeoJsonSharingServerRestriction.PRO_REQUIRED
    }
    if (!matchesFeature) return error.message ?: fallbackMessage
    if (isOwner) {
        onProFeatureRequired(feature)
        return null
    }
    return when (feature) {
        GeoJsonSharingProFeature.DIRECT_SHARING ->
            "The plan owner needs Pro to share with more than one person."

        GeoJsonSharingProFeature.SHARE_LINKS ->
            "The plan owner needs Pro to create or edit share links."
    }
}

private enum class ShareLinkExpiryOption(
    val label: String,
    val days: Long?,
) {
    NONE("No expiry", null),
    ONE_DAY("1 day", 1),
    SEVEN_DAYS("7 days", 7),
    CUSTOM("Custom", null),
}

@Composable
fun GeoJsonSharingSection(
    documentId: String,
    currentUserId: String,
    dataSource: GeoJsonSharingCloudDataSource,
    avatarUrlForPath: (String?) -> String?,
    currentUserHasActivePro: Boolean = false,
    onProFeatureRequired: (GeoJsonSharingProFeature) -> Unit = {},
    onLeftPlan: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var roster by remember(documentId) { mutableStateOf<GeoJsonDocumentMembersResponse?>(null) }
    var isLoading by remember(documentId) { mutableStateOf(true) }
    var errorMessage by remember(documentId) { mutableStateOf<String?>(null) }
    var query by remember(documentId) { mutableStateOf("") }
    var searchResults by remember(documentId) {
        mutableStateOf<List<GeoJsonUserSearchResult>>(emptyList())
    }
    var completedSearchQuery by remember(documentId) { mutableStateOf("") }
    var isSearching by remember(documentId) { mutableStateOf(false) }
    var editingMember by remember(documentId) { mutableStateOf<GeoJsonDocumentMember?>(null) }
    var addingUser by remember(documentId) { mutableStateOf<GeoJsonUserSearchResult?>(null) }
    var showAddPeople by remember(documentId) { mutableStateOf(false) }
    var actionRunning by remember(documentId) { mutableStateOf(false) }
    var shareLinks by remember(documentId) {
        mutableStateOf<List<GeoJsonDocumentShareLink>>(emptyList())
    }
    var shareLinksLoading by remember(documentId) { mutableStateOf(false) }
    var showCreateShareLink by remember(documentId) { mutableStateOf(false) }
    var createdShareUrl by rememberSaveable(documentId) { mutableStateOf<String?>(null) }
    var pendingRevokeLink by remember(documentId) {
        mutableStateOf<GeoJsonDocumentShareLink?>(null)
    }
    var editingShareLink by remember(documentId) {
        mutableStateOf<GeoJsonDocumentShareLink?>(null)
    }
    var expandedShareLinkMenuId by remember(documentId) { mutableStateOf<String?>(null) }

    suspend fun loadRoster() {
        isLoading = true
        errorMessage = null
        runCatching { dataSource.listDocumentMembers(documentId) }
            .onSuccess { roster = it }
            .onFailure { errorMessage = it.message ?: "Couldn't load sharing details." }
        isLoading = false
    }

    suspend fun loadShareLinks() {
        shareLinksLoading = true
        runCatching { dataSource.listDocumentShareLinks(documentId) }
            .onSuccess { shareLinks = it }
            .onFailure { errorMessage = it.message ?: "Couldn't load share links." }
        shareLinksLoading = false
    }

    fun refreshRoster() {
        scope.launch { loadRoster() }
    }

    LaunchedEffect(documentId) {
        loadRoster()
    }

    val currentRoster = roster
    val isOwner = currentRoster?.owner?.userId == currentUserId
    val currentMember = currentRoster?.members?.firstOrNull { it.user.userId == currentUserId }
    val canManage = isOwner || currentMember?.permission?.canManageSharing == true
    val directAddRequiresPro = currentRoster?.let { response ->
        GeoJsonSharingEntitlementPolicy.requiresProToAddMember(
            isOwner = isOwner,
            currentUserHasActivePro = currentUserHasActivePro,
            directMemberCount = response.members.size,
        )
    } ?: false
    val shareLinkMutationRequiresPro =
        GeoJsonSharingEntitlementPolicy.requiresProForShareLinkMutation(
            isOwner = isOwner,
            currentUserHasActivePro = currentUserHasActivePro,
        )
    val excludedUserIds = currentRoster?.let { response ->
        buildSet {
            add(response.owner.userId)
            response.members.forEach { add(it.user.userId) }
        }
    }.orEmpty()

    LaunchedEffect(documentId, canManage) {
        if (canManage) {
            loadShareLinks()
        } else {
            shareLinks = emptyList()
        }
    }

    LaunchedEffect(query, excludedUserIds, showAddPeople) {
        val normalized = query.trim()
        searchResults = emptyList()
        completedSearchQuery = ""
        isSearching = false
        if (!canManage || !showAddPeople || normalized.length < 3) return@LaunchedEffect
        delay(600.milliseconds)
        isSearching = true
        runCatching { dataSource.searchUsers(normalized) }
            .onSuccess { results ->
                searchResults = results.filterNot { it.userId in excludedUserIds }
                completedSearchQuery = normalized.lowercase()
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
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }

        errorMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(
                onClick = {
                    errorMessage = null
                    scope.launch {
                        loadRoster()
                        if (canManage) loadShareLinks()
                    }
                },
            ) {
                Text("Retry")
            }
        }

        currentRoster?.let { response ->
            Text(
                text = "Direct",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!isOwner) {
                GeoJsonOwnerIdentityRow(
                    owner = response.owner,
                    avatarUrlForPath = avatarUrlForPath,
                )
            }

            GeoJsonDocumentPermission.entries.reversed().forEach { permission ->
                response.members
                    .filter { it.permission == permission }
                    .sortedBy {
                        it.user.displayName?.lowercase()
                            ?: it.user.username?.lowercase()
                            ?: it.user.email?.lowercase()
                            ?: it.user.userId.lowercase()
                    }
                    .forEach { member ->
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

            if (canManage) {
                Spacer(modifier = Modifier.size(2.dp))
                TextButton(
                    enabled = !actionRunning,
                    onClick = {
                        if (directAddRequiresPro) {
                            onProFeatureRequired(GeoJsonSharingProFeature.DIRECT_SHARING)
                        } else {
                            query = ""
                            searchResults = emptyList()
                            errorMessage = null
                            showAddPeople = true
                        }
                    },
                ) {
                    Text("Add")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Link",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (shareLinksLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
                shareLinks.forEach { link ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                link.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                            )
                            Text(
                                "${link.permission.label} · ${formatShareLinkExpiry(link.expiresAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        androidx.compose.foundation.layout.Box {
                            IconButton(
                                enabled = !actionRunning,
                                onClick = { expandedShareLinkMenuId = link.id },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Share link actions",
                                )
                            }
                            DropdownMenu(
                                expanded = expandedShareLinkMenuId == link.id,
                                onDismissRequest = { expandedShareLinkMenuId = null },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Copy link") },
                                    onClick = {
                                        expandedShareLinkMenuId = null
                                        if (shareLinkMutationRequiresPro) {
                                            onProFeatureRequired(GeoJsonSharingProFeature.SHARE_LINKS)
                                        } else {
                                            copyText(
                                                context,
                                                buildGeoJsonShareUrl(documentId, link.token)
                                            )
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Share link") },
                                    onClick = {
                                        expandedShareLinkMenuId = null
                                        if (shareLinkMutationRequiresPro) {
                                            onProFeatureRequired(GeoJsonSharingProFeature.SHARE_LINKS)
                                        } else {
                                            shareText(
                                                context,
                                                buildGeoJsonShareUrl(documentId, link.token)
                                            )
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Edit") },
                                    onClick = {
                                        expandedShareLinkMenuId = null
                                        if (shareLinkMutationRequiresPro) {
                                            onProFeatureRequired(GeoJsonSharingProFeature.SHARE_LINKS)
                                        } else {
                                            editingShareLink = link
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Revoke",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        expandedShareLinkMenuId = null
                                        pendingRevokeLink = link
                                    },
                                )
                            }
                        }
                    }
                }
                TextButton(
                    enabled = !actionRunning,
                    onClick = {
                        if (shareLinkMutationRequiresPro) {
                            onProFeatureRequired(GeoJsonSharingProFeature.SHARE_LINKS)
                        } else {
                            errorMessage = null
                            showCreateShareLink = true
                        }
                    },
                ) {
                    Text("Create link")
                }
            }

            if (!isOwner) {
                TextButton(
                    enabled = !actionRunning,
                    onClick = {
                        scope.launch {
                            actionRunning = true
                            runCatching {
                                dataSource.deleteDocumentMember(documentId, currentUserId)
                            }.onSuccess {
                                onLeftPlan()
                            }.onFailure {
                                errorMessage = it.message ?: "Couldn't leave this plan."
                            }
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
                                email = if (result.username == null) {
                                    completedSearchQuery.takeIf { it.isNotBlank() }
                                } else {
                                    null
                                },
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
            title = "Add ${
                candidate.displayName
                    ?: candidate.username?.let { "@$it" }
                    ?: completedSearchQuery.takeIf { it.isNotBlank() }
                    ?: "Yama user"
            }",
            initialPermission = GeoJsonDocumentPermission.VIEWER,
            initialRestrictions = emptySet(),
            includeRemove = false,
            actionRunning = actionRunning,
            onDismiss = {
                addingUser = null
                query = ""
                searchResults = emptyList()
            },
            onPermission = { permission, restrictions ->
                scope.launch {
                    actionRunning = true
                    runCatching {
                        dataSource.putDocumentMember(
                            documentId = documentId,
                            userId = candidate.userId,
                            permission = permission,
                            restrictions = restrictions,
                        )
                    }.onSuccess {
                        addingUser = null
                        query = ""
                        searchResults = emptyList()
                        refreshRoster()
                    }.onFailure { error ->
                        addingUser = null
                        errorMessage = sharingActionFailureMessage(
                            error, isOwner, GeoJsonSharingProFeature.DIRECT_SHARING,
                            onProFeatureRequired, "Couldn't add this member.",
                        )
                    }
                    actionRunning = false
                }
            },
            onRemove = {},
        )
    }

    editingMember?.let { member ->
        PermissionPickerDialog(
            title = member.user.displayName
                ?: member.user.username?.let { "@$it" }
                ?: member.user.email
                ?: "Yama user",
            initialPermission = member.permission,
            initialRestrictions = member.restrictions,
            includeRemove = true,
            actionRunning = actionRunning,
            onDismiss = { editingMember = null },
            onPermission = { permission, restrictions ->
                scope.launch {
                    actionRunning = true
                    runCatching {
                        dataSource.putDocumentMember(
                            documentId = documentId,
                            userId = member.user.userId,
                            permission = permission,
                            restrictions = restrictions,
                        )
                    }.onSuccess {
                        editingMember = null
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

    if (showCreateShareLink) {
        CreateShareLinkDialog(
            actionRunning = actionRunning,
            onDismiss = { showCreateShareLink = false },
            onCreate = { name, permission, restrictions, expiry, customExpiryDate ->
                scope.launch {
                    actionRunning = true
                    val expiresAt = resolveShareLinkExpiresAt(expiry, customExpiryDate)
                    runCatching {
                        dataSource.createDocumentShareLink(
                            documentId = documentId,
                            name = name,
                            permission = permission,
                            expiresAt = expiresAt,
                            restrictions = restrictions,
                        )
                    }.onSuccess { response ->
                        showCreateShareLink = false
                        createdShareUrl = buildGeoJsonShareUrl(documentId, response.token)
                        loadShareLinks()
                    }.onFailure { error ->
                        showCreateShareLink = false
                        errorMessage = sharingActionFailureMessage(
                            error, isOwner, GeoJsonSharingProFeature.SHARE_LINKS,
                            onProFeatureRequired, "Couldn't create share link.",
                        )
                    }
                    actionRunning = false
                }
            },
        )
    }

    editingShareLink?.let { link ->
        EditShareLinkDialog(
            link = link,
            actionRunning = actionRunning,
            onDismiss = { editingShareLink = null },
            onSave = { name, restrictions, expiry, customExpiryDate ->
                scope.launch {
                    actionRunning = true
                    runCatching {
                        dataSource.patchDocumentShareLink(
                            documentId = documentId,
                            linkId = link.id,
                            name = name,
                            expiresAt = resolveEditedShareLinkExpiresAt(
                                link = link,
                                expiry = expiry,
                                customExpiryDate = customExpiryDate,
                            ),
                            restrictions = restrictions,
                        )
                    }.onSuccess { updated ->
                        shareLinks = shareLinks.map { existing ->
                            if (existing.id == updated.id) updated else existing
                        }
                        editingShareLink = null
                    }.onFailure { error ->
                        editingShareLink = null
                        errorMessage = sharingActionFailureMessage(
                            error, isOwner, GeoJsonSharingProFeature.SHARE_LINKS,
                            onProFeatureRequired, "Couldn't update share link.",
                        )
                    }
                    actionRunning = false
                }
            },
        )
    }

    pendingRevokeLink?.let { link ->
        AlertDialog(
            onDismissRequest = { pendingRevokeLink = null },
            title = { Text("Revoke share link?") },
            text = {
                Text("Anyone relying on this link will lose access after their app next validates it.")
            },
            confirmButton = {
                TextButton(
                    enabled = !actionRunning,
                    onClick = {
                        scope.launch {
                            actionRunning = true
                            runCatching {
                                dataSource.revokeDocumentShareLink(documentId, link.id)
                            }.onSuccess {
                                pendingRevokeLink = null
                                loadShareLinks()
                            }.onFailure {
                                pendingRevokeLink = null
                                errorMessage = it.message ?: "Couldn't revoke share link."
                            }
                            actionRunning = false
                        }
                    },
                ) {
                    Text("Revoke", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !actionRunning,
                    onClick = { pendingRevokeLink = null },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    createdShareUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { createdShareUrl = null },
            title = { Text("Share link created") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Copy or share this link now, or access it again later from Sharing.")
                    Text(
                        url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { createdShareUrl = null }) {
                    Text("Done")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            copyText(context, url)
                        },
                    ) {
                        Text("Copy link")
                    }
                    TextButton(
                        onClick = {
                            shareText(context, url)
                        },
                    ) {
                        Text("Share link")
                    }
                }
            },
        )
    }
}

@Composable
private fun CreateShareLinkDialog(
    actionRunning: Boolean,
    onDismiss: () -> Unit,
    onCreate: (
        String,
        GeoJsonDocumentPermission,
        Set<String>,
        ShareLinkExpiryOption,
        LocalDate,
    ) -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var permission by remember { mutableStateOf(GeoJsonDocumentPermission.VIEWER) }
    var restrictions by remember { mutableStateOf(emptySet<String>()) }
    var expiry by remember { mutableStateOf(ShareLinkExpiryOption.NONE) }
    var customExpiryDate by remember {
        mutableStateOf(LocalDate.now().plusDays(30))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create share link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Name") },
                    supportingText = { Text("${name.length}/50") },
                )
                Text(
                    "Permission",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    GeoJsonDocumentPermission.VIEWER,
                    GeoJsonDocumentPermission.EDITOR,
                ).forEach { option ->
                    SelectionRow(
                        selected = permission == option,
                        label = option.label,
                        enabled = !actionRunning,
                        onClick = { permission = option },
                    )
                }
                Text(
                    "Restrictions",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RestrictionRow(
                    checked = GEOJSON_DOCUMENT_RESTRICTION_COPY in restrictions,
                    enabled = !actionRunning,
                    onCheckedChange = { checked ->
                        restrictions = if (checked) {
                            restrictions + GEOJSON_DOCUMENT_RESTRICTION_COPY
                        } else {
                            restrictions - GEOJSON_DOCUMENT_RESTRICTION_COPY
                        }
                    },
                )
                Text(
                    "Expiry",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ShareLinkExpiryOption.entries.forEach { option ->
                    SelectionRow(
                        selected = expiry == option,
                        label = option.label,
                        enabled = !actionRunning,
                        onClick = { expiry = option },
                    )
                }
                if (expiry == ShareLinkExpiryOption.CUSTOM) {
                    OutlinedButton(
                        enabled = !actionRunning,
                        onClick = {
                            showShareLinkDatePicker(
                                context = context,
                                initialDate = customExpiryDate,
                                onDateSelected = { customExpiryDate = it },
                            )
                        },
                    ) {
                        Text(
                            "Expiry date: " + customExpiryDate.format(
                                DateTimeFormatter.ofPattern("d MMM yyyy"),
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !actionRunning && name.trim().isNotEmpty(),
                onClick = {
                    onCreate(name.trim(), permission, restrictions, expiry, customExpiryDate)
                },
            ) {
                Text("Create")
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

@Composable
private fun EditShareLinkDialog(
    link: GeoJsonDocumentShareLink,
    actionRunning: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Set<String>, ShareLinkExpiryOption, LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val existingExpiryDate = remember(link.id, link.expiresAt) {
        parseShareLinkExpiryDate(link.expiresAt)
    }
    var name by remember(link.id, link.name) { mutableStateOf(link.name) }
    var restrictions by remember(link.id, link.restrictions) {
        mutableStateOf(link.restrictions)
    }
    var expiry by remember(link.id, link.expiresAt) {
        mutableStateOf(
            if (existingExpiryDate == null) ShareLinkExpiryOption.NONE
            else ShareLinkExpiryOption.CUSTOM,
        )
    }
    var customExpiryDate by remember(link.id, link.expiresAt) {
        val minimumDate = LocalDate.now().plusDays(1)
        mutableStateOf(maxOf(existingExpiryDate ?: LocalDate.now().plusDays(30), minimumDate))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit share link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Name") },
                    supportingText = { Text("${name.length}/50") },
                )
                Text(
                    "Permission",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    link.permission.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Restrictions",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RestrictionRow(
                    checked = GEOJSON_DOCUMENT_RESTRICTION_COPY in restrictions,
                    enabled = !actionRunning,
                    onCheckedChange = { checked ->
                        restrictions = if (checked) {
                            restrictions + GEOJSON_DOCUMENT_RESTRICTION_COPY
                        } else {
                            restrictions - GEOJSON_DOCUMENT_RESTRICTION_COPY
                        }
                    },
                )
                Text(
                    "Expiry",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ShareLinkExpiryOption.entries.forEach { option ->
                    SelectionRow(
                        selected = expiry == option,
                        label = option.label,
                        enabled = !actionRunning,
                        onClick = { expiry = option },
                    )
                }
                if (expiry == ShareLinkExpiryOption.CUSTOM) {
                    OutlinedButton(
                        enabled = !actionRunning,
                        onClick = {
                            showShareLinkDatePicker(
                                context = context,
                                initialDate = customExpiryDate,
                                onDateSelected = { customExpiryDate = it },
                            )
                        },
                    ) {
                        Text(
                            "Expiry date: " + customExpiryDate.format(
                                DateTimeFormatter.ofPattern("d MMM yyyy"),
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !actionRunning && name.trim().isNotEmpty(),
                onClick = { onSave(name.trim(), restrictions, expiry, customExpiryDate) },
            ) {
                Text("Save")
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

@Composable
private fun SelectionRow(
    selected: Boolean,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            enabled = enabled,
            onClick = onClick,
        )
        TextButton(
            enabled = enabled,
            onClick = onClick,
        ) {
            Text(label)
        }
    }
}

@Composable
private fun RestrictionRow(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
        TextButton(
            enabled = enabled,
            onClick = { onCheckedChange(!checked) },
        ) {
            Text("Copy / Export")
        }
    }
}

@Composable
internal fun GeoJsonOwnerIdentityRow(
    owner: GeoJsonDocumentMemberUser,
    avatarUrlForPath: (String?) -> String?,
) {
    SharingUserRow(
        user = owner,
        roleLabel = "Owner",
        avatarUrlForPath = avatarUrlForPath,
    )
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
        if (user.username != null) {
            PublishedAuthorSummary(
                displayName = user.displayName,
                username = user.username,
                avatarModel = avatarUrlForPath(user.avatarPath),
                secondaryText = user.username
                    .takeIf { user.displayName != null }
                    ?.let { "@$it" },
                modifier = Modifier.weight(1f),
                avatarSize = 40.dp,
                profileUserId = user.userId,
            )
        } else {
            ProfilelessSharingIdentity(
                label = user.email ?: "Yama user",
                modifier = Modifier.weight(1f),
            )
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
private fun ProfilelessSharingIdentity(
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
        )
    }
}

@Composable
private fun PermissionPickerDialog(
    title: String,
    initialPermission: GeoJsonDocumentPermission,
    initialRestrictions: Set<String>,
    includeRemove: Boolean,
    actionRunning: Boolean,
    onDismiss: () -> Unit,
    onPermission: (GeoJsonDocumentPermission, Set<String>) -> Unit,
    onRemove: () -> Unit,
) {
    var selectedPermission by remember(title, initialPermission) {
        mutableStateOf(initialPermission)
    }
    var selectedRestrictions by remember(title, initialRestrictions) {
        mutableStateOf(initialRestrictions)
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
                    SelectionRow(
                        selected = selectedPermission == permission,
                        label = permission.label,
                        enabled = !actionRunning,
                        onClick = { selectedPermission = permission },
                    )
                }
                Text(
                    text = "Restrictions",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RestrictionRow(
                    checked = GEOJSON_DOCUMENT_RESTRICTION_COPY in selectedRestrictions,
                    enabled = !actionRunning,
                    onCheckedChange = { checked ->
                        selectedRestrictions = if (checked) {
                            selectedRestrictions + GEOJSON_DOCUMENT_RESTRICTION_COPY
                        } else {
                            selectedRestrictions - GEOJSON_DOCUMENT_RESTRICTION_COPY
                        }
                    },
                )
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
                onClick = { onPermission(selectedPermission, selectedRestrictions) },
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

private fun resolveEditedShareLinkExpiresAt(
    link: GeoJsonDocumentShareLink,
    expiry: ShareLinkExpiryOption,
    customExpiryDate: LocalDate,
): String? {
    if (expiry == ShareLinkExpiryOption.CUSTOM &&
        parseShareLinkExpiryDate(link.expiresAt) == customExpiryDate
    ) {
        return link.expiresAt
    }
    return resolveShareLinkExpiresAt(expiry, customExpiryDate)
}

private fun resolveShareLinkExpiresAt(
    expiry: ShareLinkExpiryOption,
    customExpiryDate: LocalDate,
): String? = expiry.days?.let { days ->
    OffsetDateTime.now().plusDays(days).toString()
} ?: if (expiry == ShareLinkExpiryOption.CUSTOM) {
    customExpiryDate
        .atTime(LocalTime.of(23, 59, 59))
        .atZone(ZoneId.systemDefault())
        .toOffsetDateTime()
        .toString()
} else {
    null
}

private fun parseShareLinkExpiryDate(expiresAt: String?): LocalDate? {
    if (expiresAt.isNullOrBlank()) return null
    return runCatching {
        OffsetDateTime.parse(expiresAt)
            .atZoneSameInstant(ZoneId.systemDefault())
            .toLocalDate()
    }.getOrNull()
}

private fun showShareLinkDatePicker(
    context: Context,
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
) {
    val minimumDate = LocalDate.now().plusDays(1)
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            onDateSelected(LocalDate.of(year, month + 1, dayOfMonth))
        },
        initialDate.year,
        initialDate.monthValue - 1,
        initialDate.dayOfMonth,
    ).apply {
        datePicker.minDate = minimumDate
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }.show()
}

private fun formatShareLinkExpiry(expiresAt: String?): String {
    if (expiresAt.isNullOrBlank()) return "No expiry"
    return runCatching {
        val date = OffsetDateTime.parse(expiresAt)
            .atZoneSameInstant(ZoneId.systemDefault())
            .toLocalDate()
        "Expires " + date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
    }.getOrDefault("Expires ${expiresAt.trim()}")
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Yama share link", text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
    }
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(intent, "Share Yama plan"))
}
