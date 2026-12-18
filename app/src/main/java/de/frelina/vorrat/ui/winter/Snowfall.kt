package de.frelina.vorrat.ui.winter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import de.frelina.vorrat.ui.theme.WinterDecorColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Alle 20–40 s eine Welle aus 3–6 Schneeflocken, die über 6–10 s herabfallen, pendeln und sich drehen.
 * Zwischen den Wellen ist nichts in der Komposition (keine Bild-Schleife). Ist [paused] wahr, fällt die
 * Welle aus bzw. bricht ab.
 */
@Composable
fun Snowfall(paused: Boolean, modifier: Modifier = Modifier) {
    val isPaused by rememberUpdatedState(paused)
    var wave by remember { mutableStateOf<List<Flake>?>(null) }
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val random = Random.Default
        delay(SnowSchedule.FIRST_WAVE_DELAY_MS)
        while (true) {
            if (!isPaused) {
                val flakes = SnowSchedule.wave(random)
                val duration = SnowSchedule.waveDurationMs(flakes)
                clock.longValue = 0L
                wave = flakes
                val start = withFrameMillis { it }
                while (clock.longValue < duration && !isPaused) {
                    clock.longValue = withFrameMillis { it } - start
                }
                wave = null
            }
            delay(SnowSchedule.nextGapMs(random))
        }
    }
    val shape = remember { snowflakeShape() }
    val flakes = wave ?: return
    Canvas(modifier.fillMaxSize()) {
        val elapsed = clock.longValue
        flakes.forEach { flake ->
            val p = flake.progress(elapsed) ?: return@forEach
            val radius = flake.sizeDp * density / 2
            val x = flake.x * size.width + flake.swayAt(p) * density
            val y = -radius + p * (size.height + 2 * radius)
            translate(x, y) {
                drawCircle(
                    Brush.radialGradient(
                        0f to WinterDecorColors.Snow.copy(alpha = 0.28f),
                        1f to WinterDecorColors.Snow.copy(alpha = 0f),
                        center = Offset.Zero, radius = radius * 1.3f,
                    ),
                    radius = radius * 1.3f, center = Offset.Zero,
                )
                rotate(flake.rotationAt(p), pivot = Offset.Zero) {
                    scale(radius, radius, pivot = Offset.Zero) {
                        drawPath(
                            shape,
                            WinterDecorColors.Snow.copy(alpha = 0.92f),
                            style = Stroke(width = 1.3f * density / radius, cap = StrokeCap.Round),
                        )
                    }
                }
                drawCircle(WinterDecorColors.Snow, radius = radius * 0.16f, center = Offset.Zero)
            }
        }
    }
}

/** Sechsarmiger Kristall mit Radius 1 um den Ursprung. */
private fun snowflakeShape(): Path = Path().apply {
    for (i in 0 until 6) {
        val a = i * PI.toFloat() / 3f
        val dx = cos(a)
        val dy = sin(a)
        moveTo(0f, 0f)
        lineTo(dx, dy)
        listOf(0.5f to 0.3f, 0.75f to 0.2f).forEach { (pos, len) ->
            val bx = dx * pos
            val by = dy * pos
            for (side in listOf(-1f, 1f)) {
                val b = a + side * PI.toFloat() / 4f
                moveTo(bx, by)
                lineTo(bx + cos(b) * len, by + sin(b) * len)
            }
        }
    }
}
