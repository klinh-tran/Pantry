package app.mypantry.fridge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

const val CHEER_MS = 2600L

fun streakLabel(days: Int): String = if (days == 1) "1-day streak" else "$days-day streak"

/** Small celebration pill at the top; pops in (when [motion]) and hides itself after [CHEER_MS], or when swiped away. */
@Composable
fun CheerBanner(cheer: Cheer?, motion: Boolean, onDone: (Long) -> Unit) {
    cheer ?: return
    key(cheer.id) {
        val pop = remember { Animatable(if (motion) 0f else 1f) }
        LaunchedEffect(Unit) {
            if (motion) pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
        // Held cheers (e.g. "Added N" during the hop) start counting only once released.
        LaunchedEffect(cheer.held) { if (!cheer.held) { delay(CHEER_MS); onDone(cheer.id) } }
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 72.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.TopCenter) {
          SwipeToDismiss(cheer.id, motion, onDismiss = { onDone(cheer.id) }) { a11y ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }.then(a11y)
                    .graphicsLayer {
                        val p = pop.value
                        scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p
                        rotationZ = -4f * (1f - p)
                        alpha = p.coerceIn(0f, 1f)
                    },
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Decorative: the message says it all.
                        Icon(LineIcons.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(cheer.message, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                    cheer.streak?.takeIf { it > 0 }?.let {
                        Text(streakLabel(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
          }
        }
    }
}
