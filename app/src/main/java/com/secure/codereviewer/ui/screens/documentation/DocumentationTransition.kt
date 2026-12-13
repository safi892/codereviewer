package com.secure.codereviewer.ui.screens.documentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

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
