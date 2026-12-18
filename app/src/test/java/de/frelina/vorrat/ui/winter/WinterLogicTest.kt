package de.frelina.vorrat.ui.winter

import de.frelina.vorrat.domain.NoteLine
import de.frelina.vorrat.domain.VersionNotes
import de.frelina.vorrat.ui.update.mentionsWinterDesign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WinterLogicTest {

    // ---------------- Rentier-Takt

    @Test fun `Start loest sofort einen Flug aus und plant den naechsten in 60 s`() {
        val s = ReindeerScheduler()
        assertTrue(s.onForeground(1_000))
        assertEquals(60_000L, s.millisUntilNext(1_000))
        assertFalse(s.takeDue(60_999))
        assertTrue(s.takeDue(61_000))
        assertEquals(60_000L, s.millisUntilNext(61_000))
        assertTrue(s.takeDue(121_000))
    }

    @Test fun `Rueckkehr aus dem Hintergrund fliegt und setzt den Zaehler neu`() {
        val s = ReindeerScheduler()
        s.onForeground(0)
        s.onBackground()
        assertNull(s.millisUntilNext(30_000))
        assertFalse(s.takeDue(70_000))
        assertTrue(s.onForeground(90_000))
        assertFalse(s.takeDue(140_000))
        assertTrue(s.takeDue(150_000))
    }

    @Test fun `kein Doppelflug bei schneller Rueckkehr waehrend eines Flugs`() {
        val s = ReindeerScheduler()
        assertTrue(s.onForeground(0))
        s.onBackground()
        assertFalse(s.onForeground(2_000))
        // Zähler trotzdem neu ab der Rückkehr.
        assertEquals(60_000L, s.millisUntilNext(2_000))
    }

    @Test fun `faelliger Flug zaehlt fuer den Doppelflug-Schutz`() {
        val s = ReindeerScheduler()
        s.onForeground(0)
        assertTrue(s.takeDue(60_000))
        s.onBackground()
        assertFalse(s.onForeground(61_000))
        assertTrue(s.onForeground(65_000))
    }

    // ---------------- Flugbahn

    @Test fun `Flug beginnt links ausserhalb und endet rechts ausserhalb`() {
        val (x0, y0) = ReindeerPath.position(0f, width = 1000f, spriteWidth = 100f, baseTop = 500f, arc = 50f, bob = 5f)
        val (x1, y1) = ReindeerPath.position(1f, width = 1000f, spriteWidth = 100f, baseTop = 500f, arc = 50f, bob = 5f)
        assertEquals(-100f, x0, 0.01f)
        assertEquals(1000f, x1, 0.01f)
        assertEquals(500f, y0, 0.01f)
        assertEquals(500f, y1, 0.01f)
        val (_, yMid) = ReindeerPath.position(0.5f, 1000f, 100f, 500f, 50f, 0f)
        assertEquals(450f, yMid, 0.01f)
    }

    @Test fun `Galopp-Bilder laufen 1 bis 4 in Schleife mit 110 ms`() {
        assertEquals(listOf(0, 0, 1, 2, 3, 0), listOf(0L, 109L, 110L, 220L, 330L, 440L).map(ReindeerPath::frameAt))
    }

    // ---------------- Sternenschweif

    @Test fun `Partikel sind nach 3 s unsichtbar`() {
        assertEquals(1f, TrailParticle.alphaAt(0), 0.001f)
        assertTrue(TrailParticle.alphaAt(1_500) in 0.01f..0.99f)
        assertEquals(0f, TrailParticle.alphaAt(3_000), 0f)
        assertEquals(0f, TrailParticle.alphaAt(5_000), 0f)
        val p = TrailParticle(1_000, 0f, 0f, 1f, true, true, 0f, 0f, 0f)
        assertTrue(p.alive(3_999))
        assertFalse(p.alive(4_000))
    }

    @Test fun `Partikel schrumpfen und werden stetig blasser`() {
        assertTrue(TrailParticle.scaleAt(2_999) < TrailParticle.scaleAt(0))
        var last = 2f
        for (age in 0L..3_000L step 100) {
            val a = TrailParticle.alphaAt(age)
            assertTrue(a <= last)
            last = a
        }
    }

    // ---------------- Schneeflocken

    @Test fun `Wellen haben 3 bis 6 Flocken und 20 bis 40 s Abstand`() {
        val random = Random(42)
        val sizes = mutableSetOf<Int>()
        repeat(500) {
            val gap = SnowSchedule.nextGapMs(random)
            assertTrue(gap in 20_000L..40_000L)
            val wave = SnowSchedule.wave(random)
            assertTrue(wave.size in 3..6)
            sizes += wave.size
            wave.forEach { f ->
                assertTrue(f.sizeDp in 8f..16f)
                assertTrue(f.fallMs in 6_000L..10_000L)
                assertTrue(f.x in 0f..1f)
            }
        }
        assertEquals(setOf(3, 4, 5, 6), sizes)
    }

    @Test fun `Flocke faellt nur zwischen Start und Landung`() {
        val f = Flake(0.5f, 10f, fallMs = 8_000, delayMs = 500, swayDp = 10f, swayCycles = 1f, phase = 0f, spinDeg = 90f)
        assertNull(f.progress(400))
        assertEquals(0f, f.progress(500)!!, 0.001f)
        assertEquals(0.5f, f.progress(4_500)!!, 0.001f)
        assertNull(f.progress(8_600))
        assertEquals(8_500L, SnowSchedule.waveDurationMs(listOf(f)))
    }

    // ---------------- "Neu in Vorrat"

    @Test fun `Knopf Winter-Design nur bei passenden Notizen`() {
        val winter = listOf(VersionNotes("2.0.0", listOf(NoteLine("Neues Winter-Design mit Rentier", true))))
        val other = listOf(VersionNotes("2.1.0", listOf(NoteLine("Fehler behoben", true))))
        assertTrue(mentionsWinterDesign(winter))
        assertFalse(mentionsWinterDesign(other))
        assertTrue(mentionsWinterDesign(other + winter))
    }
}
