package com.secure.codereviewer.ui.screens.common.controls

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.ui.theme.CppThemeError
import com.secure.codereviewer.ui.theme.CppThemeErrorSubtle
import com.secure.codereviewer.ui.theme.CppThemeSuccess
import com.secure.codereviewer.ui.theme.CppThemeSuccessSubtle
import com.secure.codereviewer.ui.theme.CppThemeWarning
import com.secure.codereviewer.ui.theme.CppThemeWarningSubtle

/** Semantic tone for the reusable status badge. */
enum class StatusTone {
    Neutral,
    Success,
    Warning,
    Error
}

/** Compact status label using the app's semantic palette. */
@Composable
fun CommonStatusBadge(
    text: String,
    tone: StatusTone = StatusTone.Neutral,
    modifier: Modifier = Modifier
) {
    val (containerColor, contentColor) = when (tone) {
        StatusTone.Neutral -> MaterialTheme.colorScheme.surfaceVariant to
            MaterialTheme.colorScheme.onSurfaceVariant
        StatusTone.Success -> CppThemeSuccessSubtle to CppThemeSuccess
        StatusTone.Warning -> CppThemeWarningSubtle to CppThemeWarning
        StatusTone.Error -> CppThemeErrorSubtle to CppThemeError
    }

    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor
        )
    }
}
