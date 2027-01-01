package com.secure.codereviewer.ui.screens.documentation

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.ui.screens.share.ShareCodeDialog
import com.secure.codereviewer.ui.theme.*

/**
 * Set to false to remove the "Functions" tab from this screen.
 *
 * "Functions" is deliberately the last tab, so hiding it does not shift the
 * indices of Overview / Explanation / Code.
 */
private const val SHOW_EXPLANATION_TAB = false
private const val SHOW_CODE_TAB = false
private const val SHOW_FUNCTIONS_TAB = true

/**
 * Set to false to turn off tappable function calls.
 *
 * Off means: no underline on function names in Overview/Code, no tap handling,
 * and no bottom sheet with the function's code. The code renders exactly like
 * plain monospace text. This is independent of [SHOW_FUNCTIONS_TAB].
 */
private const val SHOW_CALLABLE_CALLS = true

/**
 * DocumentationScreen:
 * A dedicated, clean, professional screen that displays the full analysis and optimization results:
 * - Direct Tab Row at the top without clutter.
 * - Unified stacked layout: Explanation on top, followed immediately by C++ Code.
 * - Clean light-mode design matching the application theme.
 * - Quick copy actions for individual sections or full report.
 * - One-tap action to return to the editor with the chosen code loaded.
 */


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentationScreen(
    payload: DocumentationPayload,
    onBack: UnitCallback,
    onOpenInEditor: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    // Unpack once so the rest of the screen stays unchanged and readable.
    val explanation = payload.explanation
    val commentedCode = payload.commentedCode
    val optimizedCode = payload.optimizedCode
    val optimizationVerified = payload.optimizationVerified
    val speedup = payload.speedup
    val optimizationNote = payload.optimizationNote
    val changes = payload.changes
    val changesSummary = payload.changesSummary
    val defects = payload.defects
    val fileName = payload.fileName

    // Function names known to the backend. Empty for history rows and old
    // servers, which makes the Code tab render plain text exactly as before.
    val callableNames = remember(payload) {
        (payload.analysisFunctions.map { it.name } +
            payload.optimizationFunctions.map { it.name }).toSet()
    }

    // Set when the user taps a call in the Code tab. The sheet looks the name
    // up in the analysis array, which is the one that carries the Doxygen block.
    var callPopupName by remember { mutableStateOf<String?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }
    val popupAnalysis = remember(callPopupName, payload.analysisFunctions) {
        callPopupName?.let { name -> payload.analysisFunctions.firstOrNull { it.name == name } }
    }

    val hasOptimization = !optimizedCode.isNullOrBlank()
    val hasCommentedCode = commentedCode.isNotBlank()
    val bothAvailable = hasOptimization && hasCommentedCode && (optimizedCode != commentedCode)

    // By default, if optimization is present, show the optimized code; otherwise the commented code
    var isViewingCommented by remember { mutableStateOf(false) }

    val activeCode = remember(isViewingCommented, optimizedCode, commentedCode) {
        if (hasOptimization && (!isViewingCommented || !hasCommentedCode)) {
            optimizedCode ?: commentedCode
        } else {
            commentedCode.ifBlank { optimizedCode ?: "" }
        }
    }

    val tabs = remember(SHOW_EXPLANATION_TAB, SHOW_CODE_TAB, SHOW_FUNCTIONS_TAB) {
        buildList {
            add("Overview")
            if (SHOW_EXPLANATION_TAB) add("Explanation")
            if (SHOW_CODE_TAB) add("Code")
            add("Structure")
            if (SHOW_FUNCTIONS_TAB) add("Functions")
        }
    }
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    // Calls are tappable on either annotated view: the original commented code
    // or the optimized rewrite. Comparing the actual strings is more reliable
    // than repeating the toggle logic, and lets the Optimized view keep the
    // same tappable function names as the analyzed one.
    val isShowingCommentedCode = SHOW_CALLABLE_CALLS &&
        activeCode.isNotBlank() &&
        (activeCode == commentedCode || activeCode == optimizedCode)

    if (SHOW_CALLABLE_CALLS) {
        callPopupName?.let { name ->
            FunctionDetailSheet(
                name = name,
                analysis = popupAnalysis,
                onDismiss = { callPopupName = null },
                onOpenInEditor = onOpenInEditor
            )
        }
    }

    DocumentationEnterTransition {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = CppThemeTextPrimary
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Code Documentation",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CppThemeTextPrimary
                        )
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = CppThemeTextSecondary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showShareDialog = true }) {
                        Icon(
                            Icons.Outlined.Share,
                            contentDescription = "Share this code",
                            tint = CppThemeTextSecondary
                        )
                    }

                    // Quick button to copy entire documentation (Explanation + Code)
                    IconButton(onClick = {
                        val fullReport = buildString {
                            appendLine("// ===========================================")
                            appendLine("// FILE: $fileName")
                            appendLine("// ===========================================")
                            appendLine()
                            appendLine("/*")
                            appendLine("EXPLANATION:")
                            appendLine(explanation.trim())
                            appendLine("*/")
                            appendLine()
                            appendLine(activeCode.trim())
                        }
                        clipboardManager.setText(AnnotatedString(fullReport))
                        Toast.makeText(context, "Full report copied to clipboard", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = "Copy Full Report",
                            tint = CppThemeTextSecondary
                        )
                    }

                    if (onOpenInEditor != null) {
                        IconButton(onClick = { onOpenInEditor(activeCode) }) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "Edit in IDE",
                                tint = CppThemeTextSecondary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CppThemeSurface,
                    titleContentColor = CppThemeTextPrimary
                )
            )
        },
        containerColor = CppThemeBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // A scrollable row keeps every label on one line. The fixed-width
            // TabRow squeezed "Explanation" and "Functions" into two lines on
            // narrow phones.
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = CppThemeSurface,
                contentColor = CppThemePrimary,
                edgePadding = 12.dp,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = CppThemePrimary,
                        height = 2.5.dp
                    )
                },
                divider = { Divider(color = CppThemeDivider) }
            ) {
                tabs.forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selectedTabIndex == index) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selectedTabIndex == index) CppThemePrimary else CppThemeTextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                when (tabs.getOrNull(selectedTabIndex)) {
                    "Overview" -> OverviewTabView(
                        explanation = explanation,
                        activeCode = activeCode,
                        hasOptimization = hasOptimization,
                        optimizationVerified = optimizationVerified,
                        speedup = speedup,
                        bothAvailable = bothAvailable,
                        isViewingCommented = isViewingCommented,
                        onToggleCodeView = { isViewingCommented = it },
                        enableCalls = isShowingCommentedCode,
                        callableNames = callableNames,
                        onCallClick = { callPopupName = it },
                        changes = changes,
                        changesSummary = changesSummary,
                        optimizationNote = optimizationNote,
                        defects = defects
                    )
                    "Explanation" -> ExplanationTabView(explanation = explanation)
                    "Code" -> CodeTabView(
                        code = activeCode,
                        hasOptimization = hasOptimization,
                        optimizationVerified = optimizationVerified,
                        speedup = speedup,
                        bothAvailable = bothAvailable,
                        isViewingCommented = isViewingCommented,
                        onToggleCodeView = { isViewingCommented = it },
                        enableCalls = isShowingCommentedCode,
                        callableNames = callableNames,
                        onCallClick = { callPopupName = it }
                    )
                    "Structure" -> StructureTabView(
                        code = activeCode,
                        onFunctionClick = { callPopupName = it }
                    )
                    "Functions" -> FunctionsTabView(
                        payload = payload,
                        onOpenInEditor = onOpenInEditor
                    )
                }
            }

            // Bottom sticky action: Open in Editor
            if (onOpenInEditor != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = CppThemeSurface,
                    border = BorderStroke(1.dp, CppThemeDivider)
                ) {
                    Button(
                        onClick = { onOpenInEditor(activeCode) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .height(50.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CppThemePrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Open in Code Editor",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
    }

    if (showShareDialog) {
        ShareCodeDialog(
            title = fileName,
            code = activeCode,
            explanation = explanation,
            commentedCode = commentedCode,
            onDismiss = { showShareDialog = false },
            onSent = { name ->
                showShareDialog = false
                Toast.makeText(context, "Shared with $name", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

typealias UnitCallback = () -> Unit
