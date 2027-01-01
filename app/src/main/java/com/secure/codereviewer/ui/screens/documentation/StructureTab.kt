package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.FunctionBreakdown
import com.secure.codereviewer.data.api.LoopDetail
import com.secure.codereviewer.data.api.RetrofitClient
import com.secure.codereviewer.data.api.ScopeItem
import com.secure.codereviewer.data.api.StructureRequest
import com.secure.codereviewer.data.api.StructureResponse
import com.secure.codereviewer.ui.theme.*

/** Set to true to show boolean operator counts (&&, ||, !) in the Structure tab. */
private const val SHOW_BOOLEAN_OPERATORS = false

@Composable
fun StructureTabView(
    code: String,
    onFunctionClick: (String) -> Unit = {}
) {
    var result by remember(code) { mutableStateOf<StructureResponse?>(null) }
    var isLoading by remember(code) { mutableStateOf(true) }
    var errorMessage by remember(code) { mutableStateOf<String?>(null) }
    var selectedLoop by remember { mutableStateOf<LoopDetail?>(null) }
    var selectedScope by remember { mutableStateOf<ScopeItem?>(null) }

    val codeLines = remember(code) { code.lines() }

    LaunchedEffect(code) {
        if (code.isBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        errorMessage = null
        try {
            val res = RetrofitClient.api.analyzeStructure(StructureRequest(code = code))
            if (res.isSuccessful && res.body() != null) {
                result = res.body()
            } else {
                errorMessage = "Could not load structure (${res.code()})"
            }
        } catch (e: Exception) {
            errorMessage = e.message ?: "Failed to analyze structure"
        }
        isLoading = false
    }

    // Dialog showing a tapped loop and its clickable enclosing scopes
    selectedLoop?.let { loop ->
        AlertDialog(
            onDismissRequest = { selectedLoop = null },
            title = {
                Text(
                    text = "${loop.loopType.uppercase()} Loop · Lines ${loop.startLine}-${loop.endLine}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Nesting depth: ${loop.nestingDepth}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CppThemeTextSecondary
                    )
                    Surface(
                        color = CppThemeBackground,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = loop.code,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = CppThemeTextPrimary,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(8.dp)
                        )
                    }

                    Text(
                        text = "Called inside scope (tap to inspect):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CppThemeTextPrimary
                    )
                    if (loop.scopes.isEmpty()) {
                        Text(
                            text = "Global scope",
                            style = MaterialTheme.typography.bodySmall,
                            color = CppThemeTextSecondary
                        )
                    } else {
                        loop.scopes.forEach { scope ->
                            OutlinedButton(
                                onClick = {
                                    if (scope.kind == "function" && scope.label.startsWith("function ")) {
                                        val fnName = scope.label.removePrefix("function ").trim()
                                        selectedLoop = null
                                        onFunctionClick(fnName)
                                    } else {
                                        selectedScope = scope
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${scope.kind.uppercase()}: ${scope.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "L${scope.startLine}-${scope.endLine}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CppThemeTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedLoop = null }) { Text("Close") }
            }
        )
    }

    // Dialog showing the exact code slice of an enclosing condition/loop/class scope
    selectedScope?.let { scope ->
        val startIdx = (scope.startLine - 1).coerceAtLeast(0)
        val endIdx = scope.endLine.coerceAtMost(codeLines.size)
        val scopeCode = if (startIdx < endIdx) {
            codeLines.subList(startIdx, endIdx).joinToString("\n")
        } else {
            ""
        }

        AlertDialog(
            onDismissRequest = { selectedScope = null },
            title = {
                Text(
                    text = "${scope.kind.uppercase()} Scope · Lines ${scope.startLine}-${scope.endLine}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = scope.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CppThemePrimary
                    )
                    Surface(
                        color = CppThemeBackground,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = scopeCode.ifBlank { "(No source lines available)" },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = CppThemeTextPrimary,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedScope = null }) { Text("Close") }
            }
        )
    }

    when {
        isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CppThemePrimary, strokeWidth = 2.dp)
        }
        errorMessage != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = errorMessage ?: "Error",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        result == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No structure data available.",
                color = CppThemeTextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        else -> {
            val data = result!!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Summary counts card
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
                        Text(
                            text = "Code Structure Summary",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CppThemeTextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CountChip("Conditions", data.conditions.total, Modifier.weight(1f))
                            if (SHOW_BOOLEAN_OPERATORS) {
                                CountChip("Booleans", data.booleans.total, Modifier.weight(1f))
                            }
                            CountChip("Loops", data.loopsSummary.total, Modifier.weight(1f))
                        }

                        HorizontalDivider(color = CppThemeDivider)

                        MetricGroup(
                            title = "Conditions",
                            items = listOf(
                                "if" to data.conditions.ifCount,
                                "else if" to data.conditions.elseIfCount,
                                "else" to data.conditions.elseCount,
                                "switch" to data.conditions.switchCount,
                                "case" to data.conditions.caseCount,
                                "default" to data.conditions.defaultCount,
                                "ternary" to data.conditions.ternaryCount
                            )
                        )

                        if (SHOW_BOOLEAN_OPERATORS) {
                            MetricGroup(
                                title = "Booleans",
                                items = listOf(
                                    "&&" to data.booleans.andCount,
                                    "||" to data.booleans.orCount,
                                    "!" to data.booleans.notCount
                                )
                            )
                        }

                        MetricGroup(
                            title = "Loops",
                            items = listOf(
                                "for" to data.loopsSummary.forCount,
                                "range-for" to data.loopsSummary.rangeForCount,
                                "while" to data.loopsSummary.whileCount,
                                "do-while" to data.loopsSummary.doWhileCount
                            )
                        )
                    }
                }

                // Functions breakdown (clickable — reuses FunctionDetailSheet)
                if (data.functions.isNotEmpty()) {
                    Text(
                        text = "Functions (${data.functions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CppThemeTextPrimary
                    )
                    data.functions.forEach { fn ->
                        FunctionStructureCard(
                            fn = fn,
                            onClick = { onFunctionClick(fn.name) }
                        )
                    }
                }

                // Loops with clickable scope chains
                if (data.loops.isNotEmpty()) {
                    Text(
                        text = "Loops & Scopes (${data.loops.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CppThemeTextPrimary
                    )
                    data.loops.forEach { loop ->
                        LoopStructureCard(
                            loop = loop,
                            onClick = { selectedLoop = loop }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun MetricGroup(title: String, items: List<Pair<String, Int>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = CppThemeTextPrimary
        )
        items.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { (label, count) ->
                    Surface(
                        color = if (count > 0) CppThemePrimarySubtle else CppThemeBackground,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (count > 0) CppThemePrimary.copy(alpha = 0.25f) else CppThemeDivider
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (count > 0) CppThemeTextPrimary else CppThemeTextSecondary,
                                maxLines = 1
                            )
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (count > 0) CppThemePrimary else CppThemeTextSecondary
                            )
                        }
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CountChip(label: String, count: Int, modifier: Modifier = Modifier) {
    Surface(
        color = CppThemePrimarySubtle,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CppThemePrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = CppThemeTextSecondary
            )
        }
    }
}

@Composable
private fun FunctionStructureCard(
    fn: FunctionBreakdown,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = CppThemeSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CppThemeDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${fn.name}()",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = CppThemeTextPrimary
                    )
                    Text(
                        text = "Lines ${fn.startLine}-${fn.endLine} (${fn.lineCount})",
                        style = MaterialTheme.typography.labelSmall,
                        color = CppThemeTextSecondary
                    )
                }
                Text(
                    text = if (SHOW_BOOLEAN_OPERATORS) {
                        "Conditions: ${fn.conditions.total}  ·  Booleans: ${fn.booleans.total}  ·  Loops: ${fn.loops.total}"
                    } else {
                        "Conditions: ${fn.conditions.total}  ·  Loops: ${fn.loops.total}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = CppThemeTextSecondary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open function details",
                tint = CppThemeTextSecondary
            )
        }
    }
}

@Composable
private fun LoopStructureCard(
    loop: LoopDetail,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = CppThemeSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CppThemeDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "#${loop.id} ${loop.loopType.uppercase()} · depth ${loop.nestingDepth}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = CppThemePrimary
                    )
                    Text(
                        text = "Lines ${loop.startLine}-${loop.endLine}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CppThemeTextSecondary
                    )
                }
                Text(
                    text = loop.header,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = CppThemeTextPrimary,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Inspect loop and scope",
                tint = CppThemeTextSecondary
            )
        }
    }
}
