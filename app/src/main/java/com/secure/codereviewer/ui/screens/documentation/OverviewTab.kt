package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.ChangeExplanation
import com.secure.codereviewer.data.api.DefectFinding
import com.secure.codereviewer.data.api.DefectsResponse
import com.secure.codereviewer.ui.theme.*

/**
 * Tab 0: Overview (Web-Style Stacked View)
 * Displays Explanation first at the top, then C++ Code block right underneath.
 * Clean, light-themed developer card styling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OverviewTabView(
    explanation: String,
    activeCode: String,
    hasOptimization: Boolean,
    optimizationVerified: Boolean,
    speedup: Double,
    bothAvailable: Boolean,
    isViewingCommented: Boolean,
    onToggleCodeView: (Boolean) -> Unit,
    enableCalls: Boolean,
    callableNames: Set<String>,
    onCallClick: (String) -> Unit,
    changes: List<ChangeExplanation> = emptyList(),
    changesSummary: String = "",
    optimizationNote: String? = null,
    defects: DefectsResponse? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 1: Explanation
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.Description,
                        contentDescription = null,
                        tint = CppThemePrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Explanation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CppThemeTextPrimary
                    )
                }
                DocCopyButton(textToCopy = explanation, label = "Copy")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = CppThemeSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CppThemeDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = explanation.ifBlank { "No explanation generated for this snippet." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = CppThemeTextPrimary,
                    lineHeight = 24.sp,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }

        // Section 2: Code block (Light-themed developer code card)
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.Code,
                        contentDescription = null,
                        tint = CppThemePrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasOptimization && !isViewingCommented) "Optimized C++" else "Commented C++",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CppThemeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasOptimization && !isViewingCommented && optimizationVerified) {
                        Surface(
                            color = CppThemeSuccessSubtle,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, CppThemeSuccess.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = if (speedup > 1.0) "⚡ ${speedup}x" else "✓ Verified",
                                color = CppThemeSuccess,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (hasOptimization && !isViewingCommented) {
                        Surface(
                            color = CppThemeWarningSubtle,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, CppThemeWarning.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = "Candidate · unverified",
                                color = CppThemeWarning,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                DocCopyButton(textToCopy = activeCode, label = "Copy")
            }

            if (bothAvailable) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = !isViewingCommented,
                        onClick = { onToggleCodeView(false) },
                        label = { Text("⚡ Optimized Code", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CppThemePrimarySubtle,
                            selectedLabelColor = CppThemePrimary
                        )
                    )
                    FilterChip(
                        selected = isViewingCommented,
                        onClick = { onToggleCodeView(true) },
                        label = { Text("📝 Original Commented", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CppThemePrimarySubtle,
                            selectedLabelColor = CppThemePrimary
                        )
                    )
                }
            }

            CallableHint(visible = enableCalls, hasFunctions = callableNames.isNotEmpty())
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = CppThemeSurfaceMuted,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CppThemeDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (enableCalls && callableNames.isNotEmpty()) {
                    CallableCodeBlock(
                        code = activeCode.ifBlank { "// No code available." },
                        names = callableNames,
                        onCallClick = onCallClick
                    )
                } else {
                    Text(
                        text = activeCode.ifBlank { "// No code available." },
                        color = CppThemeTextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier
                            .padding(18.dp)
                            .horizontalScroll(rememberScrollState())
                    )
                }
            }
        }

        // Section 3: what the rewrite changed, and what the checks found on
        // the original. Same evidence the web playground shows, now on device.
        if (!optimizationNote.isNullOrBlank()) {
            Text(
                text = optimizationNote,
                style = MaterialTheme.typography.bodySmall,
                color = CppThemeTextSecondary,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (changesSummary.isNotBlank() || changes.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "What changed & why",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CppThemeTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = CppThemeSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CppThemeDivider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (changesSummary.isNotBlank()) {
                            Text(
                                text = changesSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = CppThemeTextSecondary
                            )
                        }
                        changes.forEach { change ->
                            val verb = if (change.kind == "removed") "Removed" else "Added"
                            Text(
                                text = buildString {
                                    append("$verb line ${change.line}: ${change.code}")
                                    if (!change.reason.isNullOrBlank()) append(" — ${change.reason}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CppThemeTextPrimary
                            )
                        }
                    }
                }
            }
        }

        val findings = defects?.findings.orEmpty()
        if (defects?.compile_error != null || findings.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Checks found",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CppThemeTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = CppThemeSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CppThemeDivider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (defects?.compile_error != null) {
                            Text(
                                text = "Compile error: ${defects?.compile_error}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CppThemeError
                            )
                        }
                        findings.forEach { finding -> DefectRow(finding) }
                        val tiers = defects?.tiers_run
                            ?.filterValues { it }?.keys?.sorted()?.joinToString(", ")
                        if (!tiers.isNullOrBlank()) {
                            Text(
                                text = "From checks $tiers of 1-4. No model involved.",
                                style = MaterialTheme.typography.labelSmall,
                                color = CppThemeTextSecondary
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun DefectRow(finding: DefectFinding) {
    Text(
        text = buildString {
            if (finding.line > 0) append("line ${finding.line} · ")
            append(finding.rule)
            append(": ${finding.message}")
            // `certain` is a proof; false is only evidence. Keep the hedge.
            if (!finding.certain) append(" (evidence, not proof)")
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (finding.certain) CppThemeTextPrimary else CppThemeTextSecondary,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis
    )
}
