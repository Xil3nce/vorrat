package de.frelina.vorrat.ui.winter

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.frelina.vorrat.R
import de.frelina.vorrat.ui.theme.WinterDecorColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Höhe der unteren Leiste samt Abstand (72 dp + 4 dp) plus etwas Luft darüber. */
private val ABOVE_NAV_BAR = 76.dp + 10.dp
private val SPRITE_HEIGHT = 60.dp
private const val SPRITE_RATIO = 387f / 320f

/**
 * Rentier mit goldenem Sternenschweif: fliegt beim Start, bei Rückkehr aus dem Hintergrund und danach alle 60 s
 * in ~4 s von links nach rechts knapp über der unteren Leiste. Ist [paused] wahr (Kamera), fällt der Flug aus.
 * [areaSize] = Größe der Overlay-Fläche in Pixeln.
 */
@Composable
fun ReindeerFlight(paused: Boolean, areaSize: () -> IntSize, modifier: Modifier = Modifier) {
    val isPaused by rememberUpdatedState(paused)
    val frames = listOf(
        ImageBitmap.imageResource(R.drawable.winter_reindeer_1),
        ImageBitmap.imageResource(R.drawable.winter_reindeer_2),
        ImageBitmap.imageResource(R.drawable.winter_reindeer_3),
        ImageBitmap.imageResource(R.drawable.winter_reindeer_4),
    )
    val density = LocalDensity.current
    val navInset = WindowInsets.navigationBars.getBottom(density)
    val spriteH = with(density) { SPRITE_HEIGHT.toPx() }
    val spriteW = spriteH * SPRITE_RATIO
    val aboveBar = with(density) { ABOVE_NAV_BAR.toPx() }
    val arc = with(density) { 26.dp.toPx() }
    val bob = with(density) { 5.dp.toPx() }
    val scheduler = remember { ReindeerScheduler() }
    var flying by remember { mutableStateOf(false) }
    val clock = remember { mutableLongStateOf(0L) }
    val particles = remember { ArrayList<TrailParticle>() }

    fun spritePosition(elapsed: Long): Offset {
        val area = areaSize()
        val t = elapsed.toFloat() / ReindeerScheduler.FLIGHT_MS
        val baseTop = area.height - navInset - aboveBar - spriteH
        val (x, y) = ReindeerPath.position(t, area.width.toFloat(), spriteW, baseTop, arc, bob)
        return Offset(x, y)
    }

    suspend fun fly() {
        if (isPaused) return
        // Beim App-Start ist die Fläche evtl. noch nicht vermessen: ein paar Bilder abwarten.
        repeat(10) { if (areaSize().width == 0) withFrameMillis { } }
        if (areaSize().width == 0) return
        particles.clear()
        clock.longValue = 0L
        flying = true
        val random = Random.Default
        val start = withFrameMillis { it }
        var elapsed = 0L
        while (elapsed < ReindeerScheduler.FLIGHT_MS + TrailParticle.LIFE_MS && !isPaused) {
            elapsed = withFrameMillis { it } - start
            if (elapsed < ReindeerScheduler.FLIGHT_MS) {
                // Schweif entsteht am Hinterteil (Rentier blickt nach rechts).
                val pos = spritePosition(elapsed)
                repeat(2) {
                    val star = random.nextInt(3) != 0
                    particles += TrailParticle(
                        bornMs = elapsed,
                        x = pos.x + spriteW * (0.12f + random.nextFloat() * 0.12f),
                        y = pos.y + spriteH * (0.45f + random.nextFloat() * 0.25f),
                        sizePx = density.density * (if (star) 3f + random.nextFloat() * 4f else 1.2f + random.nextFloat() * 1.6f),
                        star = star,
                        gold = random.nextInt(4) != 0,
                        driftX = density.density * (random.nextFloat() - 0.7f) * 10f,
                        driftY = density.density * (4f + random.nextFloat() * 8f),
                        twinkle = random.nextFloat() * 2f * PI.toFloat(),
                    )
                }
            }
            particles.removeAll { !it.alive(elapsed) }
            clock.longValue = elapsed
        }
        particles.clear()
        flying = false
    }

    LaunchedEffect(Unit) {
        ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                if (scheduler.onForeground(SystemClock.elapsedRealtime())) fly()
                while (true) {
                    val wait = scheduler.millisUntilNext(SystemClock.elapsedRealtime()) ?: break
                    delay(wait)
                    if (scheduler.takeDue(SystemClock.elapsedRealtime())) fly()
                }
            } finally {
                scheduler.onBackground()
                particles.clear()
                flying = false
            }
        }
    }

    if (!flying) return
    val star = remember { fourPointStar() }
    Canvas(modifier.fillMaxSize()) {
        val elapsed = clock.longValue
        particles.forEach { p ->
            val age = elapsed - p.bornMs
            val alpha = TrailParticle.alphaAt(age) * TrailParticle.sparkle(age, p.twinkle)
            if (alpha <= 0f) return@forEach
            val s = p.sizePx * TrailParticle.scaleAt(age)
            val center = Offset(p.x + p.driftX * age / 1_000f, p.y + p.driftY * age / 1_000f)
            val color = if (p.gold) WinterDecorColors.Gold else WinterDecorColors.WarmWhite
            if (p.star) {
                drawCircle(color.copy(alpha = alpha * 0.25f), radius = s * 1.2f, center = center)
                translate(center.x, center.y) {
                    scale(s, s, pivot = Offset.Zero) { drawPath(star, color.copy(alpha = alpha)) }
                }
            } else {
                drawCircle(color.copy(alpha = alpha), radius = s, center = center)
            }
        }
        if (elapsed < ReindeerScheduler.FLIGHT_MS) {
            val pos = spritePosition(elapsed)
            drawImage(
                frames[ReindeerPath.frameAt(elapsed)],
                dstOffset = IntOffset(pos.x.toInt(), pos.y.toInt()),
                dstSize = IntSize(spriteW.toInt(), spriteH.toInt()),
            )
        }
    }
}

/** Vierzackiger Stern mit Radius 1 um den Ursprung. */
private fun fourPointStar(): Path = Path().apply {
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4f - PI.toFloat() / 2f
        val r = if (i % 2 == 0) 1f else 0.28f
        val x = cos(a) * r
        val y = sin(a) * r
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
