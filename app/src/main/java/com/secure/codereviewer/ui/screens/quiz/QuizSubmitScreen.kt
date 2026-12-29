package com.secure.codereviewer.ui.screens.quiz

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.QuizDetailResponse
import com.secure.codereviewer.data.api.QuizSubmissionResult
import com.secure.codereviewer.data.repository.QuizRepository
import com.secure.codereviewer.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizSubmitScreen(
    quizId: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { QuizRepository() }

    var detail by remember { mutableStateOf<QuizDetailResponse?>(null) }
    var fileName by remember { mutableStateOf("solution.cpp") }
    var code by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<QuizSubmissionResult?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val pickedName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            } ?: "solution.cpp"
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (text != null) {
                fileName = pickedName
                code = text
            }
        }
    }

    LaunchedEffect(quizId) {
        isLoading = true
        errorMessage = null
        repository.detail(quizId)
            .onSuccess {
                detail = it
                result = it.mySubmission
                if (it.mySubmission != null) {
                    fileName = it.mySubmission.fileName
                    code = it.mySubmission.code
                }
            }
            .onFailure { errorMessage = it.message ?: "Could not load quiz" }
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
                title = { Text(detail?.quiz?.title ?: "Quiz", fontWeight = FontWeight.SemiBold, color = CppThemeTextPrimary) },
                actions = {
                    IconButton(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Upload .cpp file")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            errorMessage != null && detail == null -> Box(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(errorMessage ?: "", color = MaterialTheme.colorScheme.error)
            }
            else -> {
                val quiz = detail!!.quiz
                val blockedByNoResubmit = result != null && !quiz.allowResubmit
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text("By ${quiz.teacherName}", style = MaterialTheme.typography.labelSmall, color = CppThemeTextTertiary)
                            Spacer(Modifier.height(4.dp))
                            Text(quiz.description, style = MaterialTheme.typography.bodyMedium, color = CppThemeTextPrimary)
                            if (quiz.requiredRules.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Required rules: ${quiz.requiredRules.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CppThemePrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (!quiz.allowResubmit) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Single attempt only (resubmission disabled)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CppThemeWarning
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("C++ solution ($fileName)") },
                        enabled = !blockedByNoResubmit && !isSubmitting,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            isSubmitting = true
                            scope.launch {
                                repository.submit(quizId, fileName, code)
                                    .onSuccess {
                                        result = it
                                        Toast.makeText(context, "Submission checked", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Submit failed", Toast.LENGTH_LONG).show()
                                    }
                                isSubmitting = false
                            }
                        },
                        enabled = !isSubmitting && !blockedByNoResubmit && code.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                blockedByNoResubmit -> "Already Submitted"
                                isSubmitting -> "Checking..."
                                result != null -> "Resubmit Solution"
                                else -> "Submit Solution"
                            }
                        )
                    }

                    result?.let { r ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    if (r.isPassing) "Result: PASSING (Attempt #${r.attemptCount})"
                                    else "Result: NEEDS FIXES (Attempt #${r.attemptCount})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (r.isPassing) CppThemeSuccess else CppThemeError
                                )
                                Text(
                                    if (r.compiles) "Compile: OK" else "Compile Error: ${r.compileError ?: "Failed"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (r.compiles) CppThemeSuccess else CppThemeError
                                )
                                if (r.rulesPassed.isNotEmpty()) {
                                    Text(
                                        "Rules passed: ${r.rulesPassed.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CppThemeSuccess
                                    )
                                }
                                if (r.rulesFailed.isNotEmpty()) {
                                    r.rulesFailed.forEach { rule ->
                                        Text(
                                            "Rule failed ($rule): ${r.ruleDetails[rule] ?: "Not satisfied"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CppThemeError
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
}
