package com.secure.codereviewer.ui.screens.documentation

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.api.DiffRow
import com.secure.codereviewer.ui.theme.*

/**
 * Tactile copy button with toast feedback.
 * Guaranteed never to wrap or squish vertically.
 */
@Composable
internal fun DocCopyButton(textToCopy: String, label: String = "Copy") {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    OutlinedButton(
        onClick = {
            if (textToCopy.isNotBlank()) {
                clipboardManager.setText(AnnotatedString(textToCopy))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, CppThemeDivider),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CppThemeTextPrimary),
        modifier = Modifier.height(32.dp)
    ) {
        Icon(
            Icons.Outlined.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = CppThemeTextSecondary
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** One unified-diff row, with a text marker so colour is never the only signal. */
@Composable
internal fun DiffLine(row: DiffRow) {
    val background: Color
    val markerColor: Color
    val marker: String
    when (row.kind) {
        "added" -> {
            background = CppThemeSuccessSubtle
            markerColor = CppThemeSuccess
            marker = "+"
        }
        "removed" -> {
            background = CppThemeErrorSubtle
            markerColor = CppThemeError
            marker = "−"
        }
        else -> {
            background = CppThemeSurfaceMuted
            markerColor = CppThemeTextTertiary
            marker = " "
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = marker,
            color = markerColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.width(14.dp)
        )
        Text(
            text = row.text,
            color = CppThemeTextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
        )
    }
}

/**
 * One-line affordance for the tappable-call feature.
 *
 * Underlined names alone look like ordinary emphasis, and the empty case looks
 * like a broken feature. Saying which one it is takes a single line and saves
 * the user from guessing.
 */
@Composable
internal fun CallableHint(visible: Boolean, hasFunctions: Boolean) {
    if (!visible) return
    Text(
        text = if (hasFunctions) {
            "Tap an underlined function name to open its full docs."
        } else {
            "This result has no per-function data, so calls are not tappable. Re-run Analyze against the updated backend."
        },
        style = MaterialTheme.typography.labelSmall,
        color = if (hasFunctions) CppThemeTextSecondary else CppThemeTextTertiary,
        modifier = Modifier.padding(top = 8.dp)
    )
}
