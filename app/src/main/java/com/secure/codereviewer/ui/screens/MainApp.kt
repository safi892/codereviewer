package com.secure.codereviewer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.ShareItem
import com.secure.codereviewer.data.local.AuthStorage
import com.secure.codereviewer.ui.components.AppBottomNavigation
import com.secure.codereviewer.ui.screens.codeinput.CodeInputScreen
import com.secure.codereviewer.ui.screens.dashboard.DashboardScreen
import com.secure.codereviewer.ui.screens.documentation.DocumentationPayload
import com.secure.codereviewer.ui.screens.documentation.DocumentationScreen
import com.secure.codereviewer.ui.screens.editor.EditorScreen
import com.secure.codereviewer.ui.screens.favorites.FavoritesScreen
import com.secure.codereviewer.ui.screens.history.HistoryScreen
import com.secure.codereviewer.ui.screens.multifile.MultiFileScreen
import com.secure.codereviewer.ui.screens.quiz.CreateQuizScreen
import com.secure.codereviewer.ui.screens.quiz.QuizListScreen
import com.secure.codereviewer.ui.screens.quiz.QuizReportScreen
import com.secure.codereviewer.ui.screens.quiz.QuizSubmitScreen
import com.secure.codereviewer.ui.screens.topusers.TopUsersScreen
import com.secure.codereviewer.ui.screens.history.HistoryUiItem
import com.secure.codereviewer.ui.screens.privacy.PrivacyPolicyScreen
import com.secure.codereviewer.ui.screens.settings.SettingsScreen
import com.secure.codereviewer.ui.screens.share.SharedScreen
import com.secure.codereviewer.ui.screens.welcome.LoginScreen
import com.secure.codereviewer.ui.screens.welcome.SignupScreen
import com.secure.codereviewer.ui.screens.welcome.WelcomeScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.secure.codereviewer.ui.screens.notes.NotesScreen
import com.secure.codereviewer.ui.screens.mynew.MyNewScreen


enum class Screen {
    Splash,
    Welcome,
    Login,
    Signup,
    Dashboard,
    History,
    CodeInput,
    Editor,
    Favorites,
    Shared,
    SentShares,
    Quizzes,
    CreateQuiz,
    QuizSubmit,
    QuizReport,
    MultiFile,
    TopUsers,
    Documentation,
    Settings,
    PrivacyPolicy,
    Notes,
    MyNew

}

