package de.frelina.vorrat.domain

import de.frelina.vorrat.data.db.LocationEntity
import de.frelina.vorrat.data.db.StockItem

/**
 * Platz in einem Ort (Ort-Ansicht → Liste).
 * - [Cell]: Ebene/Fach des Rasters; `null` heißt, der Ort hat diese Unterteilung nicht.
 * - [Unplaced]: Einträge ohne Ebene/Fach oder mit Werten außerhalb des Rasters.
 * - [All]: alle Einträge am Ort (Ort ohne Raster oder "Ohne Ort").
 */
sealed interface LocationSlot {
    data class Cell(val level: Int?, val shelf: Int?) : LocationSlot
    data object Unplaced : LocationSlot
    data object All : LocationSlot
}

/** Kachel im Raster mit Anzahl der Einträge auf diesem Platz. */
data class GridCell(val level: Int?, val shelf: Int?, val count: Int) {
    val slot: LocationSlot.Cell get() = LocationSlot.Cell(level, shelf)
}

/**
 * Raster eines Orts: [rows] = Ebenen (Ebene 1 oben), je Zeile die Fächer nebeneinander.
 * Nur Ebenen → eine Spalte; nur Fächer → eine Zeile. [unplacedCount] > 0 → Kachel "Ohne Platz".
 */
data class LocationGridLayout(val rows: List<List<GridCell>>, val unplacedCount: Int) {
    val columns: Int get() = rows.firstOrNull()?.size ?: 0
}

object LocationGrid {

    /** Ebenen bzw. Fächer des Orts als Anzahl (0 = keine Unterteilung), auf [LocationEntity.MAX_SLOTS] begrenzt. */
    fun levelCount(location: LocationEntity?): Int = (location?.levels ?: 0).coerceIn(0, LocationEntity.MAX_SLOTS)
    fun shelfCount(location: LocationEntity?): Int = (location?.shelves ?: 0).coerceIn(0, LocationEntity.MAX_SLOTS)

    /** Hat der Ort ein Raster? Nein bei "Ohne Ort" (null) und Orten ohne Ebenen und Fächer. */
    fun hasGrid(location: LocationEntity?): Boolean = levelCount(location) > 0 || shelfCount(location) > 0

    /**
     * Platz eines Eintrags im Raster von [location], oder [LocationSlot.Unplaced], wenn Ebene/Fach fehlen oder
     * außerhalb des Rasters liegen. Hat der Ort eine Unterteilung nicht, zählt der Wert dafür nicht (bleibt null).
     */
    fun slotOf(item: StockItem, location: LocationEntity?): LocationSlot {
        val levels = levelCount(location)
        val shelves = shelfCount(location)
        if (levels == 0 && shelves == 0) return LocationSlot.All
        val level = if (levels > 0) item.level?.takeIf { it in 1..levels } ?: return LocationSlot.Unplaced else null
        val shelf = if (shelves > 0) item.shelf?.takeIf { it in 1..shelves } ?: return LocationSlot.Unplaced else null
        return LocationSlot.Cell(level, shelf)
    }

    /** Raster für [location] aus den Einträgen dort; null, wenn der Ort kein Raster hat. */
    fun build(location: LocationEntity?, itemsAtLocation: List<StockItem>): LocationGridLayout? {
        if (!hasGrid(location)) return null
        val counts = itemsAtLocation.groupingBy { slotOf(it, location) }.eachCount()
        val levels = levelCount(location)
        val shelves = shelfCount(location)
        val levelValues: List<Int?> = if (levels > 0) (1..levels).toList() else listOf(null)
        val shelfValues: List<Int?> = if (shelves > 0) (1..shelves).toList() else listOf(null)
        val rows = levelValues.map { level ->
            shelfValues.map { shelf -> GridCell(level, shelf, counts[LocationSlot.Cell(level, shelf)] ?: 0) }
        }
        return LocationGridLayout(rows, counts[LocationSlot.Unplaced] ?: 0)
    }

    /**
     * Einträge auf einem Platz: [StockQueries.filter] für den Ort, dann nach [slot] eingegrenzt;
     * sortiert wie die Bestandsliste (Ablauf zuerst).
     */
    fun filter(
        items: List<StockItem>,
        location: LocationEntity?,
        locationId: String,
        slot: LocationSlot,
        today: java.time.LocalDate,
        leadDays: Int,
    ): List<StockItem> {
        val atLocation = StockQueries.filter(items, StockFilter.ALL, locationId, today, leadDays)
        val inSlot = when (slot) {
            LocationSlot.All -> atLocation
            else -> atLocation.filter { slotOf(it, location) == slot }
        }
        return StockQueries.sort(inSlot, StockSort.EXPIRY)
    }
}
