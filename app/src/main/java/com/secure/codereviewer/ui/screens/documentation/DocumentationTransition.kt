package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.delay

/**
 * Enter transition for the Documentation screen.
 *
 * The screen is swapped in by MainApp the moment Analyze or Optimize returns,
 * so this is the only place that animates that arrival: the whole screen drops
 * in from above while fading in. The first frame is deliberately empty so the
 * animation has somewhere to start from.
 */
@Composable
internal fun DocumentationEnterTransition(content: @Composable () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    AnimatedVisibility(
        visible = entered,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(durationMillis = 380)
        ) + fadeIn(animationSpec = tween(durationMillis = 380)),
        modifier = Modifier
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            content()
        }
    }
}

/**
 * Reveals [text] a few characters at a time when the screen opens.
 *
 * Kept independent of the payload so it also works for history rows. Once the
 * full text is visible it behaves exactly like a normal [Text], and a new
 * payload restarts the reveal.
 */
@Composable
internal fun TypewriterText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null
) {
    var shown by remember(text) { mutableIntStateOf(0) }

    LaunchedEffect(text) {
        shown = 0
        while (shown < text.length) {
            delay(12)
            shown = (shown + 3).coerceAtMost(text.length)
        }
    }

    Text(
        text = text.take(shown),
        modifier = modifier,
        style = style,
        color = color,
        lineHeight = lineHeight,
        textAlign = textAlign
    )
}
