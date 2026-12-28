package ph.musicka.app.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Spinning Vinyl Record presentation for Now Playing.
 * Features visible concentric grooves, a Crimson center ring (#E11D48),
 * 0.5.dp Crimson glass-rim border, and smooth lifecycle-aware rotation during playback.
 */
@Composable
fun SpinningVinylArtwork(
    isPlaying: Boolean,
    enabled: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }

    val shouldAnimate = isPlaying && !reduceMotion
    val infiniteTransition = rememberInfiniteTransition(label = "vinylRotationTransition")
    val rotationAngle by if (shouldAnimate) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
            ),
            label = "vinylRotationAngle",
        )
    } else {
        rememberUpdatedState(0f)
    }

    val crimsonAccent = Color(0xFFE11D48)
    val vinylDiscColor = Color(0xFF111115)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize()
                .clip(CircleShape)
                .background(vinylDiscColor)
                .border(0.5.dp, crimsonAccent.copy(alpha = 0.20f), CircleShape)
                .graphicsLayer {
                    rotationZ = rotationAngle
                },
            contentAlignment = Alignment.Center,
        ) {
            // Vinyl grooves background
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerOffset = center
                val maxRadius = size.minDimension / 2f

                // Concentric vinyl groove rings
                val grooveRatios = listOf(0.92f, 0.84f, 0.76f, 0.68f, 0.60f)
                grooveRatios.forEach { ratio ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.05f),
                        radius = maxRadius * ratio,
                        center = centerOffset,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }

            // Center Album Artwork Label surrounded by Crimson ring
            Box(
                modifier = Modifier
                    .fillMaxSize(0.50f)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .border(2.5.dp, crimsonAccent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                content()

                // Center spindle hole
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF09090B))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                )
            }
        }
    }
}
