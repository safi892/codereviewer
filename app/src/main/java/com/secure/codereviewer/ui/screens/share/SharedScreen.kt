package com.secure.codereviewer.ui.screens.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.ShareItem
import com.secure.codereviewer.data.api.ShareStats
import com.secure.codereviewer.data.repository.ShareRepository
import com.secure.codereviewer.ui.theme.CppThemeBackground
import com.secure.codereviewer.ui.theme.CppThemePrimary
import com.secure.codereviewer.ui.theme.CppThemePrimarySubtle
import com.secure.codereviewer.ui.theme.CppThemeTextPrimary
import com.secure.codereviewer.ui.theme.CppThemeTextTertiary
import kotlinx.coroutines.launch

/**
 * Shares in one direction. `sent = false`: code other users sent to me (tapping
 * marks it read). `sent = true`: code I sent to other users.
 * Both open in the Documentation screen. All data comes from the API;
 * this screen only renders it (list + the `/shares/stats` counts).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedScreen(
    onBack: () -> Unit,
    onOpen: (ShareItem) -> Unit,
    sent: Boolean = false,
    onEditAndSendBack: (ShareItem) -> Unit = {}
) {
    val repository = remember { ShareRepository() }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ShareItem>>(emptyList()) }
    var stats by remember { mutableStateOf<ShareStats?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var historyItem by remember { mutableStateOf<ShareItem?>(null) }

    LaunchedEffect(reloadKey, sent) {
        isLoading = items.isEmpty()
        errorMessage = null
        repository.stats().onSuccess { stats = it }
        (if (sent) repository.sent() else repository.inbox())
            .onSuccess { items = it.items }
            .onFailure { errorMessage = it.message ?: "Failed to load shared code" }
        isLoading = false
    }

    Scaffold(
        containerColor = CppThemeBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (sent) "Shared by me" else "Shared with me",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CppThemeTextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = CppThemeTextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { reloadKey += 1 }, enabled = !isLoading) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                stats?.let { ShareStatsHeader(it) }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                errorMessage != null && items.isEmpty() -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        errorMessage ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { reloadKey += 1 }) {
                        Text("Try again")
                    }
                }

                items.isEmpty() -> EmptyShares(sent = sent)

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
                ) {
                    errorMessage?.let { message ->
                        item {
                            Text(
                                message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    items(items, key = { it.id }) { item ->
                        ShareCard(
                            item = item,
                            sent = sent,
                            onEditAndSendBack = { onEditAndSendBack(item) },
                            onViewHistory = { historyItem = item },
                            onOpen = {
                                scope.launch {
                                    if (!sent) {
                                        // Best effort: opening should not wait on the read receipt.
                                        // Sent items belong to the recipient's read_at; never mark them.
                                        runCatching { repository.markRead(item.id) }
                                        items = items.map {
                                            if (it.id == item.id) it.copy(readAt = "read") else it
                                        }
                                    }
                                    onOpen(item)
                                }
                            },
                            onDelete = {
                                scope.launch {
                                    repository.delete(item.id)
                                        .onSuccess { items = items.filterNot { it.id == item.id } }
                                        .onFailure { errorMessage = it.message }
                                }
                            }
                        )
                    }
                }
            }
                }
            }
        }
    }

    historyItem?.let { item ->
        ShareHistoryDialog(
            shareId = item.id,
            title = item.title,
            repository = repository,
            onDismiss = { historyItem = null }
        )
    }
}

