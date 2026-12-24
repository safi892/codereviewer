package com.secure.codereviewer.ui.screens.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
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
import com.secure.codereviewer.data.api.ShareUpdateItem
import com.secure.codereviewer.data.repository.ShareRepository
import com.secure.codereviewer.ui.theme.CppThemePrimary
import com.secure.codereviewer.ui.theme.CppThemePrimarySubtle
import com.secure.codereviewer.ui.theme.CppThemeTextPrimary
import com.secure.codereviewer.ui.theme.CppThemeTextTertiary

/**
 * Display-only pieces of the sharing lists: counts header, one share card and
 * the empty state. Data arrives ready-made from the API (see SharedScreen);
 * nothing here fetches or computes counts.
 */

@Composable
internal fun ShareStatsHeader(stats: ShareStats) {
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
internal fun EmptyShares(sent: Boolean) {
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
internal fun ShareCard(
    item: ShareItem,
    sent: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onEditAndSendBack: (() -> Unit)? = null,
    onViewHistory: (() -> Unit)? = null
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
                    val returnLabel = when {
                        item.returnedAt != null ->
                            "Returned · Updated by ${item.returnedByName?.ifBlank { null } ?: counterpart}"
                        !sent && item.parentShareId != null -> "Returned code"
                        else -> null
                    }
                    if (returnLabel != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = returnLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CppThemePrimary
                        )
                    }
                }
                if (item.returnedAt != null && onViewHistory != null) {
                    IconButton(onClick = onViewHistory) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "Update history",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (onEditAndSendBack != null) {
                    IconButton(onClick = onEditAndSendBack) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit and send back",
                            tint = CppThemePrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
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

@Composable
internal fun ShareHistoryDialog(
    shareId: Int,
    title: String,
    repository: ShareRepository,
    onDismiss: () -> Unit
) {
    var updates by remember { mutableStateOf<List<ShareUpdateItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(shareId) {
        isLoading = true
        errorMessage = null
        repository.history(shareId)
            .onSuccess { updates = it }
            .onFailure { errorMessage = it.message ?: "Could not load update history" }
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column {
                Text(
                    "Update history",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemeTextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    color = CppThemeTextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            when {
                isLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
                errorMessage != null -> Text(
                    errorMessage ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                updates.isEmpty() -> Text(
                    "No updates recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CppThemeTextTertiary
                )
                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(updates, key = { it.id }) { update ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "${update.updatedByName.ifBlank { "Unknown" }} · ${displayDate(update.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CppThemePrimary
                                )
                                if (!update.note.isNullOrBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        update.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    update.code,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 16.sp
                                    ),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    color = CppThemeTextPrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun displayDate(iso: String): String = iso.take(16).replace('T', ' ')
