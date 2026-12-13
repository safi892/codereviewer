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
    sent: Boolean = false
) {
    val repository = remember { ShareRepository() }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ShareItem>>(emptyList()) }
    var stats by remember { mutableStateOf<ShareStats?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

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
}

@Composable
private fun ShareStatsHeader(stats: ShareStats) {
    fun users(count: Int) = if (count == 1) "1 user" else "$count users"
    fun shares(count: Int) = if (count == 1) "1 share" else "$count shares"
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Received from ${users(stats.receivedFromUsers)} · ${shares(stats.receivedTotal)}" +
                    if (stats.unreadReceived > 0) " · ${stats.unreadReceived} unread" else "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = CppThemeTextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Sent to ${users(stats.sentToUsers)} · ${shares(stats.sentTotal)}",
                style = MaterialTheme.typography.bodyMedium,
                color = CppThemeTextPrimary
            )
        }
    }
}

@Composable
private fun EmptyShares(sent: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            color = CppThemePrimarySubtle,
            shape = RoundedCornerShape(18.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = CppThemePrimary
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            if (sent) "Nothing sent yet" else "Nothing shared yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = CppThemeTextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (sent) "Code you send to other users appears here."
            else "When someone sends you code, it appears here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ShareCard(
    item: ShareItem,
    sent: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    // The other person: sender in the inbox, recipient in the sent list.
    val counterpart = (if (sent) item.recipientName else item.senderName).ifBlank { "Unknown" }
    val unread = !sent && item.readAt == null
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    color = CppThemePrimarySubtle,
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = counterpart.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CppThemePrimary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (unread) {
                            Surface(
                                modifier = Modifier.size(7.dp),
                                color = CppThemePrimary,
                                shape = CircleShape
                            ) {}
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium,
                            color = CppThemeTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$counterpart · ${displayDate(item.createdAt)}" +
                            if (sent) " · ${if (item.readAt == null) "Unread" else "Read"}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = CppThemeTextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove share",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!item.note.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = item.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))
            // Shared code is untrusted plain text: rendered as text only, never
            // linked, parsed or executed.
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.code,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

private fun displayDate(iso: String): String = iso.take(16).replace('T', ' ')
