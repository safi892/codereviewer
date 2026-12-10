package com.secure.codereviewer.ui.screens.multifile

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.CodeFileItem
import com.secure.codereviewer.data.api.DeduplicateRequest
import com.secure.codereviewer.data.api.DuplicateFinding
import com.secure.codereviewer.data.api.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiFileScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember {
        mutableStateOf(
            listOf(
                CodeFileItem("file1.cpp", "int add(int a, int b) {\n    return a + b;\n}"),
                CodeFileItem("file2.cpp", "int add(int a, int b) {\n    return a + b;\n}")
            )
        )
    }
    var selectedIndex by remember { mutableIntStateOf(0) }
    var duplicates by remember { mutableStateOf<List<DuplicateFinding>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val safeIndex = selectedIndex.coerceIn(0, (files.size - 1).coerceAtLeast(0))

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val loaded = uris.mapNotNull { uri ->
                val name = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                } ?: (uri.lastPathSegment ?: "uploaded.cpp")
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() } ?: return@mapNotNull null
                CodeFileItem(name = name, content = content)
            }
            if (loaded.isNotEmpty()) {
                files = files + loaded
                selectedIndex = files.lastIndex
                statusMessage = "Loaded ${loaded.size} file(s) from storage."
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Multi-File Deduplicator", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(
                        onClick = { pickFilesLauncher.launch(arrayOf("*/*")) }
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Upload from storage")
                    }
                    IconButton(
                        onClick = {
                            val nextNum = files.size + 1
                            files = files + CodeFileItem("file$nextNum.cpp", "")
                            selectedIndex = files.lastIndex
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add File")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(files) { index, file ->
                    InputChip(
                        selected = index == safeIndex,
                        onClick = { selectedIndex = index },
                        label = { Text(file.name) },
                        trailingIcon = if (files.size > 1) {
                            {
                                IconButton(
                                    onClick = {
                                        files = files.filterIndexed { i, _ -> i != index }
                                        if (selectedIndex >= files.size) {
                                            selectedIndex = (files.size - 1).coerceAtLeast(0)
                                        }
                                    },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove file", modifier = Modifier.size(14.dp))
                                }
                            }
                        } else null
                    )
                }
            }

            if (files.isNotEmpty()) {
                OutlinedTextField(
                    value = files[safeIndex].content,
                    onValueChange = { updated ->
                        files = files.mapIndexed { i, item ->
                            if (i == safeIndex) item.copy(content = updated) else item
                        }
                    },
                    label = { Text("Code in ${files[safeIndex].name}") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        isLoading = true
                        statusMessage = null
                        try {
                            val response = withContext(Dispatchers.IO) {
                                RetrofitClient.api.deduplicate(DeduplicateRequest(files))
                            }
                            if (response.isSuccessful && response.body() != null) {
                                val body = response.body()!!
                                duplicates = body.duplicates
                                if (body.deduplicatedFiles.isNotEmpty()) {
                                    files = body.deduplicatedFiles
                                }
                                statusMessage = if (body.totalDuplicates == 0) {
                                    "No duplicate blocks found."
                                } else {
                                    "Removed ${body.totalDuplicates} duplicate block(s)."
                                }
                            } else {
                                statusMessage = "Error: ${response.code()}"
                            }
                        } catch (e: Exception) {
                            statusMessage = "Failed: ${e.message}"
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading && files.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isLoading) "Checking..." else "Check & Remove Duplicates")
            }

            statusMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }

            if (duplicates.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(duplicates) { _, dup ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "${dup.file}:${dup.startLine}-${dup.endLine} duplicates ${dup.duplicateOfFile}:${dup.duplicateOfLine}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                if (dup.snippet.isNotBlank()) {
                                    Text(
                                        dup.snippet,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
