package de.frelina.vorrat.ui.winter

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.frelina.vorrat.R
import de.frelina.vorrat.ui.theme.WinterDecorColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------- Eiszapfen + Lichterkette

private const val GARLAND_DP = 28

/**
 * Eiszapfen und durchhängende Lichterkette an der Oberkante, direkt unter der Statusleiste (max. 28 dp hoch).
 * Mit [animate] funkeln einzelne Lämpchen nacheinander auf (Bilder nur während des Funkelns), sonst ruhig.
 */
@Composable
fun TopGarland(animate: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val statusBar = WindowInsets.statusBars.getTop(density)
    val twinkleLamp = remember { mutableIntStateOf(-1) }
    val twinkle = remember { Animatable(0f) }
    LaunchedEffect(animate) {
        if (!animate) {
            twinkleLamp.intValue = -1
            return@LaunchedEffect
        }
        val random = Random.Default
        while (true) {
            delay(random.nextLong(700, 2_200))
            twinkleLamp.intValue = random.nextInt(0, 64)
            twinkle.snapTo(0f)
            twinkle.animateTo(1f, tween(1_500, easing = LinearEasing))
            twinkleLamp.intValue = -1
        }
    }
    val heightDp = with(density) { statusBar.toDp() } + GARLAND_DP.dp
    androidx.compose.foundation.layout.Spacer(
        modifier
            .fillMaxWidth()
            .height(heightDp)
            .drawWithCache {
                val top = statusBar.toFloat()
                val icicles = buildIcicles(size.width, top, density.density)
                val lamps = ArrayList<Lamp>()
                val wire = buildWire(size.width, top, density.density, lamps)
                val glowRadius = 8.dp.toPx()
                val bulbRadius = 2.6.dp.toPx()
                val wireStroke = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round)
                val shineStroke = Stroke(0.9.dp.toPx(), cap = StrokeCap.Round)
                onDrawBehind {
                    // Schneekante, an der die Eiszapfen hängen.
                    drawRect(
                        Brush.verticalGradient(
                            0f to WinterDecorColors.Snow.copy(alpha = 0.55f),
                            1f to WinterDecorColors.Snow.copy(alpha = 0f),
                            startY = top, endY = top + 3.dp.toPx(),
                        ),
                        topLeft = Offset(0f, top), size = Size(size.width, 3.dp.toPx()),
                    )
                    icicles.forEach { ice ->
                        drawPath(
                            ice.path,
                            Brush.verticalGradient(
                                0f to WinterDecorColors.IceLight.copy(alpha = 0.55f),
                                1f to WinterDecorColors.IceMid.copy(alpha = 0.12f),
                                startY = top, endY = top + ice.length,
                            ),
                        )
                        drawLine(
                            WinterDecorColors.Snow.copy(alpha = 0.6f),
                            Offset(ice.x - ice.width * 0.18f, top + 1f),
                            Offset(ice.x - ice.width * 0.05f, top + ice.length * 0.55f),
                            strokeWidth = shineStroke.width, cap = StrokeCap.Round,
                        )
                    }
                    drawPath(wire, WinterDecorColors.Wire, style = wireStroke)
                    val active = twinkleLamp.intValue.takeIf { it >= 0 }?.rem(lamps.size.coerceAtLeast(1))
                    val pulse = if (active != null) sin(PI.toFloat() * twinkle.value) else 0f
                    lamps.forEachIndexed { i, lamp -> drawLamp(lamp, bulbRadius, glowRadius, if (i == active) pulse else 0f) }
                }
            },
    )
}

private class Icicle(val x: Float, val width: Float, val length: Float, val path: Path)

private class Lamp(val center: Offset, val color: Color)

private fun buildIcicles(width: Float, top: Float, density: Float): List<Icicle> {
    val random = Random(1225)
    val result = ArrayList<Icicle>()
    var x = random.nextFloat() * 8f * density
    while (x < width) {
        val w = (3f + random.nextFloat() * 3.5f) * density
        // Meist kurz, ab und zu ein langer Zapfen.
        val len = (if (random.nextInt(5) == 0) 16f + random.nextFloat() * 8f else 5f + random.nextFloat() * 10f) * density
        val tipShift = (random.nextFloat() - 0.5f) * w * 0.5f
        val path = Path().apply {
            moveTo(x - w / 2, top)
            quadraticTo(x - w * 0.35f, top + len * 0.55f, x + tipShift, top + len)
            quadraticTo(x + w * 0.3f, top + len * 0.5f, x + w / 2, top)
            close()
        }
        result += Icicle(x, w, len, path)
        x += (9f + random.nextFloat() * 9f) * density
    }
    return result
}

