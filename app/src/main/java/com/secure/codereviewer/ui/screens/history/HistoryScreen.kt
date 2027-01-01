package com.secure.codereviewer.ui.screens.history

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.secure.codereviewer.data.HistoryEvents
import com.secure.codereviewer.data.api.RetrofitClient
import com.secure.codereviewer.ui.components.AnalysisHistoryItem
import com.secure.codereviewer.ui.screens.share.ShareCodeDialog
import com.secure.codereviewer.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Visibility toggles for HistoryScreen controls. Set any flag to false to hide it. */
private const val SHOW_SEARCH_BAR = true
private const val SHOW_SORT_CHIPS = false
private const val SHOW_FILTER_CHIPS = false
private const val SHOW_DATE_FILTER_CHIPS = true
private const val SHOW_EXACT_DATE_TIME = false
private const val SHOW_VERSIONS_BUTTON = false
private const val SHOW_SHARE_BUTTON = false
private const val SHOW_DELETE_BUTTON = true
private const val SHOW_CLEAR_ALL_BUTTON = true

/**
 * HistoryScreen:
 * A clean, professional log of past code analyses.
 * - Search by title or snippet keyword.
 * - Sort (Newest, Oldest, A-Z, Z-A, Versions) and filter (All, Optimized, Plain).
 * - Grouped version chains, share, and delete with confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onItemClick: (HistoryUiItem) -> Unit
) {
    val viewModel: HistoryViewModel = viewModel()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedSort by remember { mutableStateOf("Newest") }
    var selectedFilter by remember { mutableStateOf("All") }
    var selectedDateRange by remember { mutableStateOf("All Time") }
    val context = LocalContext.current
    var shareTarget by remember { mutableStateOf<HistoryUiItem?>(null) }
    var versionTarget by remember { mutableStateOf<HistoryUiItem?>(null) }
    var deleteTarget by remember { mutableStateOf<HistoryUiItem?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    // Group rows that belong to the same version chain (root id = parentId ?: id)
    // so each file appears ONCE showing its latest version.
    val groupedCounts by remember {
        derivedStateOf {
            viewModel.items.groupingBy { it.parentId ?: it.id }.eachCount()
        }
    }

    // Recomputed only when query, sort, filter, or list changes.
    val filteredItems by remember {
        derivedStateOf {
            val latestPerFile = viewModel.items
                .groupBy { it.parentId ?: it.id }
                .values
                .map { group -> group.maxWith(compareBy<HistoryUiItem>({ it.version }, { it.id })) }

            val byFilter = when (selectedFilter) {
                "Optimized" -> latestPerFile.filter { !it.optimizedCode.isNullOrBlank() }
                "Plain" -> latestPerFile.filter { it.optimizedCode.isNullOrBlank() }
                else -> latestPerFile
            }

            val nowMs = System.currentTimeMillis()
            val byDate = when (selectedDateRange) {
                "Today" -> {
                    val dayMs = 24L * 60L * 60L * 1000L
                    byFilter.filter { (nowMs - it.createdAtEpochMs) <= dayMs }
                }
                "7 Days" -> {
                    val weekMs = 7L * 24L * 60L * 60L * 1000L
                    byFilter.filter { (nowMs - it.createdAtEpochMs) <= weekMs }
                }
                "30 Days" -> {
                    val monthMs = 30L * 24L * 60L * 60L * 1000L
                    byFilter.filter { (nowMs - it.createdAtEpochMs) <= monthMs }
                }
                else -> byFilter
            }

            val q = query.trim()
            val byQuery = if (q.isBlank()) {
                byDate
            } else {
                byDate.filter { item ->
                    item.title.contains(q, ignoreCase = true) ||
                        item.inputCode.contains(q, ignoreCase = true)
                }
            }

            when (selectedSort) {
                "Oldest" -> byQuery.sortedBy { it.id }
                "A-Z" -> byQuery.sortedBy { it.title.lowercase() }
                "Z-A" -> byQuery.sortedByDescending { it.title.lowercase() }
                "Versions" -> byQuery.sortedByDescending { groupedCounts[it.parentId ?: it.id] ?: it.version }
                else -> byQuery.sortedByDescending { it.id }
            }
        }
    }

    val historyRevision by HistoryEvents.revision.collectAsState()
    LaunchedEffect(historyRevision) {
        viewModel.loadInitial()
    }

    // Infinite scroll: observe scroll position as a Flow instead of calling
    // loadMore() during composition (a side effect that ran on every recomposition).
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val nearEnd = info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
            nearEnd to info.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (nearEnd, _) -> nearEnd }
            .collect { viewModel.loadMore() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Analysis History",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = CppThemeTextPrimary
                    )
                },
                actions = {
                    if (SHOW_CLEAR_ALL_BUTTON && viewModel.items.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearAllDialog = true },
                            enabled = !viewModel.isLoading
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = "Clear all history",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.refresh() },
                        enabled = !viewModel.isLoading
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = if (viewModel.isLoading) CppThemeTextTertiary else CppThemeTextSecondary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CppThemeSurface,
                    titleContentColor = CppThemeTextPrimary
                )
            )
        },
        containerColor = CppThemeBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // Minimalist Search Input
            if (SHOW_SEARCH_BAR) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    placeholder = {
                        Text(
                            "Search reports or functions...",
                            color = CppThemeTextTertiary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = CppThemeTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CppThemeSurface,
                        unfocusedContainerColor = CppThemeSurface,
                        focusedBorderColor = CppThemePrimary,
                        unfocusedBorderColor = CppThemeDivider
                    ),
                    singleLine = true
                )
            }

            if (SHOW_SORT_CHIPS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Newest", "Oldest", "A-Z", "Z-A", "Versions").forEach { option ->
                        FilterChip(
                            selected = selectedSort == option,
                            onClick = { selectedSort = option },
                            label = { Text(option, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (SHOW_FILTER_CHIPS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("All", "Optimized", "Plain").forEach { option ->
                        FilterChip(
                            selected = selectedFilter == option,
                            onClick = { selectedFilter = option },
                            label = { Text(option, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (SHOW_DATE_FILTER_CHIPS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("All Time", "Today", "7 Days", "30 Days").forEach { option ->
                        FilterChip(
                            selected = selectedDateRange == option,
                            onClick = { selectedDateRange = option },
                            label = { Text(option, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                when {
                    viewModel.isLoading && viewModel.items.isEmpty() -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 60.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = CppThemePrimary, strokeWidth = 2.dp)
                            }
                        }
                    }
                    viewModel.errorMessage != null && viewModel.items.isEmpty() -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Unable to load history",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CppThemeTextPrimary
                                )
                                Text(
                                    text = viewModel.errorMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CppThemeTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = { viewModel.refresh() },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Retry", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    filteredItems.isEmpty() -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 60.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (query.isBlank()) "No reviews yet. Analyze code to save history." else "No matches found.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CppThemeTextSecondary
                                )
                            }
                        }
                    }
                    else -> {
                        if (viewModel.errorMessage != null) {
                            item {
                                Text(
                                    text = viewModel.errorMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CppThemeWarning,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            }
                        }
                        itemsIndexed(
                            items = filteredItems,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "history_row" }
                        ) { index, historyItem ->
                            val relativeTime = formatRelativeTime(historyItem.createdAtEpochMs)
                            val timeDisplay = if (SHOW_EXACT_DATE_TIME) {
                                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                                sdf.format(java.util.Date(historyItem.createdAtEpochMs))
                            } else {
                                relativeTime
                            }
                            val sourceLabel = historyItem.source?.replaceFirstChar { it.uppercase() } ?: "Android"
                            val verCount = groupedCounts[historyItem.parentId ?: historyItem.id] ?: 1
                            val versionLabel = if (verCount > 1) {
                                "v${historyItem.version} ($verCount versions)"
                            } else {
                                "v${historyItem.version}"
                            }

                            AnalysisHistoryItem(
                                name = historyItem.title,
                                date = "$versionLabel · $sourceLabel · $timeDisplay",
                                status = "Verified",
                                statusColor = CppThemeSuccess,
                                onClick = {
                                    if (verCount > 1) {
                                        versionTarget = historyItem
                                    } else {
                                        onItemClick(historyItem)
                                    }
                                },
                                onShare = if (SHOW_SHARE_BUTTON) ({ shareTarget = historyItem }) else null,
                                onVersions = if (SHOW_VERSIONS_BUTTON) ({ versionTarget = historyItem }) else null,
                                onDelete = if (SHOW_DELETE_BUTTON) ({ deleteTarget = historyItem }) else null
                            )

                            if (index < filteredItems.lastIndex) {
                                Divider(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    color = CppThemeDivider.copy(alpha = 0.6f)
                                )
                            }
                        }

                        if (viewModel.isLoading && viewModel.items.isNotEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    shareTarget?.let { target ->
        ShareCodeDialog(
            title = target.title,
            code = target.inputCode,
            explanation = target.explanation,
            commentedCode = target.commentedCode,
            onDismiss = { shareTarget = null },
            onSent = { name ->
                shareTarget = null
                Toast.makeText(context, "Shared with $name", Toast.LENGTH_SHORT).show()
            }
        )
    }

    versionTarget?.let { target ->
        HistoryVersionsDialog(
            entryId = target.id,
            title = target.title,
            onDismiss = { versionTarget = null },
            onOpenVersion = { entry ->
                versionTarget = null
                onItemClick(
                    HistoryUiItem(
                        id = entry.id,
                        title = entry.title?.trim()?.takeIf { it.isNotBlank() } ?: target.title,
                        version = entry.version,
                        parentId = entry.parent_id,
                        createdAtEpochMs = try {
                            java.time.OffsetDateTime.parse(entry.created_at).toInstant().toEpochMilli()
                        } catch (_: Exception) {
                            target.createdAtEpochMs
                        },
                        source = entry.source,
                        inputCode = entry.input_code,
                        commentedCode = entry.commented_code,
                        explanation = entry.explanation,
                        optimizedCode = entry.optimized_code,
                        optimizationVerified = entry.optimization_verified ?: false,
                        speedup = entry.speedup ?: 0.0,
                        optimizationNote = entry.optimization_note
                    )
                )
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete analysis?") },
            text = { Text("Remove \"${target.title}\" (v${target.version}) from history?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val res = RetrofitClient.api.deleteHistoryEntry(target.id)
                            if (res.isSuccessful) {
                                Toast.makeText(context, "Deleted", Toast.LENGTH_SHORT).show()
                                viewModel.refresh()
                            } else {
                                Toast.makeText(context, "Delete failed (${res.code()})", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Error", Toast.LENGTH_SHORT).show()
                        }
                        deleteTarget = null
                    }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear all history?") },
            text = { Text("This will permanently delete all of your saved analyses and versions.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val res = RetrofitClient.api.clearHistory()
                            if (res.isSuccessful) {
                                Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
                                viewModel.refresh()
                            } else {
                                Toast.makeText(context, "Clear failed (${res.code()})", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "Error", Toast.LENGTH_SHORT).show()
                        }
                        showClearAllDialog = false
                    }
                }) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Inspection sheet with side-by-side tabs: Explanation vs Commented Code
 */
