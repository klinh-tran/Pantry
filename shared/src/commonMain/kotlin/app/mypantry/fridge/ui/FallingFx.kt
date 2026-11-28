package app.mypantry.fridge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.mypantry.fridge.domain.AppTheme
import app.mypantry.fridge.domain.FxKind
import app.mypantry.fridge.domain.FxMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Sprite size in dp and aspect (w, h), from the demo's BASE / ASP tables. */
private val base = mapOf(
    FxKind.Flake to 13f, FxKind.Envelope to 14f, FxKind.Mooncake to 18f, FxKind.Lantern to 22f, FxKind.Candy to 15f,
    FxKind.Egg to 15f, FxKind.Carrot to 14f, FxKind.Flower to 15f,
)
private val aspect = mapOf(
    FxKind.Flake to (1f to 1f), FxKind.Envelope to (1f to 1.4f), FxKind.Mooncake to (1f to 1f), FxKind.Lantern to (0.8f to 1f),
    FxKind.Candy to (1.6f to 1f), FxKind.Egg to (1f to 1.3f), FxKind.Carrot to (0.86f to 1.5f), FxKind.Flower to (1f to 1f),
)

/**
 * Full-screen decorative overlay. Draws only; it has no pointer input so every tap goes through,
 * and no semantics so TalkBack ignores it. Callers skip it when effects are off or motion is reduced.
 */
@Composable
fun FallingEffects(theme: AppTheme, modifier: Modifier = Modifier) {
    if (!theme.hasFx) return
    val clock = rememberClock(running = true, key = theme)
    val colors = theme.particles.map { Color(it) }
    Canvas(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val t = clock.value
        when (theme.mode) {
            FxMode.Down -> drawFalling(theme.kinds, colors, t)
            FxMode.Burst -> drawFireworks(colors, t)
            FxMode.None -> Unit
        }
    }
}

private fun easeInOut(x: Float) = (1 - cos(x * PI.toFloat())) / 2

/** 12 drifting sprites: demo's driftDown + swayFx / spinFx, sized in dp. */
private fun DrawScope.drawFalling(kinds: List<FxKind>, colors: List<Color>, t: Float) {
    val dp = density
    val w = size.width; val h = size.height
    for (k in 0 until 12) {
        val kind = kinds[k % kinds.size]
        val delay = (k * 0.9f) % 7f
        if (t < delay) continue
        val dur = 9f + (k % 4) * 2f
        val p = ((t - delay) % dur) / dur
        val sz = (base.getValue(kind) + (k % 3) * 4f) * dp
        val (ax, ay) = aspect.getValue(kind)
        val sw = sz * ax; val sh = sz * ay
        val x = ((k * 8.3f + 3f) % 90f) / 100f * w + 22f * dp * p
        val y = -40f * dp + p * (h + 80f * dp)
        val alpha = if (p < 0.1f) 0.85f * p / 0.1f else 0.85f - 0.6f * (p - 0.1f) / 0.9f
        val angle = if (kind == FxKind.Flake) {
            360f * (t / (6f + (k % 3) * 2f) % 1f)
        } else {
            val ph = t / (2.4f + (k % 3) * 0.6f)
            val e = easeInOut(ph - floor(ph))
            if (floor(ph).toInt() % 2 == 0) -24f + 48f * e else 24f - 48f * e
        }
        rotate(angle, pivot = Offset(x + sw / 2, y + sh / 2)) {
            drawArt(sprites.getValue(kind), x, y, sw, sh, colors[k % colors.size], alpha)
        }
    }
}

private const val SHELLS = 6
private const val RISE = 0.9f
private const val LIFE = 1.9f
private const val DRAG = 2.6f

/**
 * Realistic-ish fireworks: each shell rises with a fading trail, then bursts into two rings of sparks
 * that slow down with air drag, fall under gravity, flicker and fade. Every cycle picks a new spot.
 */
private fun DrawScope.drawFireworks(colors: List<Color>, t: Float) {
    val dp = density
    val w = size.width; val h = size.height
    val gravity = 70f * dp
    val reach = min(w, h)
    for (k in 0 until SHELLS) {
        val period = 3.4f + (k % 3) * 0.6f
        val local = t - (k * 0.7f) % 5f
        if (local < 0f) continue
        val cycle = floor(local / period).toInt()
        val tau = local - cycle * period
        val rnd = Random(k * 7919 + cycle * 104729)
        val tx = w * (0.1f + 0.8f * rnd.nextFloat())
        val ty = h * (0.08f + 0.42f * rnd.nextFloat())
        val sx = tx + (rnd.nextFloat() - 0.5f) * w * 0.12f
        val main = colors[(k + cycle) % colors.size]
        val second = colors[(k + cycle + 1) % colors.size]
        val radius = reach * (0.16f + 0.08f * rnd.nextFloat())

        if (tau < RISE) { // rising shell with trail
            fun at(s: Float): Offset {
                val e = 1 - (1 - (s / RISE).coerceIn(0f, 1f)).pow(3)
                return Offset(sx + (tx - sx) * e, h + (ty - h) * e)
            }
            val head = at(tau)
            drawLine(lerp(main, Color.White, 0.3f), at((tau - 0.18f).coerceAtLeast(0f)), head, 2f * dp, StrokeCap.Round, alpha = 0.45f)
            drawCircle(lerp(main, Color.White, 0.5f), 2.2f * dp, head, alpha = 0.95f)
            continue
        }
        val e = tau - RISE
        if (e > LIFE) continue
        val life = e / LIFE
        if (e < 0.18f) { // flash
            drawCircle(Color(0xFFFFF6D6), radius * 0.35f * (e / 0.18f), Offset(tx, ty), alpha = 0.7f * (1 - e / 0.18f))
        }
        val ring = { count: Int, speed: Float, color: Color, dotDp: Float ->
            for (i in 0 until count) {
                val a = 2 * PI.toFloat() * i / count + rnd.nextFloat() * 0.18f
                val v = speed * (0.75f + 0.25f * rnd.nextFloat()) * DRAG
                fun pos(s: Float): Offset {
                    val travel = v / DRAG * (1 - exp(-DRAG * s))
                    val g = gravity / DRAG * (s - (1 - exp(-DRAG * s)) / DRAG)
                    return Offset(tx + cos(a) * travel, ty + sin(a) * travel + g)
                }
                var alpha = (1 - life).pow(1.6f)
                if (life > 0.55f) alpha *= 0.55f + 0.45f * sin(e * 38f + i * 1.7f).coerceAtLeast(0f)
                val p = pos(e)
                val c = if (i % 3 == 0) lerp(color, Color.White, 0.45f) else color
                drawLine(c, pos((e - 0.12f).coerceAtLeast(0f)), p, 1.5f * dp, StrokeCap.Round, alpha = alpha * 0.55f)
                drawCircle(c, dotDp * dp * 3f * (1 - 0.5f * life), p, alpha = alpha * 0.15f) // soft glow
                drawCircle(c, dotDp * dp * (1 - 0.5f * life), p, alpha = alpha)
            }
        }
        ring(38, radius, main, 2.2f)
        ring(16, radius * 0.45f, second, 1.8f)
    }
}
