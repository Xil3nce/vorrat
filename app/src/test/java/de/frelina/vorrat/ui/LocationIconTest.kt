package de.frelina.vorrat.ui

import de.frelina.vorrat.ui.components.LocationIcon
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationIconTest {
    @Test fun `Schluessel, Namen und Bilder sind eindeutig`() {
        val icons = LocationIcon.entries
        assertEquals(icons.size, icons.map { it.key }.toSet().size)
        assertEquals(icons.size, icons.map { it.label }.toSet().size)
        assertEquals(icons.size, icons.map { it.drawable }.toSet().size)
    }

    @Test fun `Ohne Auswahl und bei unbekanntem Schluessel gilt das Standard-Icon`() {
        assertEquals(LocationIcon.STANDARD, LocationIcon.of(null))
        assertEquals(LocationIcon.STANDARD, LocationIcon.of("aus-neuerer-version"))
        assertEquals(LocationIcon.KELLER, LocationIcon.of("keller"))
    }

    /** Die Schlüssel stehen in gespeicherten Daten: Umbenennen oder Entfernen würde gewählte Icons verlieren. */
    @Test fun `Schluessel bleiben unveraendert`() {
        assertEquals(
            "kuehlschrank gefrierschrank gefrierfach getraenkekuehler oberschrank unterschrank nudelschublade wandregal " +
                "kommode rollwagen keller speisekammer garage buero balkon kiste karton getraenkekiste obstschale " +
                "medizin haustier putzmittel",
            LocationIcon.entries.mapNotNull { it.key }.joinToString(" "),
        )
    }
}
