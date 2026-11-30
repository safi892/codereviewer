package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.FunctionAnalysisItem
import com.secure.codereviewer.data.api.FunctionOptimizationItem
import com.secure.codereviewer.ui.theme.*

// ---------------------------------------------------------------------------
// Function-level breakdown (backend `functions[]` arrays)
//
// The backend returns either an analysis array, an optimization array, or both.
// We merge them by function name so a fresh "Analyze" with optimization on shows
// one coherent list. History rows carry no array, but DocumentationPayload
// rebuilds one from the Doxygen markers in the stored commented code.
//
// Two modes, both owned by this file:
//   1. list  - every function on its own one-line row
//   2. reader - tapping a row expands that function full-height; swiping up or
//               down moves to the next/previous function.
// ---------------------------------------------------------------------------

/**
 * Tab 3: list every function, then read one function at a time.
 *
 * The open index is local state: it is a view detail, not something the rest of
 * the screen needs, and keeping it here means the parent no longer has to hold
 * a selected-function string.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FunctionsTabView(
    payload: DocumentationPayload,
    onOpenInEditor: ((String) -> Unit)?
) {
    val analysisByName = remember(payload.analysisFunctions) {
        payload.analysisFunctions.associateBy { it.name }
    }
    val optByName = remember(payload.optimizationFunctions) {
        payload.optimizationFunctions.associateBy { it.name }
    }

    // Analysis names first, then any optimization-only names (e.g. a pure
    // Optimize run). distinct() keeps one row per function.
    val names = remember(payload.analysisFunctions, payload.optimizationFunctions) {
        (payload.analysisFunctions.map { it.name } +
            payload.optimizationFunctions.map { it.name }).distinct()
    }

    // null = list, otherwise the index of the function being read.
    var openIndex by remember { mutableStateOf<Int?>(null) }
    val index = openIndex

    if (names.isEmpty()) {
        EmptyFunctionsMessage(payload)
        return
    }

    if (index == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReviewWarning(payload)

            // One line only: the old version interpolated the whole list and
            // wrapped onto several lines.
            Text(
                text = "${names.size} function${if (names.size == 1) "" else "s"} found",
                style = MaterialTheme.typography.labelMedium,
                color = CppThemeTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            names.forEachIndexed { i, name ->
                FunctionSummaryRow(
                    name = name,
                    analysis = analysisByName[name],
                    optimization = optByName[name],
                    onClick = { openIndex = i }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    } else {
        FunctionReader(
            names = names,
            startIndex = index.coerceIn(0, names.lastIndex),
            analysisByName = analysisByName,
            optByName = optByName,
            onClose = { openIndex = null },
            onOpenInEditor = onOpenInEditor
        )
    }
}

/**
 * Full-height reader: one function per page, swipe vertically for the next.
 *
 * The page body scrolls on its own, so a long function is read top-to-bottom
 * first; once it reaches the end the pager takes over and moves to the next
 * function. [VerticalPager] handles that edge hand-off through nested scroll.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FunctionReader(
    names: List<String>,
    startIndex: Int,
    analysisByName: Map<String, FunctionAnalysisItem>,
    optByName: Map<String, FunctionOptimizationItem>,
    onClose: () -> Unit,
    onOpenInEditor: ((String) -> Unit)?
) {
    val pagerState = rememberPagerState(initialPage = startIndex) { names.size }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClose, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(
                    text = "‹ All functions",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemePrimary,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${pagerState.currentPage + 1} / ${names.size} · swipe",
                style = MaterialTheme.typography.labelSmall,
                color = CppThemeTextTertiary,
                maxLines = 1
            )
        }

        VerticalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            pageSpacing = 16.dp,
            key = { page -> names[page] }
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                FunctionDetailView(
                    name = names[page],
                    analysis = analysisByName[names[page]],
                    optimization = optByName[names[page]],
                    onOpenInEditor = onOpenInEditor
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Screen-reader friendly hint; also a visible cue on first open.
        Text(
            text = "Swipe up for the next function",
            style = MaterialTheme.typography.labelSmall,
            color = CppThemeTextTertiary,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        )
    }
}

@Composable
private fun ReviewWarning(payload: DocumentationPayload) {
    // The backend's honesty signal. Per-function explanations are often
    // rule-based fallbacks, so tell the user when the model drifted.
    if (payload.needsReview && payload.reviewReasons.isNotEmpty()) {
        Surface(
            color = CppThemeWarningSubtle,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, CppThemeWarning.copy(alpha = 0.25f))
        ) {
            Text(
                text = "Human review suggested · " +
                    payload.reviewReasons.joinToString(" · "),
                color = CppThemeWarning,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun EmptyFunctionsMessage(payload: DocumentationPayload) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ReviewWarning(payload)
        Surface(
            color = CppThemeSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CppThemeDivider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "No per-function breakdown available",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemeTextPrimary
                )
                Text(
                    text = "This code has no function markers, so there is nothing to split. " +
                        "The full result is still available in the Code tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CppThemeTextSecondary
                )
            }
        }
    }
}

/** One tappable, deliberately one-line row in the list view. */
@Composable
private fun FunctionSummaryRow(
    name: String,
    analysis: FunctionAnalysisItem?,
    optimization: FunctionOptimizationItem?,
    onClick: () -> Unit
) {
    val range = analysis?.let { "L${it.start_line}–${it.end_line}" }
        ?: optimization?.let { "L${it.start_line}–${it.end_line}" }
        ?: ""

    Surface(
        onClick = onClick,
        color = CppThemeSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CppThemeDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = CppThemeTextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (range.isNotBlank()) {
                Text(
                    text = range,
                    style = MaterialTheme.typography.labelSmall,
                    color = CppThemeTextTertiary,
                    maxLines = 1
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = CppThemeTextTertiary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
