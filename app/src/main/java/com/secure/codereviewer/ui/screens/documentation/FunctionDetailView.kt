package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.FunctionAnalysisItem
import com.secure.codereviewer.data.api.FunctionOptimizationItem
import com.secure.codereviewer.ui.theme.*

/** Everything about one function: comments, documentation, explanation and diff. */
@Composable
internal fun FunctionDetailView(
    name: String,
    analysis: FunctionAnalysisItem?,
    optimization: FunctionOptimizationItem?,
    onOpenInEditor: ((String) -> Unit)?
) {
    // The Doxygen block from commented_code is the primary documentation. The
    // `explanation` field is often a rule-based fallback, so it is secondary.
    val displayCode = analysis?.commented_code?.takeIf { it.isNotBlank() }
        ?: optimization?.optimized_code?.takeIf { it.isNotBlank() }
        ?: optimization?.original_code.orEmpty()

    val rawCode = analysis?.code?.takeIf { it.isNotBlank() }
        ?: optimization?.original_code.orEmpty()

    val doc = analysis?.documentation
    val explanation = analysis?.explanation?.takeIf { it.isNotBlank() }
        ?: optimization?.note?.takeIf { it.isNotBlank() }
        ?: ""

    val range = analysis?.let { "Lines ${it.start_line}–${it.end_line}" }
        ?: optimization?.let { "Lines ${it.start_line}–${it.end_line}" }
        ?: ""

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CppThemeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (optimization == null) {
                FunctionBadge("Analysis", CppThemePrimarySubtle, CppThemePrimary)
            } else if (optimization.changed) {
                FunctionBadge(
                    text = if (optimization.speedup > 1.0) {
                        "⚡ ${optimization.speedup}x"
                    } else if (optimization.verified) {
                        "✓ Rewritten"
                    } else {
                        "Rewritten · unverified"
                    },
                    background = CppThemeSuccessSubtle,
                    foreground = if (optimization.verified) CppThemeSuccess else CppThemeWarning
                )
            } else {
                FunctionBadge("Already optimal", CppThemeSurfaceMuted, CppThemeTextSecondary)
            }
        }
        if (range.isNotBlank()) {
            Text(
                text = range,
                style = MaterialTheme.typography.labelSmall,
                color = CppThemeTextTertiary
            )
        }

        FunctionSectionTitle("Commented code", { DocCopyButton(displayCode) })
        Surface(
            color = CppThemeSurfaceMuted,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CppThemeDivider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = displayCode.ifBlank { "// No code available for this function." },
                color = CppThemeTextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 19.sp,
                modifier = Modifier
                    .padding(14.dp)
                    .horizontalScroll(rememberScrollState())
            )
        }

        if (doc != null) {
            FunctionSectionTitle("Documentation")
            Surface(
                color = CppThemeSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CppThemeDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    doc.description?.takeIf { it.isNotBlank() }?.let { description ->
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = CppThemeTextPrimary
                        )
                    }
                    doc.parameters?.takeIf { it.isNotEmpty() }?.let { params ->
                        Text(
                            text = "Parameters: ${params.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CppThemeTextSecondary
                        )
                    }
                    doc.returns?.takeIf { it.isNotBlank() }?.let { returns ->
                        Text(
                            text = "Returns: $returns",
                            style = MaterialTheme.typography.labelSmall,
                            color = CppThemeTextSecondary
                        )
                    }
                }
            }
        }

        if (explanation.isNotBlank()) {
            FunctionSectionTitle("Explanation")
            Surface(
                color = CppThemeSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CppThemeDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = CppThemeTextPrimary,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        if (!optimization?.diff.isNullOrEmpty()) {
            FunctionSectionTitle("Changes for this function")
            Surface(
                color = CppThemeSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CppThemeDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    optimization?.diff?.forEach { row -> DiffLine(row) }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DocCopyButton(displayCode, "Copy function")
            if (onOpenInEditor != null && rawCode.isNotBlank()) {
                OutlinedButton(
                    onClick = { onOpenInEditor(rawCode) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CppThemePrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CppThemePrimary),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Open in editor",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun FunctionSectionTitle(
    title: String,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = CppThemeTextPrimary
        )
        trailing?.invoke()
    }
}

@Composable
private fun FunctionBadge(text: String, background: Color, foreground: Color) {
    Surface(color = background, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
