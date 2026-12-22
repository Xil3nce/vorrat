package de.frelina.vorrat.ui.locations

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.frelina.vorrat.R
import de.frelina.vorrat.data.db.LocationEntity
import de.frelina.vorrat.data.db.StockItem
import de.frelina.vorrat.data.repo.CatalogRepository
import de.frelina.vorrat.data.repo.StockRepository
import de.frelina.vorrat.data.settings.SettingsRepository
import de.frelina.vorrat.domain.ExpiryLogic
import de.frelina.vorrat.domain.GridCell
import de.frelina.vorrat.domain.LocationGrid
import de.frelina.vorrat.domain.LocationGridLayout
import de.frelina.vorrat.domain.LocationSlot
import de.frelina.vorrat.domain.StockFilter
import de.frelina.vorrat.domain.StockQueries
import de.frelina.vorrat.ui.components.EmptyState
import de.frelina.vorrat.ui.components.GlassCard
import de.frelina.vorrat.ui.components.GlassIconButton
import de.frelina.vorrat.ui.components.LocationGlyph
import de.frelina.vorrat.ui.components.LocationIcon
import de.frelina.vorrat.ui.components.StockItemCard
import de.frelina.vorrat.ui.components.UiMessages
import de.frelina.vorrat.ui.navigation.LocationRoute
import de.frelina.vorrat.ui.navigation.LocationSlotRoute
import de.frelina.vorrat.ui.stock.SwipeableStockItem
import de.frelina.vorrat.ui.stock.deleteWithUndo
import de.frelina.vorrat.ui.theme.VorratTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Gemeinsame Daten beider Ort-Seiten. */
private data class LocationData(
    val items: List<StockItem>,
    /** Gewählter Ort; null bei "Ohne Ort" oder wenn der Ort gelöscht wurde. */
    val location: LocationEntity?,
    val missing: Boolean,
    val today: LocalDate,
    val leadDays: Int,
)

private fun locationData(
    locationId: String,
    stockRepository: StockRepository,
    catalogRepository: CatalogRepository,
    settingsRepository: SettingsRepository,
): Flow<LocationData> = combine(
    stockRepository.observeItems(),
    catalogRepository.observeLocations(),
    settingsRepository.reminderSettings,
) { items, locations, settings ->
    val location = locations.firstOrNull { it.id == locationId }
    LocationData(
        items = items,
        location = location,
        missing = location == null && locationId != StockQueries.NO_LOCATION,
        today = LocalDate.now(),
        leadDays = settings.leadDays,
    )
}.flowOn(Dispatchers.Default)

data class LocationUiState(
    val loading: Boolean = true,
    /** Ortsname; null = "Ohne Ort" (oder gelöscht, siehe [missing]). */
    val name: String? = null,
    /** Icon des Orts; null = "Ohne Ort" oder gelöscht. */
    val icon: LocationIcon? = null,
    val missing: Boolean = false,
    /** Raster; null = Ort ohne Ebenen/Fächer oder "Ohne Ort" → [items] direkt als Liste. */
    val grid: LocationGridLayout? = null,
    val total: Int = 0,
    val items: List<StockItem> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val leadDays: Int = ExpiryLogic.DEFAULT_LEAD_DAYS,
)

