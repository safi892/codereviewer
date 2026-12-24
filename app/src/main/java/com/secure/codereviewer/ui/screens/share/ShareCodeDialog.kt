package com.secure.codereviewer.ui.screens.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.ShareRecipient
import com.secure.codereviewer.data.repository.ShareRepository
import com.secure.codereviewer.ui.theme.CppThemeError
import com.secure.codereviewer.ui.theme.CppThemeErrorSubtle
import com.secure.codereviewer.ui.theme.CppThemePrimary
import com.secure.codereviewer.ui.theme.CppThemePrimarySubtle
import com.secure.codereviewer.ui.theme.CppThemeTextPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lists the accounts you can send [code] to. Tapping a name sends immediately:
 * there is nothing else to fill in, and the backend returns the real error
 * (self-share, hourly limit, inbox full) if the send is refused.
 */
@Composable
fun ShareCodeDialog(
    title: String,
    code: String,
    explanation: String? = null,
    commentedCode: String? = null,
    onDismiss: () -> Unit,
    onSent: (String) -> Unit
) {
    val repository = remember { ShareRepository() }
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<ShareRecipient>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var sendingTo by remember { mutableStateOf<Int?>(null) }
    var query by remember { mutableStateOf("") }
    var customTitle by remember(title) { mutableStateOf(title) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    val resolvedTitle = customTitle.trim().ifBlank { title }

    // Search runs on the server: the database can hold far more users than one
    // page, so filtering only the first page would hide real people. The short
    // delay keeps a request off every keystroke; changing the query cancels the
    // previous lookup, so late responses never overwrite newer ones.
    LaunchedEffect(query, retryKey) {
        if (query.isNotBlank()) delay(250)
        isLoading = users.isEmpty()
        errorMessage = null
        repository.recipients(query)
            .onSuccess { users = it }
            .onFailure { errorMessage = it.message ?: "Could not load users" }
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = { if (sendingTo == null) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column {
                Text(
                    "Share code",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemeTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "They get a copy of \"$resolvedTitle\" in Shared with me.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { if (it.length <= 200) customTitle = it },
                    label = { Text("Title (optional)") },
                    placeholder = { Text(title) },
                    singleLine = true,
                    enabled = sendingTo == null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search people") },
                    singleLine = true,
                    enabled = sendingTo == null,
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))

                when {
                    isLoading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }

                    errorMessage != null && users.isEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = CppThemeError,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = { retryKey += 1 }) { Text("Try again") }
                    }

                    users.isEmpty() -> Text(
                        text = if (query.isBlank()) {
                            "There is no one else to share with yet."
                        } else {
                            "No one matches \"${query.trim()}\"."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    )

                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(users, key = { it.id }) { user ->
                            RecipientRow(
                                user = user,
                                isSending = sendingTo == user.id,
                                enabled = sendingTo == null && code.isNotBlank(),
                                onClick = {
                                    sendingTo = user.id
                                    errorMessage = null
                                    scope.launch {
                                        repository.share(
                                            recipientId = user.id,
                                            title = resolvedTitle,
                                            code = code,
                                            explanation = explanation,
                                            commentedCode = commentedCode
                                        )
                                            .onSuccess { onSent(user.name) }
                                            .onFailure { errorMessage = it.message ?: "Could not send" }
                                        sendingTo = null
                                    }
                                }
                            )
                        }
                    }
                }

                if (errorMessage != null && users.isNotEmpty()) {
                    Surface(
                        color = CppThemeErrorSubtle,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = CppThemeError,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = sendingTo == null) { Text("Cancel") }
        }
    )
}

@Composable
private fun RecipientRow(
    user: ShareRecipient,
    isSending: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(CppThemePrimarySubtle, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = user.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemePrimary
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = user.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = CppThemeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isSending) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            }
        }
    }
}
