package au.com.boundless_systems.estatelog.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale

// Stateful FAB composable
@Composable
fun VoiceAssistantFAB(
    isActive: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    // FAB pulses when active — pure state reflection
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.15f else 1f,
        animationSpec = if (isActive) {
            infiniteRepeatable(
                animation = tween(600),
                repeatMode = RepeatMode.Reverse
            )
        } else {
            spring()
        }
    )

    FloatingActionButton(
        onClick = onTap,
        modifier = modifier.scale(scale),
        containerColor = if (isActive) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        }
    ) {
        Icon(
            imageVector = if (isActive) {
                Icons.Default.Stop
            } else {
                Icons.Default.Mic
            },
            contentDescription = if (isActive) {
                "Stop recording"
            } else {
                "Start voice assistant"
            }
        )
    }
}