/** Ort-Ansicht ([LocationRoute]): Raster aus Ebenen und Fächern bzw. die Liste, wenn der Ort kein Raster hat. */
@HiltViewModel
class LocationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val stockRepository: StockRepository,
    catalogRepository: CatalogRepository,
    settingsRepository: SettingsRepository,
    private val messages: UiMessages,
) : ViewModel() {
    val locationId = savedStateHandle.toRoute<LocationRoute>().locationId

    val state: StateFlow<LocationUiState> =
        locationData(locationId, stockRepository, catalogRepository, settingsRepository).map { d ->
            val atLocation = StockQueries.filter(d.items, StockFilter.ALL, locationId, d.today, d.leadDays)
            val grid = LocationGrid.build(d.location, atLocation)
            LocationUiState(
                loading = false,
                name = d.location?.name,
                icon = d.location?.let { LocationIcon.of(it.icon) },
                missing = d.missing,
                grid = grid,
                total = atLocation.size,
                items = if (grid == null) {
                    LocationGrid.filter(d.items, d.location, locationId, LocationSlot.All, d.today, d.leadDays)
                } else {
                    emptyList()
                },
                today = d.today,
                leadDays = d.leadDays,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocationUiState())

    fun delete(entryId: String) = viewModelScope.launch { stockRepository.deleteWithUndo(entryId, messages) }
}

data class LocationSlotUiState(
    val loading: Boolean = true,
    val name: String? = null,
    /** Icon des Orts; null = "Ohne Ort" oder gelöscht. */
    val icon: LocationIcon? = null,
    val missing: Boolean = false,
    val items: List<StockItem> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val leadDays: Int = ExpiryLogic.DEFAULT_LEAD_DAYS,
)

/** Liste eines Platzes ([LocationSlotRoute]): Einträge an Ort + Ebene + Fach bzw. "Ohne Platz". */
@HiltViewModel
class LocationSlotViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val stockRepository: StockRepository,
    catalogRepository: CatalogRepository,
    settingsRepository: SettingsRepository,
    private val messages: UiMessages,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<LocationSlotRoute>()
    val slot: LocationSlot = route.toSlot()

    val state: StateFlow<LocationSlotUiState> =
        locationData(route.locationId, stockRepository, catalogRepository, settingsRepository).map { d ->
            LocationSlotUiState(
                loading = false,
                name = d.location?.name,
                icon = d.location?.let { LocationIcon.of(it.icon) },
                missing = d.missing,
                items = LocationGrid.filter(d.items, d.location, route.locationId, slot, d.today, d.leadDays),
                today = d.today,
                leadDays = d.leadDays,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocationSlotUiState())

    fun delete(entryId: String) = viewModelScope.launch { stockRepository.deleteWithUndo(entryId, messages) }
}

private fun LocationSlotRoute.toSlot(): LocationSlot =
    if (unplaced) LocationSlot.Unplaced else LocationSlot.Cell(level, shelf)

/** Route zur Liste eines Platzes. */
fun LocationSlot.toRoute(locationId: String): LocationSlotRoute = when (this) {
    is LocationSlot.Cell -> LocationSlotRoute(locationId, level = level, shelf = shelf)
    LocationSlot.Unplaced -> LocationSlotRoute(locationId, unplaced = true)
    // Ganzer Ort: Die Ort-Ansicht zeigt dann ohnehin die Liste; hier nicht gebraucht.
    LocationSlot.All -> LocationSlotRoute(locationId, unplaced = false)
}

/** "Ebene 2 · Fach 1", "Ebene 2", "Fach 1" bzw. "Ohne Platz". */
@Composable
private fun slotLabel(slot: LocationSlot, compact: Boolean = false): String = when (slot) {
    is LocationSlot.Cell -> listOfNotNull(
        slot.level?.let { stringResource(if (compact) R.string.location_level_short else R.string.level_label, it) },
        slot.shelf?.let { stringResource(if (compact) R.string.location_shelf_short else R.string.shelf_label, it) },
    ).joinToString(" · ")
    LocationSlot.Unplaced -> stringResource(R.string.location_unplaced)
    LocationSlot.All -> ""
}

@Composable
private fun locationName(name: String?, missing: Boolean): String =
    if (missing) "" else name ?: stringResource(R.string.location_none)

/**
 * Ort-Ansicht: Kopfleiste mit Ortsnamen, darunter das Raster (Ebenen untereinander, Fächer nebeneinander) und
 * ggf. die Kachel "Ohne Platz". Ort ohne Raster und "Ohne Ort": gleich die Liste der Einträge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationScreen(
    onBack: () -> Unit,
    onOpenSlot: (LocationSlotRoute) -> Unit,
    onOpenEntry: (String) -> Unit,
    onDuplicateEntry: (String) -> Unit,
    viewModel: LocationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LocationScaffold(locationName(state.name, state.missing), state.icon, onBack) { padding ->
        when {
            state.loading -> Loading(padding)
            state.missing -> Empty(padding, Icons.Outlined.Place, R.string.location_empty_title, R.string.location_missing)
            state.grid != null -> GridContent(
                grid = state.grid!!,
                total = state.total,
                padding = padding,
                onOpen = { onOpenSlot(it.toRoute(viewModel.locationId)) },
            )
            state.items.isEmpty() -> Empty(padding, Icons.Outlined.Inventory2, R.string.location_empty_title, R.string.location_empty)
            else -> EntryList(
                items = state.items,
                today = state.today,
                leadDays = state.leadDays,
                padding = padding,
                onOpenEntry = onOpenEntry,
                onDuplicateEntry = onDuplicateEntry,
                onDelete = viewModel::delete,
            )
        }
    }
}

/** Liste eines Platzes: gleiche Karten und Wischgesten wie der Bestand; Kopfleiste "Kühlschrank · Ebene 2 · Fach 1". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationSlotScreen(
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onDuplicateEntry: (String) -> Unit,
    viewModel: LocationSlotViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = stringResource(R.string.location_title_parts, locationName(state.name, state.missing), slotLabel(viewModel.slot))
    LocationScaffold(title, state.icon, onBack) { padding ->
        when {
            state.loading -> Loading(padding)
            state.missing -> Empty(padding, Icons.Outlined.Place, R.string.location_empty_title, R.string.location_missing)
            state.items.isEmpty() -> Empty(padding, Icons.Outlined.Inventory2, R.string.location_slot_empty_title, R.string.location_slot_empty)
            else -> EntryList(
                items = state.items,
                today = state.today,
                leadDays = state.leadDays,
                padding = padding,
                onOpenEntry = onOpenEntry,
                onDuplicateEntry = onDuplicateEntry,
                onDelete = viewModel::delete,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationScaffold(
    title: String,
    icon: LocationIcon?,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        icon?.let { LocationGlyph(it, Modifier.padding(end = 10.dp), size = 26.dp) }
                        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    GlassIconButton(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        stringResource(R.string.action_back),
                        onBack,
                        Modifier.padding(start = 8.dp),
                    )
                },
            )
        },
    ) { padding -> content(padding) }
}

@Composable
private fun Loading(padding: PaddingValues) {
    Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun Empty(padding: PaddingValues, icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, text: Int) {
    Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(icon = icon, title = stringResource(title), text = stringResource(text))
    }
}

@Composable
private fun EntryList(
    items: List<StockItem>,
    today: LocalDate,
    leadDays: Int,
    padding: PaddingValues,
    onOpenEntry: (String) -> Unit,
    onDuplicateEntry: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.padding(padding).fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.entryId }) { item ->
            SwipeableStockItem(
                onDelete = { onDelete(item.entryId) },
                onDuplicate = { onDuplicateEntry(item.entryId) },
                modifier = Modifier.animateItem().padding(horizontal = 16.dp),
            ) {
                StockItemCard(item, today, leadDays, onClick = { onOpenEntry(item.entryId) })
            }
        }
    }
}

private val TileGap = 10.dp
/** Schmaler als das wird keine Kachel; reicht die Breite nicht, scrollt das Raster seitlich. */
private val MinTileWidth = 84.dp
/** Ab dieser Kachelbreite steht "Ebene 2 · Fach 1" aus, darunter "E2 · F1". */
private val FullLabelWidth = 150.dp

@Composable
private fun GridContent(grid: LocationGridLayout, total: Int, padding: PaddingValues, onOpen: (LocationSlot) -> Unit) {
    Column(
        Modifier
            .padding(padding)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(TileGap),
    ) {
        Text(
            pluralStringResource(R.plurals.location_grid_summary, total, total),
            style = MaterialTheme.typography.bodyMedium,
            color = VorratTheme.colors.textSecondary,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = grid.columns.coerceAtLeast(1)
            val fitWidth = (maxWidth - TileGap * (columns - 1)) / columns
            val tileWidth = max(fitWidth, MinTileWidth)
            val scrolls = tileWidth > fitWidth
            Column(
                Modifier.then(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                verticalArrangement = Arrangement.spacedBy(TileGap),
            ) {
                grid.rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                        row.forEach { cell -> SlotTile(cell, tileWidth, onClick = { onOpen(cell.slot) }) }
                    }
                }
            }
        }
        if (grid.unplacedCount > 0) {
            UnplacedTile(grid.unplacedCount, onClick = { onOpen(LocationSlot.Unplaced) })
        }
    }
}