/** Draht in Bögen zwischen Haken alle ~72 dp; je Bogen drei Lämpchen (meist gold, mal rot oder grün). */
private fun buildWire(width: Float, top: Float, density: Float, lamps: MutableList<Lamp>): Path {
    val span = 72f * density
    val hookY = top + 2f * density
    val sag = 11f * density
    val count = (width / span).toInt().coerceAtLeast(1) + 1
    val step = width / (count - 1).coerceAtLeast(1)
    val path = Path()
    var lampIndex = 0
    for (i in 0 until count - 1) {
        val x0 = i * step
        val x1 = x0 + step
        val cx = (x0 + x1) / 2
        val cy = hookY + 2 * sag
        if (i == 0) path.moveTo(x0, hookY)
        path.quadraticTo(cx, cy, x1, hookY)
        listOf(0.22f, 0.5f, 0.78f).forEach { t ->
            val u = 1 - t
            val px = u * u * x0 + 2 * u * t * cx + t * t * x1
            val py = u * u * hookY + 2 * u * t * cy + t * t * hookY
            val color = when {
                lampIndex % 5 == 2 -> WinterDecorColors.LampRed
                lampIndex % 7 == 4 -> WinterDecorColors.LampGreen
                else -> WinterDecorColors.Gold
            }
            lamps += Lamp(Offset(px, py + 3.5f * density), color)
            lampIndex++
        }
    }
    return path
}

private fun DrawScope.drawLamp(lamp: Lamp, bulb: Float, glow: Float, pulse: Float) {
    val r = glow * (1f + 0.7f * pulse)
    drawCircle(
        Brush.radialGradient(
            0f to lamp.color.copy(alpha = 0.38f + 0.5f * pulse),
            1f to lamp.color.copy(alpha = 0f),
            center = lamp.center, radius = r,
        ),
        radius = r, center = lamp.center,
    )
    // Fassung
    drawRect(
        WinterDecorColors.Wire,
        topLeft = Offset(lamp.center.x - bulb * 0.55f, lamp.center.y - bulb * 1.9f),
        size = Size(bulb * 1.1f, bulb * 0.9f),
    )
    drawCircle(lamp.color, radius = bulb, center = lamp.center)
    drawCircle(
        WinterDecorColors.WarmWhite.copy(alpha = 0.55f + 0.45f * pulse),
        radius = bulb * 0.45f,
        center = lamp.center + Offset(-bulb * 0.25f, -bulb * 0.25f),
    )
}

// ---------------------------------------------------------------- Eisblumen

/**
 * Feine Eisblumen (kristalline Farnzweige) in den Ecken oben links und unten rechts, hinter dem Inhalt
 * und auf die Form [shape] beschnitten. Sehr geringe Deckkraft, damit Text gleich gut lesbar bleibt.
 */
fun Modifier.frostCorners(shape: Shape): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val clip = Path().apply { addOutline(outline) }
    val reach = (minOf(size.width, size.height) * 0.55f).coerceAtMost(64.dp.toPx())
    val fern = Path()
    buildFrost(fern, reach, Random(311)) { x, y -> Offset(x, y) }
    val fern2 = Path()
    buildFrost(fern2, reach * 0.85f, Random(97)) { x, y -> Offset(size.width - x, size.height - y) }
    val stroke = Stroke(0.8.dp.toPx(), cap = StrokeCap.Round)
    val color = WinterDecorColors.Frost.copy(alpha = 0.16f)
    onDrawBehind {
        clipPath(clip) {
            drawPath(fern, color, style = stroke)
            drawPath(fern2, color, style = stroke)
        }
    }
}

/** Drei Farnwedel aus der Ecke, je mit Seitenzweigen und kleinen Nadeln. */
private fun buildFrost(path: Path, reach: Float, random: Random, map: (Float, Float) -> Offset) {
    fun line(x0: Float, y0: Float, x1: Float, y1: Float) {
        val a = map(x0, y0)
        val b = map(x1, y1)
        path.moveTo(a.x, a.y)
        path.lineTo(b.x, b.y)
    }
    fun branch(x: Float, y: Float, angle: Float, len: Float, depth: Int) {
        val ex = x + cos(angle) * len
        val ey = y + sin(angle) * len
        line(x, y, ex, ey)
        if (depth == 0) return
        val steps = if (depth == 2) 6 else 3
        for (k in 1..steps) {
            val f = k / (steps + 1f)
            val bx = x + cos(angle) * len * f
            val by = y + sin(angle) * len * f
            val childLen = len * (if (depth == 2) 0.34f else 0.42f) * (1f - f * 0.6f) * (0.85f + random.nextFloat() * 0.3f)
            val spread = 0.95f + random.nextFloat() * 0.2f
            branch(bx, by, angle + spread, childLen, depth - 1)
            branch(bx, by, angle - spread, childLen, depth - 1)
        }
    }
    listOf(0.28f, 0.78f, 1.3f).forEach { a ->
        val angle = a + (random.nextFloat() - 0.5f) * 0.15f
        branch(0f, 0f, angle, reach * (0.75f + random.nextFloat() * 0.25f), 2)
    }
}

