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
    onCallClick: (String) -> Unit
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

        Spacer(modifier = Modifier.height(16.dp))
    }
}