@Composable
private fun HistoryInspectionSheet(
    item: HistoryUiItem,
    onOpenInEditor: () -> Unit,
    onClose: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Explanation", "Commented Code", "Raw Source")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.88f)
            .padding(bottom = 20.dp)
    ) {
        // Sheet Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = CppThemeTextPrimary
                )
                Text(
                    text = "ID: #${item.id} · ${formatRelativeTime(item.createdAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CppThemeTextSecondary
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = CppThemeTextSecondary)
            }
        }

        // Tab Row
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = CppThemeSurface,
            contentColor = CppThemePrimary,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = CppThemePrimary,
                    height = 2.5.dp
                )
            },
            divider = { Divider(color = CppThemeDivider) }
        ) {
            tabs.forEachIndexed { index, label ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selectedTab == index) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selectedTab == index) CppThemePrimary else CppThemeTextSecondary
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Semantic Explanation",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = CppThemeTextPrimary
                            )
                            HistoryCopyPill(textToCopy = item.explanation, label = "Copy")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = CppThemeSurfaceMuted,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, CppThemeDivider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.explanation.ifBlank { "No explanation recorded." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = CppThemeTextPrimary,
                                modifier = Modifier.padding(18.dp),
                                lineHeight = 24.sp
                            )
                        }
                    }
                }
                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Commented Source",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = CppThemeTextPrimary
                            )
                            HistoryCopyPill(textToCopy = item.commentedCode, label = "Copy Code")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = CppThemeEditorDark,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.commentedCode.ifBlank { "// No commented code" },
                                color = Color(0xFFE2E8F0),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier
                                    .padding(18.dp)
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Raw Input Code",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = CppThemeTextPrimary
                            )
                            HistoryCopyPill(textToCopy = item.inputCode, label = "Copy")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = CppThemeEditorDark,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.inputCode.ifBlank { "// No input code recorded" },
                                color = Color(0xFFE2E8F0),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier
                                    .padding(18.dp)
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Open in Editor Button
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = CppThemeSurface
        ) {
            Button(
                onClick = onOpenInEditor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CppThemePrimary,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open in IDE Editor", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HistoryCopyPill(textToCopy: String, label: String) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    OutlinedButton(
        onClick = {
            if (textToCopy.isNotBlank()) {
                clipboardManager.setText(AnnotatedString(textToCopy))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, CppThemeDivider),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CppThemeTextPrimary)
    ) {
        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp), tint = CppThemeTextSecondary)
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
    }
}

private fun formatRelativeTime(epochMs: Long): String {
    val diffMs = System.currentTimeMillis() - epochMs
    return when {
        diffMs < 60_000L -> "just now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m ago"
        diffMs < 86_400_000L -> "${diffMs / 3_600_000L}h ago"
        else -> "${diffMs / 86_400_000L}d ago"
    }
}