// ---------------------------------------------------------------- Schneehaube

/** Weiche Schneehaube auf einem runden Knopf der Größe [size]; hängt leicht über den Rand. */
fun DrawScope.drawSnowCap() {
    val r = size.minDimension / 2
    val c = Offset(size.width / 2, size.height / 2)
    val rr = r * 1.06f
    fun onRim(deg: Float, radius: Float = rr) = Offset(
        c.x + radius * cos(deg * PI.toFloat() / 180f),
        c.y + radius * sin(deg * PI.toFloat() / 180f),
    )
    val left = onRim(205f)
    val right = onRim(335f)
    val cap = Path().apply {
        moveTo(left.x, left.y)
        // Oberer Bogen außen um den Knopf herum (durch 270° = oben).
        arcTo(
            androidx.compose.ui.geometry.Rect(c.x - rr, c.y - rr, c.x + rr, c.y + rr),
            startAngleDegrees = 205f, sweepAngleDegrees = 130f, forceMoveTo = false,
        )
        // Unterkante wellig mit zwei Tropfnasen zurück nach links.
        val y0 = c.y - r * 0.48f
        cubicTo(right.x - r * 0.1f, y0 + r * 0.1f, c.x + r * 0.55f, y0 + r * 0.02f, c.x + r * 0.42f, y0 + r * 0.1f)
        cubicTo(c.x + r * 0.36f, y0 + r * 0.3f, c.x + r * 0.2f, y0 + r * 0.3f, c.x + r * 0.16f, y0 + r * 0.08f)
        cubicTo(c.x, y0 - r * 0.04f, c.x - r * 0.2f, y0 + r * 0.02f, c.x - r * 0.3f, y0 + r * 0.12f)
        cubicTo(c.x - r * 0.38f, y0 + r * 0.28f, c.x - r * 0.52f, y0 + r * 0.24f, c.x - r * 0.55f, y0 + r * 0.06f)
        cubicTo(c.x - r * 0.65f, y0 - r * 0.02f, left.x + r * 0.05f, left.y, left.x, left.y)
        close()
    }
    // Weicher Schatten unter der Haube.
    drawPath(cap, WinterDecorColors.SnowShade.copy(alpha = 0.35f), style = Stroke(r * 0.12f))
    drawPath(
        cap,
        Brush.verticalGradient(
            0f to WinterDecorColors.Snow,
            1f to WinterDecorColors.SnowShade,
            startY = c.y - rr, endY = c.y - r * 0.2f,
        ),
    )
    drawCircle(WinterDecorColors.Snow.copy(alpha = 0.8f), radius = r * 0.07f, center = Offset(c.x - r * 0.35f, c.y - r * 0.82f))
}

// ---------------------------------------------------------------- Weihnachtsmütze

/** Fortschritt des Mützen-Wippens (0 = ruhig, läuft in 0,6 s auf 1). */
class HatWobble {
    internal val progress = Animatable(1f)

    suspend fun wobble() {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(600, easing = LinearEasing))
    }

    /** Gedämpfte Schwingung in Grad. */
    internal fun angle(): Float {
        val p = progress.value
        if (p >= 1f) return 0f
        return 14f * exp(-4f * p) * sin(2f * PI.toFloat() * 2.5f * p)
    }
}

/** Gemalte Weihnachtsmütze (dekorativ), schräg gestellt; wippt über [wobble]. */
@Composable
fun SantaHat(wobble: HatWobble, modifier: Modifier = Modifier, width: Dp = 32.dp, rotation: Float = 18f) {
    Image(
        painterResource(R.drawable.winter_santa_hat),
        contentDescription = null,
        modifier = modifier
            .size(width, width * 242f / 320f)
            .graphicsLayer {
                rotationZ = rotation + wobble.angle()
                // Drehpunkt auf der Krempe, wie auf dem Ring aufgesetzt.
                transformOrigin = TransformOrigin(0.4f, 0.75f)
            },
    )
}
