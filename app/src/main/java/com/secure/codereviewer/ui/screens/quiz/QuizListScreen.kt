package com.secure.codereviewer.ui.screens.quiz

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.QuizSummary
import com.secure.codereviewer.data.repository.QuizRepository
import com.secure.codereviewer.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizListScreen(
    onBack: () -> Unit,
    onCreateQuiz: () -> Unit,
    onOpenAssignedQuiz: (Int) -> Unit,
    onOpenQuizReport: (Int) -> Unit
) {
    val repository = remember { QuizRepository() }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Assigned, 1 = Created
    var assigned by remember { mutableStateOf<List<QuizSummary>>(emptyList()) }
    var created by remember { mutableStateOf<List<QuizSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedTab, reloadKey) {
        isLoading = true
        errorMessage = null
        val result = if (selectedTab == 0) repository.assigned() else repository.created()
        result
            .onSuccess { if (selectedTab == 0) assigned = it else created = it }
            .onFailure { errorMessage = it.message ?: "Failed to load quizzes" }
        isLoading = false
    }

    val list = if (selectedTab == 0) assigned else created

    Scaffold(
        containerColor = CppThemeBackground,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = CppThemeTextPrimary)
                    }
                },
                title = {
                    Text(
                        "Coding Quizzes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CppThemeTextPrimary
                    )
                },
                actions = {
                    IconButton(onClick = { reloadKey += 1 }, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateQuiz,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Create Quiz") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Assigned to me") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Created by me") }
                )
            }

            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                errorMessage != null -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errorMessage ?: "", color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = { reloadKey += 1 }) { Text("Try again") }
                    }
                }
                list.isEmpty() -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (selectedTab == 0) "No quizzes assigned to you yet."
                        else "You haven't created any quizzes yet.",
                        color = CppThemeTextTertiary
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp)
                ) {
                    items(list, key = { it.id }) { quiz ->
                        Surface(
                            onClick = {
                                if (selectedTab == 0) onOpenAssignedQuiz(quiz.id)
                                else onOpenQuizReport(quiz.id)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    quiz.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CppThemeTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    quiz.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                val status = if (selectedTab == 0) {
                                    when {
                                        !quiz.mySubmitted -> "Pending submission · by ${quiz.teacherName}"
                                        quiz.myIsPassing == true -> "Passed · Attempt ${quiz.myAttemptCount}"
                                        else -> "Submitted (issues found) · Attempt ${quiz.myAttemptCount}"
                                    }
                                } else {
                                    "${quiz.submittedCount}/${quiz.assignedCount} submitted"
                                }
                                Text(
                                    status,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when {
                                        selectedTab == 0 && quiz.myIsPassing == true -> CppThemeSuccess
                                        selectedTab == 0 && quiz.mySubmitted -> CppThemeWarning
                                        else -> CppThemePrimary
                                    }
                                )
                                if (quiz.requiredRules.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Rules: ${quiz.requiredRules.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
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
}
