package com.dmcdev.yama.community

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentDetail
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedListQuery
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedReportReason
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedReportRequest
import com.dmcdev.yama.draw.cloud.PublishedGeoJsonApi
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.OffsetDateTime
import java.util.Date

private data class CommunityListState(
    val items: List<CommunityListItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

private data class CommunityInfoSheetState(
    val slug: String,
    val isLoading: Boolean = true,
    val detail: GeoJsonPublishedDocumentDetail? = null,
    val errorMessage: String? = null,
)

private data class CommunityReportDialogState(
    val slug: String,
    val title: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunityRoute(
    userId: String?,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegionItem?,
    publishedGeoJsonApi: PublishedGeoJsonApi,
    canvasRepository: CanvasRepository,
    onOpenPublishedDocumentRequested: (PendingCommunityMapOpenRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentRegionFilter = remember(onlineRegion, offlineRegion) {
        resolveCommunityRegionFilter(onlineRegion, offlineRegion)
    }

    var listState by remember { mutableStateOf(CommunityListState(isLoading = true)) }
    var titleQuery by rememberSaveable { mutableStateOf("") }
    var useRegionFilter by rememberSaveable { mutableStateOf(true) }
    var pagination by rememberSaveable {
        mutableStateOf(CommunityPaginationState())
    }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var nextOpenRequestToken by remember { mutableIntStateOf(1) }
    var infoSheetState by remember { mutableStateOf<CommunityInfoSheetState?>(null) }
    var reportDialogState by remember { mutableStateOf<CommunityReportDialogState?>(null) }
    var selectedReportReason by rememberSaveable {
        mutableStateOf(GeoJsonPublishedReportReason.SPAM)
    }
    var reportDetails by rememberSaveable { mutableStateOf("") }
    var isSubmittingReport by remember { mutableStateOf(false) }
    var activeActionSlug by remember { mutableStateOf<String?>(null) }

    val effectiveRegionFilter = currentRegionFilter.takeIf { useRegionFilter }

    LaunchedEffect(currentRegionFilter?.regionId) {
        if (useRegionFilter) {
            pagination = pagination.copy(offset = 0)
        }
    }

    LaunchedEffect(userId, titleQuery, effectiveRegionFilter, pagination, refreshNonce) {
        if (userId.isNullOrBlank()) {
            listState = CommunityListState()
            return@LaunchedEffect
        }
        val previousItems = listState.items
        listState = listState.copy(
            isLoading = true,
            errorMessage = null,
        )
        val loadResult = runCatching {
            withContext(Dispatchers.IO) {
                publishedGeoJsonApi.listPublishedDocuments(
                    GeoJsonPublishedListQuery(
                        title = titleQuery.trim().ifBlank { null },
                        bbox = effectiveRegionFilter?.bbox,
                        limit = pagination.limit,
                        offset = pagination.offset,
                    ),
                )
            }
        }
        loadResult.onSuccess { response ->
            listState = CommunityListState(
                items = response.documents.map { it.toCommunityListItem() },
                isLoading = false,
                errorMessage = null,
            )
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to load community documents.", error)
            listState = CommunityListState(
                items = previousItems,
                isLoading = false,
                errorMessage = "Couldn't load community plans right now.",
            )
        }
    }

    fun refreshCommunity() {
        refreshNonce += 1
    }

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun resetReportDialog(state: CommunityReportDialogState? = null) {
        reportDialogState = state
        selectedReportReason = GeoJsonPublishedReportReason.SPAM
        reportDetails = ""
        isSubmittingReport = false
    }

    suspend fun loadDetail(slug: String): GeoJsonPublishedDocumentDetail =
        withContext(Dispatchers.IO) {
            publishedGeoJsonApi.getPublishedDocument(slug)
        }

    fun openInfoSheet(slug: String) {
        infoSheetState = CommunityInfoSheetState(slug = slug)
        coroutineScope.launch {
            val result = runCatching { loadDetail(slug) }
            result.onSuccess { detail ->
                infoSheetState = CommunityInfoSheetState(
                    slug = slug,
                    isLoading = false,
                    detail = detail,
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to load community detail.", error)
                infoSheetState = CommunityInfoSheetState(
                    slug = slug,
                    isLoading = false,
                    errorMessage = error.message ?: "Couldn't load this plan right now.",
                )
            }
        }
    }

    fun savePublishedDocumentToLocal(slug: String) {
        val resolvedUserId = userId ?: return
        activeActionSlug = slug
        coroutineScope.launch {
            val result = runCatching {
                val detail = loadDetail(slug)
                val payload = parsePublishedCanvasPayload(detail)
                withContext(Dispatchers.IO) {
                    canvasRepository.saveCanvas(
                        userId = resolvedUserId,
                        regionId = payload.regionId,
                        canvasId = null,
                        name = payload.canvasName,
                        notes = payload.canvasNotes,
                        drawings = payload.drawings,
                    )
                }
            }
            activeActionSlug = null
            result.onSuccess {
                showToast("Saved local copy.")
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to save published plan locally.", error)
                showToast(error.message ?: "Couldn't save this plan right now.")
            }
        }
    }

    fun openPublishedDocumentOnMap(slug: String) {
        activeActionSlug = slug
        coroutineScope.launch {
            val result = runCatching {
                val detail = loadDetail(slug)
                val payload = parsePublishedCanvasPayload(detail)
                PendingCommunityMapOpenRequest(
                    requestToken = nextOpenRequestToken,
                    regionId = payload.regionId,
                    title = payload.canvasName,
                    notes = payload.canvasNotes,
                    drawings = payload.drawings,
                )
            }
            activeActionSlug = null
            result.onSuccess { request ->
                nextOpenRequestToken += 1
                onOpenPublishedDocumentRequested(request)
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to open published plan on map.", error)
                showToast(error.message ?: "Couldn't open this plan right now.")
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Community") },
                actions = {
                    TextButton(onClick = ::refreshCommunity, enabled = !listState.isLoading) {
                        Text("Refresh")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = titleQuery,
                onValueChange = {
                    titleQuery = it
                    pagination = pagination.copy(offset = 0)
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Title search") },
            )
            CommunityRegionFilterRow(
                currentRegionFilter = currentRegionFilter,
                useRegionFilter = useRegionFilter,
                onUseRegionFilterChange = {
                    useRegionFilter = it
                    pagination = pagination.copy(offset = 0)
                },
            )
            when {
                userId.isNullOrBlank() -> {
                    CommunityEmptyState(
                        message = "Sign in to browse community plans.",
                        modifier = Modifier.weight(1f),
                    )
                }

                listState.isLoading && listState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                listState.errorMessage != null && listState.items.isEmpty() -> {
                    CommunityErrorState(
                        message = requireNotNull(listState.errorMessage),
                        onRetry = ::refreshCommunity,
                        modifier = Modifier.weight(1f),
                    )
                }

                listState.items.isEmpty() -> {
                    CommunityEmptyState(
                        message = buildCommunityEmptyMessage(effectiveRegionFilter != null),
                        modifier = Modifier.weight(1f),
                    )
                }

                else -> {
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = listState.items,
                                key = CommunityListItem::slug,
                            ) { item ->
                                CommunityPlanCard(
                                    item = item,
                                    isActionInProgress = activeActionSlug == item.slug,
                                    onOpen = { openPublishedDocumentOnMap(item.slug) },
                                    onInfo = { openInfoSheet(item.slug) },
                                    onSaveToLocal = { savePublishedDocumentToLocal(item.slug) },
                                    onReport = {
                                        resetReportDialog(
                                            CommunityReportDialogState(
                                                slug = item.slug,
                                                title = item.title,
                                            ),
                                        )
                                    },
                                )
                            }
                            item("community-pagination") {
                                CommunityPaginationRow(
                                    pagination = pagination,
                                    canLoadNext = listState.items.size >= pagination.limit,
                                    isLoading = listState.isLoading,
                                    onPrevious = { pagination = pagination.previous() },
                                    onNext = { pagination = pagination.next() },
                                )
                            }
                        }
                        if (listState.isLoading && listState.items.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }

    infoSheetState?.let { state ->
        CommunityInfoSheet(
            state = state,
            onDismiss = { infoSheetState = null },
            onRetry = { openInfoSheet(state.slug) },
        )
    }

    reportDialogState?.let { state ->
        CommunityReportDialog(
            title = state.title,
            selectedReason = selectedReportReason,
            details = reportDetails,
            isSubmitting = isSubmittingReport,
            onReasonSelected = { selectedReportReason = it },
            onDetailsChange = { reportDetails = it },
            onDismiss = { resetReportDialog() },
            onSubmit = {
                if (isSubmittingReport) return@CommunityReportDialog
                isSubmittingReport = true
                coroutineScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            publishedGeoJsonApi.reportPublishedDocument(
                                slug = state.slug,
                                requestBody = GeoJsonPublishedReportRequest(
                                    reason = selectedReportReason,
                                    details = reportDetails,
                                ),
                            )
                        }
                    }
                    isSubmittingReport = false
                    result.onSuccess {
                        resetReportDialog()
                        showToast("Report submitted.")
                    }.onFailure { error ->
                        Log.e(MAP_SCREEN_TAG, "Failed to submit published plan report.", error)
                        showToast(error.message ?: "Couldn't submit this report right now.")
                    }
                }
            },
        )
    }
}

@Composable
private fun CommunityRegionFilterRow(
    currentRegionFilter: CommunityRegionFilter?,
    useRegionFilter: Boolean,
    onUseRegionFilterChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Current region filter",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = currentRegionFilter?.label ?: "No active region available",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = useRegionFilter && currentRegionFilter != null,
            onCheckedChange = onUseRegionFilterChange,
            enabled = currentRegionFilter != null,
        )
    }
}

@Composable
private fun CommunityPlanCard(
    item: CommunityListItem,
    isActionInProgress: Boolean,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
    onSaveToLocal: () -> Unit,
    onReport: () -> Unit,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isActionInProgress, onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "Updated ${item.updatedAt.toDisplayDateTime()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isActionInProgress) {
                CircularProgressIndicator(modifier = Modifier.padding(top = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onInfo) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Published plan info",
                    )
                }
                IconButton(onClick = { isMenuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Published plan actions",
                    )
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { isMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Report") },
                        onClick = {
                            isMenuExpanded = false
                            onReport()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Save to local") },
                        onClick = {
                            isMenuExpanded = false
                            onSaveToLocal()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Info") },
                        onClick = {
                            isMenuExpanded = false
                            onInfo()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityPaginationRow(
    pagination: CommunityPaginationState,
    canLoadNext: Boolean,
    isLoading: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onPrevious,
            enabled = pagination.canLoadPrevious && !isLoading,
        ) {
            Text("Previous")
        }
        Text(
            text = "Page ${pagination.offset / pagination.limit + 1}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onNext,
            enabled = canLoadNext && !isLoading,
        ) {
            Text("Next")
        }
    }
}

@Composable
private fun CommunityEmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommunityErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommunityInfoSheet(
    state: CommunityInfoSheetState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Published plan info",
                style = MaterialTheme.typography.titleMedium,
            )
            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.errorMessage != null -> {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onRetry) {
                        Text("Retry")
                    }
                }

                state.detail != null -> {
                    val detail = state.detail
                    CommunityInfoField("Title", detail.title)
                    HorizontalDivider()
                    CommunityInfoField(
                        "Description",
                        detail.description.ifBlank { "No description" },
                    )
                    HorizontalDivider()
                    CommunityInfoField(
                        "Visibility",
                        detail.visibility?.wireValue ?: "public",
                    )
                    HorizontalDivider()
                    CommunityInfoField("Slug", detail.slug)
                    detail.updatedAt?.let {
                        HorizontalDivider()
                        CommunityInfoField("Updated", it.toDisplayDateTime())
                    }
                    detail.createdAt?.let {
                        HorizontalDivider()
                        CommunityInfoField("Published", it.toDisplayDateTime())
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CommunityInfoField(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommunityReportDialog(
    title: String,
    selectedReason: GeoJsonPublishedReportReason,
    details: String,
    isSubmitting: Boolean,
    onReasonSelected: (GeoJsonPublishedReportReason) -> Unit,
    onDetailsChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report $title?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GeoJsonPublishedReportReason.entries.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onReasonSelected(reason) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { onReasonSelected(reason) },
                        )
                        Text(text = reason.wireValue.replaceFirstChar(Char::uppercaseChar))
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = onDetailsChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    label = { Text("Details (optional)") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit, enabled = !isSubmitting) {
                Text(if (isSubmitting) "Submitting..." else "Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        },
    )
}

private fun buildCommunityEmptyMessage(isRegionFiltered: Boolean): String = if (isRegionFiltered) {
    "No published plans match the current region filter."
} else {
    "No published plans match the current filters."
}

private fun String.toDisplayDateTime(): String = runCatching {
    DateFormat.getDateTimeInstance().format(Date.from(OffsetDateTime.parse(this).toInstant()))
}.getOrElse { this }
