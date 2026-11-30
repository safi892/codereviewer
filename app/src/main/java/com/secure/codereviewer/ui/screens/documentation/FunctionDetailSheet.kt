package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.data.api.FunctionAnalysisItem
import com.secure.codereviewer.ui.theme.*

/**
 * Popup shown when the user taps a function call in the Code tab.
 *
 * The body reuses [FunctionDetailView] from the Functions tab, so both entry
 * points describe a function in exactly the same way: Doxygen block, full
 * code, structured parameters and return type, and an explanation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FunctionDetailSheet(
    name: String,
    analysis: FunctionAnalysisItem?,
    onDismiss: () -> Unit,
    onOpenInEditor: ((String) -> Unit)?
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Function details",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = CppThemeTextSecondary
                )
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }

            if (analysis != null) {
                FunctionDetailView(
                    name = name,
                    analysis = analysis,
                    optimization = null,
                    onOpenInEditor = onOpenInEditor
                )
            } else {
                // Only possible for an optimize-only result, where the backend
                // returns per-function rewrites but no analysis documents.
                Surface(
                    color = CppThemeSurfaceMuted,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No stored documentation for $name. This call came from an older analysis or an optimize-only result.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CppThemeTextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}
