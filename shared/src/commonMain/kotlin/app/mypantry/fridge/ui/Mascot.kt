package app.mypantry.fridge.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.AppTheme
import app.mypantry.fridge.domain.Mood
import app.mypantry.fridge.resources.Res
import app.mypantry.fridge.resources.mascot_bonfire
import app.mypantry.fridge.resources.mascot_christmas
import app.mypantry.fridge.resources.mascot_classic
import app.mypantry.fridge.resources.mascot_easter
import app.mypantry.fridge.resources.mascot_halloween
import app.mypantry.fridge.resources.mascot_midautumn
import app.mypantry.fridge.resources.mascot_tet
import kotlin.math.PI
import kotlin.math.cos
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Seconds since this composable started (or [key] changed); stays 0 when not [running]. Read it only in draw/layer lambdas. */
@Composable
internal fun rememberClock(running: Boolean, key: Any? = Unit): State<Float> {
    val s = remember(key) { mutableFloatStateOf(0f) }
    if (running) LaunchedEffect(key) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { s.floatValue = (it - start) / 1_000_000_000f }
    }
    return s
}

/** Piecewise-linear keyframes: pairs of (fraction 0..1, value). */
internal fun keyframes(f: Float, vararg kf: Pair<Float, Float>): Float {
    for (i in 1 until kf.size) {
        val (f1, v1) = kf[i]
        val (f0, v0) = kf[i - 1]
        if (f <= f1) return if (f1 == f0) v1 else v0 + (v1 - v0) * ((f - f0) / (f1 - f0)).coerceIn(0f, 1f)
    }
    return kf.last().second
}

private fun frac(t: Float, period: Float) = ((t % period) + period) % period / period

/** The painted mascot for each theme (textured image, no face). */
private val images: Map<AppTheme, DrawableResource> = mapOf(
    AppTheme.Classic to Res.drawable.mascot_classic,
    AppTheme.Christmas to Res.drawable.mascot_christmas,
    AppTheme.Tet to Res.drawable.mascot_tet,
    AppTheme.MidAutumn to Res.drawable.mascot_midautumn,
    AppTheme.Halloween to Res.drawable.mascot_halloween,
    AppTheme.Bonfire to Res.drawable.mascot_bonfire,
    AppTheme.Easter to Res.drawable.mascot_easter,
)

/**
 * The theme's mascot: just the painted image, no face. Mood shows by motion only: Calm bobs
 * gently, Happy hops three times, Worried shakes. Still when reduced motion ("Remove
 * animations") is on. Decorative: no semantics.
 */
@Composable
fun Mascot(theme: AppTheme, mood: Mood, size: Dp, modifier: Modifier = Modifier) {
    val moving = !rememberReducedMotion()
    val clock = rememberClock(moving, key = mood)
    Image(
        painterResource(images.getValue(theme)), contentDescription = null, contentScale = ContentScale.Fit,
        modifier = modifier.size(size).clearAndSetSemantics {}.graphicsLayer {
            if (!moving) return@graphicsLayer
            val t = clock.value
            when (mood) {
                Mood.Calm -> translationY = -2.dp.toPx() * (1 - cos(frac(t, 3f) * 2 * PI.toFloat())) / 2
                Mood.Worried -> rotationZ = keyframes(frac(t, 2.2f),
                    0f to 0f, 0.1f to -5f, 0.2f to 5f, 0.3f to -4f, 0.4f to 4f, 0.5f to 0f, 1f to 0f)
                Mood.Happy -> if (t < 2.1f) { // mhop × 3
                    val p = frac(t, 0.7f)
                    translationY = keyframes(p, 0f to 0f, 0.4f to -7f, 0.7f to 0f, 1f to 0f).dp.toPx()
                    val s = keyframes(p, 0f to 1f, 0.4f to 1.06f, 0.7f to 0.96f, 1f to 1f)
                    scaleX = s; scaleY = s
                }
            }
        },
    )
}