/** Kachel eines Platzes: Nummer oben, Anzahl groß; leere Plätze gedämpft. */
@Composable
private fun SlotTile(cell: GridCell, width: Dp, onClick: () -> Unit) {
    val empty = cell.count == 0
    val fullLabel = slotLabel(cell.slot)
    val label = if (width >= FullLabelWidth) fullLabel else slotLabel(cell.slot, compact = true)
    val description = pluralStringResource(R.plurals.location_slot_cd, cell.count, fullLabel, cell.count)
    GlassCard(
        modifier = Modifier
            .width(width)
            .alpha(if (empty) 0.45f else 1f)
            .clearAndSetSemantics { contentDescription = description; role = Role.Button },
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = VorratTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                cell.count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                if (empty) stringResource(R.string.location_slot_free)
                else pluralStringResource(R.plurals.stock_overview_entries, cell.count),
                style = MaterialTheme.typography.bodySmall,
                color = VorratTheme.colors.textSecondary,
            )
        }
    }
}

/** Zusätzliche Kachel "Ohne Platz" (nur wenn es solche Einträge gibt), über die ganze Breite. */
@Composable
private fun UnplacedTile(count: Int, onClick: () -> Unit) {
    val title = stringResource(R.string.location_unplaced)
    val description = pluralStringResource(R.plurals.location_slot_cd, count, title, count)
    GlassCard(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description; role = Role.Button },
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.location_unplaced_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = VorratTheme.colors.textSecondary,
                )
            }
            Text(
                count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = VorratTheme.colors.warning,
            )
        }
    }
}
