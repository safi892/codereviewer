package com.secure.codereviewer.ui.screens.quiz

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.QuizReportResponse
import com.secure.codereviewer.data.api.QuizReportStudentRow
import com.secure.codereviewer.data.api.QuizSubmissionAttempt
import com.secure.codereviewer.data.repository.QuizRepository
import com.secure.codereviewer.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizReportScreen(
    quizId: Int,
    onBack: () -> Unit
) {
    val repository = remember { QuizRepository() }
    var report by remember { mutableStateOf<QuizReportResponse?>(null) }
    var selectedStudent by remember { mutableStateOf<QuizReportStudentRow?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(quizId, reloadKey) {
        isLoading = true
        errorMessage = null
        repository.report(quizId)
            .onSuccess { report = it }
            .onFailure { errorMessage = it.message ?: "Could not load report" }
        isLoading = false
    }

    Scaffold(
        containerColor = CppThemeBackground,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = CppThemeTextPrimary)
                    }
                },
                title = { Text(report?.title ?: "Quiz Report", fontWeight = FontWeight.SemiBold, color = CppThemeTextPrimary) },
                actions = {
                    IconButton(onClick = { reloadKey += 1 }, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            errorMessage != null || report == null -> Box(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(errorMessage ?: "No report available", color = MaterialTheme.colorScheme.error)
            }
            else -> {
                val r = report!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Submitted: ${r.submittedCount}/${r.assignedCount}  ·  Pending: ${r.pendingCount}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Compiled: ${r.compiledCount}  ·  Errors: ${r.compileErrorCount}  ·  Passing: ${r.passingCount}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Rules Passed: ${r.rulesPassedCount}  ·  Duplicate Matches: ${r.duplicateCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (r.duplicateCount > 0) CppThemeWarning else CppThemeTextTertiary
                                )
                            }
                        }
                    }

                    items(r.submissions, key = { it.studentId }) { sub ->
                        Surface(
                            onClick = { selectedStudent = sub },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${sub.studentName} (${sub.fileName})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (sub.isPassing) "PASS" else "FAIL",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (sub.isPassing) CppThemeSuccess else CppThemeError
                                    )
                                }
                                Text(
                                    "Attempt #${sub.attemptCount} · ${sub.submittedAt.take(16).replace('T', ' ')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CppThemeTextTertiary
                                )
                                Text(
                                    if (sub.compiles) "Compile: OK" else "Compile error: ${sub.compileError ?: "Failed"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (sub.compiles) CppThemeSuccess else CppThemeError
                                )
                                if (sub.rulesPassed.isNotEmpty()) {
                                    Text(
                                        "Passed rules: ${sub.rulesPassed.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CppThemeSuccess
                                    )
                                }
                                if (sub.rulesFailed.isNotEmpty()) {
                                    Text(
                                        "Failed rules: ${sub.rulesFailed.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CppThemeError
                                    )
                                }
                                if (sub.duplicateMatches.isNotEmpty()) {
                                    Text(
                                        "Duplicate logic matches: ${sub.duplicateMatches.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CppThemeWarning
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    sub.code,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "Tap to view full code & attempt history",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CppThemePrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (r.pendingStudents.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(
                                        "Not submitted yet (${r.pendingStudents.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        r.pendingStudents.joinToString(", ") { it.name },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CppThemeTextTertiary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedStudent?.let { sub ->
        StudentSubmissionDialog(
            quizId = quizId,
            student = sub,
            repository = repository,
            onDismiss = { selectedStudent = null }
        )
    }
}

@Composable
private fun StudentSubmissionDialog(
    quizId: Int,
    student: QuizReportStudentRow,
    repository: QuizRepository,
    onDismiss: () -> Unit
) {
    val fallbackAttempt = remember(student) {
        QuizSubmissionAttempt(
            attemptNumber = student.attemptCount,
            fileName = student.fileName,
            code = student.code,
            compiles = student.compiles,
            compileError = student.compileError,
            rulesPassed = student.rulesPassed,
            rulesFailed = student.rulesFailed,
            isPassing = student.isPassing,
            submittedAt = student.submittedAt
        )
    }
    var attempts by remember(student.studentId) { mutableStateOf(listOf(fallbackAttempt)) }
    var selectedAttemptNum by remember(student.studentId) { mutableIntStateOf(student.attemptCount) }
    var isLoadingHistory by remember(student.studentId) { mutableStateOf(true) }
    var historyError by remember(student.studentId) { mutableStateOf<String?>(null) }

    LaunchedEffect(quizId, student.studentId) {
        isLoadingHistory = true
        historyError = null
        repository.studentHistory(quizId, student.studentId)
            .onSuccess { resp ->
                if (resp.attempts.isNotEmpty()) {
                    attempts = resp.attempts
                    selectedAttemptNum = resp.attempts.first().attemptNumber
                }
            }
            .onFailure { err ->
                historyError = err.message ?: "Could not load earlier attempts"
            }
        isLoadingHistory = false
    }

    val active = attempts.firstOrNull { it.attemptNumber == selectedAttemptNum } ?: attempts.first()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column {
                Text(
                    student.studentName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemeTextPrimary
                )
                Text(
                    "Total submissions: ${student.attemptCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CppThemeTextTertiary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isLoadingHistory) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                historyError?.let { msg ->
                    Text(
                        msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = CppThemeError
                    )
                }
                if (attempts.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(attempts, key = { it.attemptNumber }) { att ->
                            FilterChip(
                                selected = att.attemptNumber == active.attemptNumber,
                                onClick = { selectedAttemptNum = att.attemptNumber },
                                label = {
                                    Text("#${att.attemptNumber} ${if (att.isPassing) "PASS" else "FAIL"}")
                                }
                            )
                        }
                    }
                }
                if (!isLoadingHistory && historyError == null && attempts.size < student.attemptCount) {
                    Text(
                        "Showing ${attempts.size} of ${student.attemptCount} attempts. Earlier attempts were submitted before history tracking was enabled.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CppThemeTextTertiary
                    )
                }
                Text(
                    "Attempt #${active.attemptNumber} · ${active.fileName} · ${active.submittedAt.take(16).replace('T', ' ')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CppThemeTextTertiary
                )
                Text(
                    if (active.compiles) "Compile: OK" else "Compile error: ${active.compileError ?: "Failed"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active.compiles) CppThemeSuccess else CppThemeError
                )
                if (active.rulesPassed.isNotEmpty()) {
                    Text(
                        "Passed rules: ${active.rulesPassed.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CppThemeSuccess
                    )
                }
                if (active.rulesFailed.isNotEmpty()) {
                    Text(
                        "Failed rules: ${active.rulesFailed.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CppThemeError
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            active.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 17.sp
                            ),
                            color = CppThemeTextPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
