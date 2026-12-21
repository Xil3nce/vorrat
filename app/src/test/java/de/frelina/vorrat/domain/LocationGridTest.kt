package de.frelina.vorrat.domain

import de.frelina.vorrat.data.db.LocationEntity
import de.frelina.vorrat.stockItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LocationGridTest {

    private val today = LocalDate.of(2026, 12, 21)
    private val fridge = LocationEntity(id = "l1", name = "Kühlschrank", levels = 3, shelves = 2)

    private fun counts(layout: LocationGridLayout) = layout.rows.map { row -> row.map { it.count } }

    @Test fun `drei Ebenen und zwei Faecher ergeben 3 x 2 Kacheln, Ebene 1 oben`() {
        val layout = LocationGrid.build(fridge, emptyList())!!
        assertEquals(3, layout.rows.size)
        assertEquals(2, layout.columns)
        assertEquals(listOf(1 to 1, 1 to 2), layout.rows[0].map { it.level to it.shelf })
        assertEquals(listOf(3 to 1, 3 to 2), layout.rows[2].map { it.level to it.shelf })
        assertEquals(0, layout.unplacedCount)
    }

    @Test fun `Eintraege werden ihrem Platz zugezählt, fehlende und ungültige Werte unter Ohne Platz`() {
        val items = listOf(
            stockItem(entryId = "a", level = 2, shelf = 1),
            stockItem(entryId = "b", level = 2, shelf = 1),
            stockItem(entryId = "c", level = 1, shelf = 2),
            stockItem(entryId = "d", level = null, shelf = 1),
            stockItem(entryId = "e", level = 4, shelf = 1),
            stockItem(entryId = "f", level = 1, shelf = 0),
        )
        val layout = LocationGrid.build(fridge, items)!!
        assertEquals(listOf(listOf(0, 1), listOf(2, 0), listOf(0, 0)), counts(layout))
        assertEquals(3, layout.unplacedCount)
    }

    @Test fun `nur Ebenen ergibt eine Spalte, das Fach wird ignoriert`() {
        val shelf = LocationEntity(id = "l1", name = "Regal", levels = 3)
        val layout = LocationGrid.build(shelf, listOf(stockItem(level = 2, shelf = 5)))!!
        assertEquals(1, layout.columns)
        assertEquals(listOf(listOf(0), listOf(1), listOf(0)), counts(layout))
        assertEquals(listOf<Int?>(null, null, null), layout.rows.map { it.single().shelf })
        assertEquals(0, layout.unplacedCount)
    }

    @Test fun `nur Faecher ergibt eine Zeile`() {
        val drawer = LocationEntity(id = "l1", name = "Schublade", shelves = 4)
        val layout = LocationGrid.build(drawer, listOf(stockItem(shelf = 4), stockItem(entryId = "x")))!!
        assertEquals(1, layout.rows.size)
        assertEquals(listOf(listOf(0, 0, 0, 1)), counts(layout))
        assertNull(layout.rows.single().first().level)
        assertEquals(1, layout.unplacedCount)
    }

    @Test fun `kein Raster ohne Ebenen und Faecher und fuer Ohne Ort`() {
        assertFalse(LocationGrid.hasGrid(LocationEntity(id = "l1", name = "Keller")))
        assertFalse(LocationGrid.hasGrid(LocationEntity(id = "l1", name = "Keller", levels = 0, shelves = 0)))
        assertFalse(LocationGrid.hasGrid(null))
        assertTrue(LocationGrid.hasGrid(fridge))
        assertNull(LocationGrid.build(null, listOf(stockItem(locationId = null))))
        assertEquals(LocationSlot.All, LocationGrid.slotOf(stockItem(level = 1), null))
    }

    @Test fun `Filter auf Ort, Ebene und Fach, sortiert nach Ablauf`() {
        val items = listOf(
            stockItem(entryId = "spaet", level = 2, shelf = 1, expiry = LocalDate.of(2027, 3, 1)),
            stockItem(entryId = "frueh", level = 2, shelf = 1, expiry = LocalDate.of(2026, 12, 28)),
            stockItem(entryId = "anderes-fach", level = 2, shelf = 2),
            stockItem(entryId = "anderer-ort", locationId = "l2", level = 2, shelf = 1),
            stockItem(entryId = "ohne-platz", level = null, shelf = null),
        )
        val cell = LocationGrid.filter(items, fridge, "l1", LocationSlot.Cell(2, 1), today, 3)
        assertEquals(listOf("frueh", "spaet"), cell.map { it.entryId })

        val unplaced = LocationGrid.filter(items, fridge, "l1", LocationSlot.Unplaced, today, 3)
        assertEquals(listOf("ohne-platz"), unplaced.map { it.entryId })

        val all = LocationGrid.filter(items, fridge, "l1", LocationSlot.All, today, 3)
        assertEquals(4, all.size)
    }

    @Test fun `Ohne Ort zeigt alle Eintraege ohne Ort`() {
        val items = listOf(stockItem(entryId = "a", locationId = null), stockItem(entryId = "b"))
        val result = LocationGrid.filter(items, null, StockQueries.NO_LOCATION, LocationSlot.All, today, 3)
        assertEquals(listOf("a"), result.map { it.entryId })
    }
}