@Composable
fun CodeReviewerApp() {
    var currentScreen by remember { mutableStateOf(Screen.Splash) }
    var pendingEditorContent by remember { mutableStateOf<String?>(null) }
    var pendingEditorFileName by remember { mutableStateOf<String?>(null) }
    var pendingEditorContentKey by remember { mutableIntStateOf(0) }

    // One immutable value instead of seven separate pendingDoc* variables. Fresh
    // analyses carry function arrays; history rows carry only the summary fields.
    var pendingDoc by remember { mutableStateOf<DocumentationPayload?>(null) }
    var docOriginScreen by remember { mutableStateOf(Screen.Editor) }
    // Non-null while editing a share to send updated code back in place.
    var pendingReturnShare by remember { mutableStateOf<ShareItem?>(null) }
    var pendingReturnOrigin by remember { mutableStateOf(Screen.Shared) }
    var activeQuizId by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentScreen) {
        if (currentScreen == Screen.Splash) {
            delay(1200)
            // First SharedPreferences read blocks until the file is loaded from disk: do it on IO.
            val loggedIn = withContext(Dispatchers.IO) { AuthStorage.isLoggedIn() }
            currentScreen = if (loggedIn) Screen.Dashboard else Screen.Welcome
        }
    }

    val showBottomBar = currentScreen in listOf(
        Screen.Dashboard, 
        Screen.History, 
        Screen.Editor, 
        Screen.Settings
    )

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                AppBottomNavigation(
                    currentScreen = currentScreen,
                    onScreenChange = {
                        pendingReturnShare = null
                        currentScreen = it
                    }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(
            bottom = if (showBottomBar) padding.calculateBottomPadding() else 0.dp
        )) {
            when (currentScreen) {
                Screen.Splash -> SplashScreen()
                Screen.Welcome -> WelcomeScreen(
                    onStart = { currentScreen = Screen.Login },
                    onLoginClick = { currentScreen = Screen.Login }
                )
                Screen.Notes -> NotesScreen(onBack = { currentScreen = Screen.Dashboard })

                Screen.Login -> LoginScreen(
                    onLoginSuccess = { currentScreen = Screen.Dashboard },
                    onSignupClick = { currentScreen = Screen.Signup }
                )
                Screen.MyNew -> MyNewScreen(
                    onBack = { currentScreen = Screen.Dashboard }
                )

                Screen.Signup -> SignupScreen(
                    onSignupSuccess = { currentScreen = Screen.Dashboard },
                    onLoginClick = { currentScreen = Screen.Login }
                )
                Screen.Dashboard -> DashboardScreen(
                    onNewAnalysis = { currentScreen = Screen.CodeInput },
                    onOpenEditor = { currentScreen = Screen.Editor },
                    onOpenFavorites = { currentScreen = Screen.Favorites },
                    onOpenShared = { currentScreen = Screen.Shared },
                    onOpenSentShares = { currentScreen = Screen.SentShares },
                    onOpenQuizzes = { currentScreen = Screen.Quizzes },
                    onOpenTopUsers = { currentScreen = Screen.TopUsers },
                    onOpenNotes = { currentScreen = Screen.Notes },
                    onOpenMyNew = { currentScreen = Screen.MyNew }

                )
                Screen.History -> HistoryScreen(
                    onItemClick = { historyItem ->
                        // function arrays are not stored server-side, so the
                        // payload rebuilds them from the saved commented code.
                        pendingDoc = DocumentationPayload.fromHistory(
                            explanation = historyItem.explanation,
                            commentedCode = historyItem.commentedCode,
                            inputCode = historyItem.inputCode,
                            optimizedCode = historyItem.optimizedCode,
                            optimizationVerified = historyItem.optimizationVerified,
                            speedup = historyItem.speedup,
                            optimizationNote = historyItem.optimizationNote,
                            fileName = historyItem.title
                        )
                        docOriginScreen = Screen.History
                        currentScreen = Screen.Documentation
                    }
                )
                Screen.CodeInput -> CodeInputScreen(
                    onBack = { currentScreen = Screen.Dashboard },
                    onAnalyze = { code, fileName ->
                        pendingEditorContent = code
                        pendingEditorFileName = fileName ?: "pasted-code.cpp"
                        pendingEditorContentKey += 1
                        currentScreen = Screen.Editor
                    },
                    onOpenEditor = { code, fileName ->
                        pendingEditorContent = code
                        pendingEditorFileName = fileName
                        pendingEditorContentKey += 1
                        currentScreen = Screen.Editor
                    }
                )
                Screen.Editor -> EditorScreen(
                    onBack = {
                        pendingReturnShare = null
                        currentScreen = Screen.Dashboard
                    },
                    onFileSaved = { _ -> },
                    onOpenMultiFile = { currentScreen = Screen.MultiFile },
                    initialContent = pendingEditorContent,
                    initialFileName = pendingEditorFileName,
                    initialContentKey = pendingEditorContentKey,
                    onInitialContentConsumed = {
                        pendingEditorContent = null
                        pendingEditorFileName = null
                    },
                    onOpenDocumentation = { payload ->
                        pendingDoc = payload
                        docOriginScreen = Screen.Editor
                        currentScreen = Screen.Documentation
                    },
                    returnShareId = pendingReturnShare?.id,
                    returnRecipientName = if (pendingReturnOrigin == Screen.SentShares) {
                        pendingReturnShare?.recipientName
                    } else {
                        pendingReturnShare?.senderName
                    },
                    onReturnSent = {
                        val dest = pendingReturnOrigin
                        pendingReturnShare = null
                        currentScreen = dest
                    },
                    onClearReturnShare = { pendingReturnShare = null }
                )
                Screen.Favorites -> FavoritesScreen(
                    onBack = { currentScreen = Screen.Dashboard },
                    onOpenInEditor = { title, code ->
                        pendingEditorContent = code
                        pendingEditorFileName = title
                        pendingEditorContentKey += 1
                        currentScreen = Screen.Editor
                    }
                )
                Screen.Shared, Screen.SentShares -> {
                    val origin = currentScreen
                    SharedScreen(
                        sent = origin == Screen.SentShares,
                        onBack = { currentScreen = Screen.Dashboard },
                        onOpen = { item ->
                        // Shared code opens read-only in Documentation, not in the
                        // editor: the recipient did not write it and cannot save
                        // over their own work by accident.
                        pendingDoc = DocumentationPayload.fromShare(
                            senderName = item.senderName,
                            note = item.note,
                            code = item.code,
                            fileName = item.title,
                            createdAt = item.createdAt,
                            explanation = item.explanation,
                            commentedCode = item.commentedCode
                        )
                        docOriginScreen = origin
                        currentScreen = Screen.Documentation
                        },
                        onEditAndSendBack = { item ->
                            pendingEditorContent = item.code
                            pendingEditorFileName = item.title
                            pendingEditorContentKey += 1
                            pendingReturnShare = item
                            pendingReturnOrigin = origin
                            currentScreen = Screen.Editor
                        }
                    )
                }
                Screen.MultiFile -> MultiFileScreen(
                    onBack = { currentScreen = Screen.Dashboard }
                )
                Screen.TopUsers -> TopUsersScreen(
                    onBack = { currentScreen = Screen.Dashboard }
                )
                Screen.Quizzes -> QuizListScreen(
                    onBack = { currentScreen = Screen.Dashboard },
                    onCreateQuiz = { currentScreen = Screen.CreateQuiz },
                    onOpenAssignedQuiz = { quizId ->
                        activeQuizId = quizId
                        currentScreen = Screen.QuizSubmit
                    },
                    onOpenQuizReport = { quizId ->
                        activeQuizId = quizId
                        currentScreen = Screen.QuizReport
                    }
                )
                Screen.CreateQuiz -> CreateQuizScreen(
                    onBack = { currentScreen = Screen.Quizzes },
                    onCreated = { currentScreen = Screen.Quizzes }
                )
                Screen.QuizSubmit -> QuizSubmitScreen(
                    quizId = activeQuizId,
                    onBack = { currentScreen = Screen.Quizzes }
                )
                Screen.QuizReport -> QuizReportScreen(
                    quizId = activeQuizId,
                    onBack = { currentScreen = Screen.Quizzes }
                )
                Screen.Documentation -> {
                    val doc = pendingDoc
                    if (doc == null) {
                        // Defensive: no payload means the screen was entered without
                        // a result. Return to the editor rather than rendering blanks.
                        LaunchedEffect(Unit) { currentScreen = Screen.Editor }
                    } else {
                        DocumentationScreen(
                            payload = doc,
                            onBack = { currentScreen = docOriginScreen },
                            onOpenInEditor = { codeToLoad ->
                                pendingEditorContent = codeToLoad
                                pendingEditorFileName = doc.fileName
                                pendingEditorContentKey += 1
                                currentScreen = Screen.Editor
                            }
                        )
                    }
                }
                Screen.Settings -> SettingsScreen(
                    onLogout = { 
                        AuthStorage.logout()
                        currentScreen = Screen.Welcome 
                    },
                    onOpenPrivacyPolicy = { currentScreen = Screen.PrivacyPolicy }
                )
                Screen.PrivacyPolicy -> PrivacyPolicyScreen(
                    onBack = { currentScreen = Screen.Settings }
                )
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.size(80.dp),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Automatic Code Reviewer",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                Text(
                    text = "Intelligent Code Analysis",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                )
        }
    }
}

private fun buildHistoryContent(item: HistoryUiItem): String {
    val code = item.commentedCode.trim()
    val explanation = item.explanation.trim()
    
    val codeLines = code.lines()
    val firstFunctionIndex = codeLines.indexOfFirst { line ->
        val trimmed = line.trim()
        trimmed.isNotEmpty() &&
            "(" in trimmed &&
            !trimmed.startsWith("//") &&
            !trimmed.startsWith("/*") &&
            !trimmed.startsWith("*")
    }
    
    val header = if (firstFunctionIndex > 0) {
        codeLines.take(firstFunctionIndex).joinToString("\n").trimEnd()
    } else {
        ""
    }
    
    val body = if (firstFunctionIndex >= 0) {
        codeLines.drop(firstFunctionIndex).joinToString("\n")
    } else {
        code
    }
    
    val explanationBlock = if (explanation.isNotBlank()) {
        explanation.lines().filter { it.isNotBlank() }.joinToString("\n") { "// $it" }
    } else {
        ""
    }
    
    return listOf(header, explanationBlock, body)
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
}
