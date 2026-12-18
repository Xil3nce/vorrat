package de.frelina.vorrat.ui.winter

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Zeitplan der Schneeflocken-Wellen (reine Logik, ohne Android). */
object SnowSchedule {
    const val FIRST_WAVE_DELAY_MS = 3_000L
    const val MIN_GAP_MS = 20_000L
    const val MAX_GAP_MS = 40_000L
    const val MIN_FLAKES = 3
    const val MAX_FLAKES = 6
    const val MIN_FALL_MS = 6_000L
    const val MAX_FALL_MS = 10_000L
    const val MIN_SIZE_DP = 8f
    const val MAX_SIZE_DP = 16f

    /** Pause bis zur nächsten Welle: zufällig 20–40 s. */
    fun nextGapMs(random: Random): Long = random.nextLong(MIN_GAP_MS, MAX_GAP_MS + 1)

    /** Anzahl Flocken einer Welle: 3–6. */
    fun waveSize(random: Random): Int = random.nextInt(MIN_FLAKES, MAX_FLAKES + 1)

    /** Neue Welle; die Flocken starten leicht versetzt (bis 1,5 s). */
    fun wave(random: Random): List<Flake> = List(waveSize(random)) {
        Flake(
            x = random.nextFloat() * 0.9f + 0.05f,
            sizeDp = MIN_SIZE_DP + random.nextFloat() * (MAX_SIZE_DP - MIN_SIZE_DP),
            fallMs = random.nextLong(MIN_FALL_MS, MAX_FALL_MS + 1),
            delayMs = random.nextLong(0, 1_500),
            swayDp = 10f + random.nextFloat() * 18f,
            swayCycles = 1.2f + random.nextFloat() * 1.6f,
            phase = random.nextFloat() * 2f * PI.toFloat(),
            spinDeg = (if (random.nextBoolean()) 1 else -1) * (60f + random.nextFloat() * 160f),
        )
    }

    /** Dauer einer ganzen Welle bis zur letzten gelandeten Flocke. */
    fun waveDurationMs(flakes: List<Flake>): Long = flakes.maxOfOrNull { it.delayMs + it.fallMs } ?: 0L
}

/** Eine fallende Flocke; [x] als Anteil der Breite, Fallen von oberhalb bis unterhalb des Bildschirms. */
data class Flake(
    val x: Float,
    val sizeDp: Float,
    val fallMs: Long,
    val delayMs: Long,
    val swayDp: Float,
    val swayCycles: Float,
    val phase: Float,
    val spinDeg: Float,
) {
    /** Fortschritt 0..1 nach [elapsedMs] seit Wellenstart; null = noch nicht gestartet oder schon unten. */
    fun progress(elapsedMs: Long): Float? {
        val t = elapsedMs - delayMs
        if (t < 0 || t > fallMs) return null
        return t.toFloat() / fallMs
    }

    /** Seitliches Pendeln in dp bei Fortschritt [p]. */
    fun swayAt(p: Float): Float = swayDp * sin(phase + p * swayCycles * 2f * PI.toFloat())

    /** Drehung in Grad bei Fortschritt [p]. */
    fun rotationAt(p: Float): Float = spinDeg * p * fallMs / 1_000f
}

/**
 * Takt des Rentiers: fliegt beim Start und bei jeder Rückkehr in den Vordergrund, danach alle [intervalMs].
 * Die Rückkehr setzt den Zähler neu; ein Flug, der gerade erst begonnen hat, wird nicht doppelt gestartet.
 */
class ReindeerScheduler(
    val intervalMs: Long = INTERVAL_MS,
    private val minGapMs: Long = FLIGHT_MS,
) {
    private var lastFlightAt: Long? = null
    private var nextFlightAt: Long? = null

    /** App kommt in den Vordergrund (auch App-Start). true = jetzt fliegen. */
    fun onForeground(nowMs: Long): Boolean {
        val last = lastFlightAt
        val fly = last == null || nowMs - last >= minGapMs
        if (fly) lastFlightAt = nowMs
        nextFlightAt = nowMs + intervalMs
        return fly
    }

    /** App im Hintergrund: kein Takt, bis sie zurückkommt. */
    fun onBackground() {
        nextFlightAt = null
    }

    /** Wartezeit bis zum nächsten Flug; null = kein Flug geplant (Hintergrund). */
    fun millisUntilNext(nowMs: Long): Long? = nextFlightAt?.let { (it - nowMs).coerceAtLeast(0L) }

    /** Fällig? Dann gilt der Flug als gestartet und der nächste ist in [intervalMs] geplant. */
    fun takeDue(nowMs: Long): Boolean {
        val next = nextFlightAt ?: return false
        if (nowMs < next) return false
        lastFlightAt = nowMs
        nextFlightAt = nowMs + intervalMs
        return true
    }

    companion object {
        const val INTERVAL_MS = 60_000L
        const val FLIGHT_MS = 4_000L
    }
}

/** Flugbahn und Galopp-Bilder des Rentiers (reine Rechnung in Pixeln). */
object ReindeerPath {
    const val FRAME_MS = 110L
    const val FRAME_COUNT = 4

    /** Galopp-Bild 0..3 nach [elapsedMs]. */
    fun frameAt(elapsedMs: Long): Int = ((elapsedMs.coerceAtLeast(0) / FRAME_MS) % FRAME_COUNT).toInt()

    /**
     * Linke obere Ecke des Rentiers bei Fortschritt [t] (0..1): von links außerhalb nach rechts außerhalb,
     * leichter Bogen ([arc] nach oben) mit sanftem Wippen ([bob]); [baseTop] = Oberkante am Rand.
     */
    fun position(t: Float, width: Float, spriteWidth: Float, baseTop: Float, arc: Float, bob: Float): Pair<Float, Float> {
        val p = t.coerceIn(0f, 1f)
        val x = -spriteWidth + p * (width + spriteWidth)
        val y = baseTop - arc * sin(PI.toFloat() * p) - bob * sin(p * 2f * PI.toFloat() * 3f)
        return x to y
    }
}

/** Glitzer-Partikel des Sternenschweifs; verblasst und schrumpft innerhalb von [LIFE_MS]. */
data class TrailParticle(
    val bornMs: Long,
    val x: Float,
    val y: Float,
    val sizePx: Float,
    val star: Boolean,
    val gold: Boolean,
    val driftX: Float,
    val driftY: Float,
    val twinkle: Float,
) {
    fun alive(nowMs: Long): Boolean = nowMs - bornMs < LIFE_MS

    companion object {
        const val LIFE_MS = 3_000L

        /** Deckkraft nach [ageMs]: 1 → 0 bis [LIFE_MS], danach unsichtbar. */
        fun alphaAt(ageMs: Long): Float {
            if (ageMs < 0 || ageMs >= LIFE_MS) return 0f
            return (1f - ageMs.toFloat() / LIFE_MS).pow(1.4f)
        }

        /** Größenfaktor nach [ageMs]: 1 → 0,3. */
        fun scaleAt(ageMs: Long): Float {
            val f = (ageMs.toFloat() / LIFE_MS).coerceIn(0f, 1f)
            return 1f - 0.7f * f
        }

        /** Funkeln: schwankt zwischen 0,55 und 1 (Phase [twinkle]). */
        fun sparkle(ageMs: Long, twinkle: Float): Float =
            0.775f + 0.225f * sin(twinkle + ageMs / 90f)
    }
}
