package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.ui.theme.*

/**
 * Tab 1: Detailed Explanation Only View
 */

@Composable
internal fun ExplanationTabView(explanation: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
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
                    text = "Detailed Explanation",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CppThemeTextPrimary
                )
            }
            DocCopyButton(textToCopy = explanation, label = "Copy")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            color = CppThemeSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CppThemeDivider),
            modifier = Modifier.fillMaxWidth()
        ) {
            TypewriterText(
                text = explanation.ifBlank { "No explanation generated for this snippet." },
                style = MaterialTheme.typography.bodyMedium,
                color = CppThemeTextPrimary,
                lineHeight = 24.sp,
                modifier = Modifier.padding(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}
