package com.secure.codereviewer.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.HistoryDiffResponse
import com.secure.codereviewer.data.api.HistoryEntry
import com.secure.codereviewer.data.api.RetrofitClient
import com.secure.codereviewer.ui.theme.*
import kotlinx.coroutines.launch

/** Set to false to hide the Diff buttons and diff section in the Versions dialog. */
private const val SHOW_VERSION_DIFF = false

@Composable
fun HistoryVersionsDialog(
    entryId: Int,
    title: String,
    onDismiss: () -> Unit,
    onOpenVersion: ((HistoryEntry) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var versions by remember(entryId) { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var diff by remember(entryId) { mutableStateOf<HistoryDiffResponse?>(null) }
    var isLoading by remember(entryId) { mutableStateOf(true) }
    var errorText by remember(entryId) { mutableStateOf<String?>(null) }

    fun loadDiff(oldId: Int, newId: Int) {
        scope.launch {
            try {
                val res = RetrofitClient.api.getHistoryDiff(oldId = oldId, newId = newId)
                if (res.isSuccessful) diff = res.body()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(entryId) {
        isLoading = true
        errorText = null
        try {
            val res = RetrofitClient.api.getHistoryVersions(entryId)
            val body = res.body()
            if (res.isSuccessful && body != null) {
                versions = body.versions
                // Automatically compare the latest two versions if enabled and at least 2 exist.
                if (SHOW_VERSION_DIFF && versions.size >= 2) {
                    loadDiff(oldId = versions[1].id, newId = versions[0].id)
                }
            } else {
                errorText = "Could not load versions (${res.code()})"
            }
        } catch (e: Exception) {
            errorText = e.message ?: "Failed to load versions"
        }
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Versions: $title",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    isLoading -> Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(strokeWidth = 2.dp) }

                    errorText != null -> Text(
                        text = errorText ?: "Error",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )

                    versions.size <= 1 -> Text(
                        text = "Only version v1 exists for this file. Edit and re-analyze/optimize with the same title to create v2.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CppThemeTextSecondary
                    )

                    else -> {
                        Text(
                            text = if (SHOW_VERSION_DIFF) {
                                "Switch to any version or compare with v${versions.first().version}:"
                            } else {
                                "Switch to any version:"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CppThemeTextSecondary
                        )
                        versions.forEach { ver ->
                            val isLatest = ver.id == versions.first().id
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (onOpenVersion != null) {
                                            onOpenVersion(ver)
                                        } else if (!isLatest) {
                                            loadDiff(oldId = ver.id, newId = versions.first().id)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isLatest) "v${ver.version} (latest)" else "v${ver.version} · Open",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = ver.created_at.take(16).replace("T", " "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CppThemeTextSecondary
                                        )
                                    }
                                }
                                if (SHOW_VERSION_DIFF && !isLatest) {
                                    TextButton(
                                        onClick = {
                                            loadDiff(oldId = ver.id, newId = versions.first().id)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Text("Diff", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        if (SHOW_VERSION_DIFF) diff?.let { d ->
                            HorizontalDivider(color = CppThemeDivider)
                            Text(
                                text = "Diff: v${d.old_version} → v${d.new_version}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (d.added_functions.isNotEmpty()) {
                                Text(
                                    text = "+ Added functions: ${d.added_functions.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF15803D)
                                )
                            }
                            if (d.modified_functions.isNotEmpty()) {
                                Text(
                                    text = "~ Modified functions: ${d.modified_functions.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CppThemePrimary
                                )
                            }
                            if (d.removed_functions.isNotEmpty()) {
                                Text(
                                    text = "- Removed functions: ${d.removed_functions.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB91C1C)
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(CppThemeBackground, RoundedCornerShape(6.dp))
                                    .horizontalScroll(rememberScrollState())
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                d.lines.forEach { line ->
                                    val bg = when (line.kind) {
                                        "added" -> Color(0xFFDCFCE7)
                                        "removed" -> Color(0xFFFEE2E2)
                                        else -> Color.Transparent
                                    }
                                    val prefix = when (line.kind) {
                                        "added" -> "+ "
                                        "removed" -> "- "
                                        else -> "  "
                                    }
                                    Text(
                                        text = prefix + line.text,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = CppThemeTextPrimary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(bg)
                                            .padding(horizontal = 4.dp)
                                    )
                                }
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
