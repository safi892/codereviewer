package com.secure.codereviewer.ui.screens.quiz

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.CreateQuizRequest
import com.secure.codereviewer.data.api.ShareRecipient
import com.secure.codereviewer.data.repository.QuizRepository
import com.secure.codereviewer.data.repository.ShareRepository
import com.secure.codereviewer.ui.theme.CppThemeBackground
import com.secure.codereviewer.ui.theme.CppThemeTextPrimary
import kotlinx.coroutines.launch

private val AVAILABLE_RULES = listOf(
    "linked_list" to "Linked List",
    "bst" to "BST",
    "recursion" to "Recursion",
    "no_loops" to "No Loops",
    "array" to "Array",
    "vector" to "Vector",
    "stack" to "Stack",
    "queue" to "Queue",
    "map" to "Map"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateQuizScreen(
    onBack: () -> Unit,
    onCreated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val quizRepo = remember { QuizRepository() }
    val shareRepo = remember { ShareRepository() }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedRules by remember { mutableStateOf(setOf<String>()) }
    var customRuleInput by remember { mutableStateOf("") }
    var customRuleExclude by remember { mutableStateOf(false) }
    var allowResubmit by remember { mutableStateOf(true) }
    val builtInRuleKeys = remember { AVAILABLE_RULES.map { it.first }.toSet() }
    val customRules = selectedRules.filter { it !in builtInRuleKeys }
    var students by remember { mutableStateOf<List<ShareRecipient>>(emptyList()) }
    var selectedStudents by remember { mutableStateOf(setOf<Int>()) }
    var isLoadingStudents by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isLoadingStudents = true
        shareRepo.recipients("").onSuccess { students = it }
        isLoadingStudents = false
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
                title = { Text("Create Quiz", fontWeight = FontWeight.SemiBold, color = CppThemeTextPrimary) }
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
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 200) title = it },
                label = { Text("Quiz title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 5000) description = it },
                label = { Text("Question / instructions") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Required rules (optional)", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AVAILABLE_RULES) { (key, label) ->
                    val selected = key in selectedRules
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedRules = if (selected) selectedRules - key else selectedRules + key
                        },
                        label = { Text(label) }
                    )
                }
            }

            if (customRules.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(customRules) { rule ->
                        val label = when {
                            rule.startsWith("exclude:") -> "No: ${rule.removePrefix("exclude:")} ×"
                            rule.startsWith("include:") -> "Include: ${rule.removePrefix("include:")} ×"
                            else -> "$rule ×"
                        }
                        FilterChip(
                            selected = true,
                            onClick = { selectedRules = selectedRules - rule },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom rule:", style = MaterialTheme.typography.labelMedium)
                FilterChip(
                    selected = !customRuleExclude,
                    onClick = { customRuleExclude = false },
                    label = { Text("Must include") }
                )
                FilterChip(
                    selected = customRuleExclude,
                    onClick = { customRuleExclude = true },
                    label = { Text("Must not use") }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customRuleInput,
                    onValueChange = { if (it.length <= 60) customRuleInput = it },
                    placeholder = { Text("e.g. class, priority_queue, goto") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val term = customRuleInput.trim().lowercase()
                        if (term.isNotEmpty()) {
                            val key = if (customRuleExclude) "exclude:$term" else "include:$term"
                            selectedRules = selectedRules + key
                            customRuleInput = ""
                        }
                    },
                    enabled = customRuleInput.isNotBlank() && selectedRules.size < 20
                ) {
                    Text("Add")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Allow resubmission", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = allowResubmit, onCheckedChange = { allowResubmit = it })
            }

            Text("Assign to users (${selectedStudents.size} selected)", style = MaterialTheme.typography.labelLarge)
            if (isLoadingStudents) {
                Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(students, key = { it.id }) { student ->
                        val checked = student.id in selectedStudents
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedStudents = if (checked) selectedStudents - student.id
                                    else selectedStudents + student.id
                                }
                            )
                            Text(student.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Button(
                onClick = {
                    isSaving = true
                    scope.launch {
                        quizRepo.createQuiz(
                            CreateQuizRequest(
                                title = title.trim(),
                                description = description.trim(),
                                requiredRules = selectedRules.toList(),
                                studentIds = selectedStudents.toList(),
                                allowResubmit = allowResubmit
                            )
                        ).onSuccess {
                            Toast.makeText(context, "Quiz created & assigned", Toast.LENGTH_SHORT).show()
                            onCreated()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Failed to create quiz", Toast.LENGTH_LONG).show()
                        }
                        isSaving = false
                    }
                },
                enabled = !isSaving && title.isNotBlank() && description.isNotBlank() && selectedStudents.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isSaving) "Creating..." else "Post Quiz & Assign")
            }
        }
    }
}
