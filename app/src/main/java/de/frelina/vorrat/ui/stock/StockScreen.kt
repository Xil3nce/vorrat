package de.frelina.vorrat.ui.stock

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import de.frelina.vorrat.ui.components.GlassBanner
import de.frelina.vorrat.ui.components.GlassCard
import de.frelina.vorrat.ui.components.GlassIconButton
import androidx.compose.material3.OutlinedButton
import de.frelina.vorrat.ui.components.SegmentRing
import de.frelina.vorrat.ui.theme.VorratTheme
import de.frelina.vorrat.domain.StockQueries
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.WrongLocation
import de.frelina.vorrat.ui.components.LocationGlyph
import de.frelina.vorrat.ui.components.LocationIcon
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.ui.graphics.vector.ImageVector
import de.frelina.vorrat.ui.components.EmptyState
import de.frelina.vorrat.ui.components.EmptyStateAction
import de.frelina.vorrat.ui.components.ScreenTitle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.frelina.vorrat.R
import de.frelina.vorrat.domain.StockFilter
import de.frelina.vorrat.domain.StockSort
import de.frelina.vorrat.ui.components.StockItemCard
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    onOpenEntry: (String) -> Unit,
    onAddManual: () -> Unit,
    onDuplicateEntry: (String) -> Unit,
    onAddFrozen: () -> Unit,
    onReadNfc: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenRecipes: () -> Unit,
    onScan: () -> Unit,
    viewModel: StockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var addSheet by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    val listState = rememberLazyListState()
    // Lupe: Liste nach oben scrollen und das Suchfeld fokussieren (auch wenn weit unten gescrollt war).
    var searchRequest by remember { mutableIntStateOf(0) }
    var focusPending by remember { mutableStateOf(false) }
    LaunchedEffect(searchRequest) { if (searchRequest > 0) listState.scrollToItem(0) }
    BackHandler(enabled = searchOpen) { searchOpen = false; viewModel.setQuery("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(stringResource(R.string.stock_title)) },
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 8.dp)) {
                    GlassIconButton(Icons.Outlined.Search, stringResource(R.string.stock_search), {
                        if (searchOpen && listState.firstVisibleItemIndex == 0) {
                            viewModel.setQuery("")
                            searchOpen = false
                        } else {
                            // Zu oder offen, aber weggescrollt: hochscrollen und fokussieren.
                            searchOpen = true
                            focusPending = true
                            searchRequest++
                        }
                    })
                    Box {
                        GlassIconButton(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.stock_sort), { sortMenu = true })
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortItem(R.string.stock_sort_expiry, state.sort == StockSort.EXPIRY) {
                                viewModel.setSort(StockSort.EXPIRY); sortMenu = false
                            }
                            SortItem(R.string.stock_sort_location, state.sort == StockSort.LOCATION) {
                                viewModel.setSort(StockSort.LOCATION); sortMenu = false
                            }
                        }
                    }
                    Box {
                        GlassIconButton(Icons.Outlined.MoreVert, stringResource(R.string.stock_more_actions), { moreMenu = true })
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            MenuItem(Icons.Outlined.Nfc, R.string.nfc_read_title) { moreMenu = false; onReadNfc() }
                            MenuItem(Icons.Outlined.Restaurant, R.string.recipes_title) { moreMenu = false; onOpenRecipes() }
                            MenuItem(Icons.Outlined.History, R.string.history_title) { moreMenu = false; onOpenHistory() }
                        }
                    }
                    }
                },
            )
        },
        floatingActionButton = {
            // 8 dp nach unten versetzt: nur ~8 dp Abstand zur Navigationsleiste (Scaffold lässt 16 dp).
            de.frelina.vorrat.ui.components.AddFab(
                onClick = { addSheet = true },
                contentDescription = stringResource(R.string.stock_add),
                modifier = Modifier.offset(y = 8.dp),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
        when {
            state.loading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (searchOpen) {
                    item(key = "search") {
                        SearchField(
                            query,
                            viewModel::setQuery,
                            focusPending = focusPending,
                            onFocused = { focusPending = false },
                            onClose = { searchOpen = false; viewModel.setQuery("") },
                        )
                    }
                }
                if (state.totalCount > 0 && state.query.isBlank()) {
                    item(key = "overview") {
                        OverviewCard(state, onFilter = viewModel::setFilter, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
                item(key = "filters") { FilterRow(state, viewModel) }
                if (state.soonCount > 0) {
                    item(key = "recipes") { RecipeBanner(state.soonCount, onShow = onOpenRecipes) }
                }
                if (state.unassignedCount > 0 && state.locationId != StockQueries.NO_LOCATION) {
                    item(key = "unassigned") {
                        UnassignedBanner(state.unassignedCount, onShow = { viewModel.setLocation(StockQueries.NO_LOCATION) })
                    }
                }
                if (state.items.isEmpty() && state.totalCount == 0) {
                    item(key = "empty") {
                        EmptyState(
                            icon = Icons.Outlined.Inventory2,
                            title = stringResource(R.string.stock_empty_title),
                            text = stringResource(R.string.stock_empty),
                            primaryAction = EmptyStateAction(stringResource(R.string.stock_add_scan), onScan),
                            secondaryAction = EmptyStateAction(stringResource(R.string.stock_add_manual_short), onAddManual),
                            modifier = Modifier.padding(top = 48.dp),
                        )
                    }
                } else if (state.items.isEmpty()) {
                    item(key = "empty") {
                        // Kein Treffer: Grund nennen und mit einem Tipp zurück zur vollen Liste.
                        val searching = state.query.isNotBlank()
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                if (searching) stringResource(R.string.search_no_results, state.query.trim())
                                else stringResource(R.string.stock_empty_filtered),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyLarge,
                                color = VorratTheme.colors.textSecondary,
                            )
                            OutlinedButton(onClick = {
                                if (searching) viewModel.setQuery("") else viewModel.resetFilters()
                            }) {
                                Text(stringResource(if (searching) R.string.stock_clear_search else R.string.stock_reset_filters))
                            }
                        }
                    }
                }
                items(state.items, key = { it.entryId }) { item ->
                    SwipeableStockItem(
                        onDelete = { viewModel.delete(item.entryId) },
                        onDuplicate = { onDuplicateEntry(item.entryId) },
                        modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                    ) {
                        StockItemCard(item, state.today, state.leadDays, onClick = { onOpenEntry(item.entryId) })
                    }
                }
            }
        }
        }
    }
    if (addSheet) {
        AddSheet(
            onDismiss = { addSheet = false },
            onScan = { addSheet = false; onScan() },
            onManual = { addSheet = false; onAddManual() },
            onFrozen = { addSheet = false; onAddFrozen() },
        )
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null) },
    )
}

/** Auswahl "Hinzufügen": Barcode scannen, ohne Barcode anlegen oder einfrieren. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(onDismiss: () -> Unit, onScan: () -> Unit, onManual: () -> Unit, onFrozen: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Text(
                stringResource(R.string.stock_add),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
            )
            AddOption(Icons.Outlined.QrCodeScanner, R.string.stock_add_scan, R.string.stock_add_scan_hint, onScan)
            AddOption(Icons.Outlined.Edit, R.string.stock_add_manual_short, R.string.stock_add_manual_hint, onManual)
            AddOption(Icons.Outlined.AcUnit, R.string.frozen_add, R.string.stock_add_frozen_hint, onFrozen)
        }
    }
}

@Composable
private fun AddOption(icon: ImageVector, title: Int, subtitle: Int, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = primary, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(subtitle), style = MaterialTheme.typography.bodyMedium, color = VorratTheme.colors.textSecondary)
        }
    }
}

/** Suchfeld unter der Kopfzeile (Lupe); durchsucht den gefilterten Bestand. */
@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    focusPending: Boolean,
    onFocused: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusPending) {
        if (focusPending) {
            focus.requestFocus()
            onFocused()
        }
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.stock_search_close))
            }
        },
        shape = RoundedCornerShape(24.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = VorratTheme.colors.glass,
            focusedContainerColor = VorratTheme.colors.glassStrong,
            unfocusedBorderColor = VorratTheme.colors.glassBorder,
        ),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
    )
}

/**
 * Übersicht mit Ring: Anteile abgelaufen (rot), bald ab (gelb), gut haltbar (grün).
 * Antippen einer Zeile filtert die Liste.
 */
@Composable
private fun OverviewCard(state: StockUiState, onFilter: (StockFilter) -> Unit, modifier: Modifier = Modifier) {
    val colors = VorratTheme.colors
    val total = state.totalCount.coerceAtLeast(1)
    val ok = (state.totalCount - state.expiredCount - state.soonCount).coerceAtLeast(0)
    val hat = remember { de.frelina.vorrat.ui.winter.HatWobble() }
    val wobble = colors.winter && !de.frelina.vorrat.ui.winter.rememberReducedMotion()
    val scope = rememberCoroutineScope()
    // Box ohne Beschnitt: die Winter-Mütze darf über die Kachelkante ragen, ohne die Kachel zu vergrößern.
    Box(modifier.fillMaxWidth()) {
        GlassCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SegmentRing(
                    segments = listOf(
                        state.expiredCount.toFloat() / total to colors.danger,
                        state.soonCount.toFloat() / total to colors.warning,
                        ok.toFloat() / total to colors.accent,
                    ),
                    modifier = if (wobble) {
                        Modifier.pointerInput(Unit) { detectTapGestures { scope.launch { hat.wobble() } } }
                    } else {
                        Modifier
                    },
                    size = 56.dp,
                    stroke = 6.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.totalCount.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            pluralStringResource(R.plurals.stock_overview_entries, state.totalCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverviewChip(
                        colors.accent,
                        pluralStringResource(R.plurals.stock_overview_ok, ok, ok),
                        // "Gut haltbar" ist kein eigener Filter: setzt auf "Alle" zurück und wird nie hinterlegt.
                        selected = false,
                    ) { onFilter(StockFilter.ALL) }
                    OverviewChip(
                        colors.warning,
                        pluralStringResource(R.plurals.stock_overview_soon, state.soonCount, state.soonCount),
                        selected = state.filter == StockFilter.SOON,
                    ) { onFilter(StockFilter.SOON) }
                    OverviewChip(
                        colors.danger,
                        pluralStringResource(R.plurals.stock_overview_expired, state.expiredCount, state.expiredCount),
                        selected = state.filter == StockFilter.EXPIRED,
                    ) { onFilter(StockFilter.EXPIRED) }
                }
            }
        }
        if (colors.winter) {
            // Ringmitte liegt 40 dp vom linken Rand und mittig; Krempe sitzt oben rechts auf dem Ring.
            de.frelina.vorrat.ui.winter.SantaHat(hat, Modifier.align(Alignment.CenterStart).offset(x = 44.dp, y = (-20).dp))
        }
    }
}

/** Filter-Chip der Übersicht: Farbpunkt + Text; der aktive Filter ist ausgewählt. Touch-Ziel 48 dp (Material-Standard). */
@Composable
private fun OverviewChip(color: Color, text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, maxLines = 1) },
        leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(color)) },
    )
}

@Composable
private fun SortItem(label: Int, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        leadingIcon = { if (selected) Icon(Icons.Outlined.Check, contentDescription = null) },
    )
}

@Composable
private fun FilterRow(state: StockUiState, viewModel: StockViewModel) {
    var locationMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = state.filter == StockFilter.ALL,
            onClick = { viewModel.setFilter(StockFilter.ALL) },
            label = { Text(stringResource(R.string.stock_filter_all)) },
        )
        Box {
            val selectedLocation = state.locations.firstOrNull { it.id == state.locationId }
            val selectedName = if (state.locationId == StockQueries.NO_LOCATION) {
                stringResource(R.string.location_none)
            } else {
                selectedLocation?.name
            }
            FilterChip(
                selected = selectedName != null,
                onClick = { locationMenu = true },
                label = { Text(selectedName ?: stringResource(R.string.stock_filter_location)) },
                leadingIcon = {
                    if (selectedLocation != null) {
                        LocationGlyph(LocationIcon.of(selectedLocation.icon))
                    } else {
                        Icon(Icons.Outlined.Place, contentDescription = null)
                    }
                },
            )
            DropdownMenu(expanded = locationMenu, onDismissRequest = { locationMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stock_filter_all_locations)) },
                    leadingIcon = { Icon(Icons.Outlined.Place, contentDescription = null) },
                    onClick = { viewModel.setLocation(null); locationMenu = false },
                )
                if (state.unassignedCount > 0 || state.locationId == StockQueries.NO_LOCATION) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.stock_filter_no_location, state.unassignedCount)) },
                        leadingIcon = { Icon(Icons.Outlined.WrongLocation, contentDescription = null) },
                        onClick = { viewModel.setLocation(StockQueries.NO_LOCATION); locationMenu = false },
                    )
                }
                state.locations.forEach { loc ->
                    DropdownMenuItem(
                        text = { Text(loc.name) },
                        leadingIcon = { LocationGlyph(LocationIcon.of(loc.icon)) },
                        onClick = { viewModel.setLocation(loc.id); locationMenu = false },
                    )
                }
            }
        }
        if (state.levelOptions.isNotEmpty() || state.level != null) {
            SlotFilterChip(
                selected = state.level,
                options = state.levelOptions,
                chipLabel = R.string.stock_filter_level,
                allLabel = R.string.stock_filter_all_levels,
                valueLabel = R.string.level_label,
                onSelect = viewModel::setLevel,
            )
        }
        if (state.shelfOptions.isNotEmpty() || state.shelf != null) {
            SlotFilterChip(
                selected = state.shelf,
                options = state.shelfOptions,
                chipLabel = R.string.stock_filter_shelf,
                allLabel = R.string.stock_filter_all_shelves,
                valueLabel = R.string.shelf_label,
                onSelect = viewModel::setShelf,
            )
        }
        listOf(
            StockFilter.SOON to R.string.stock_filter_soon,
            StockFilter.EXPIRED to R.string.stock_filter_expired,
            StockFilter.FROZEN to R.string.stock_filter_frozen,
        ).forEach { (filter, label) ->
            FilterChip(
                selected = state.filter == filter,
                onClick = { viewModel.setFilter(filter) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

/** Filter-Chip mit Auswahlmenü für Ebene bzw. Fach. */
@Composable
private fun SlotFilterChip(
    selected: Int?,
    options: List<Int>,
    chipLabel: Int,
    allLabel: Int,
    valueLabel: Int,
    onSelect: (Int?) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { menu = true },
            label = { Text(if (selected != null) stringResource(valueLabel, selected) else stringResource(chipLabel)) },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(allLabel)) },
                onClick = { onSelect(null); menu = false },
            )
            options.forEach { n ->
                DropdownMenuItem(
                    text = { Text(stringResource(valueLabel, n)) },
                    onClick = { onSelect(n); menu = false },
                )
            }
        }
    }
}

/**
 * Eintrag mit Wischgesten: nach links (Ende → Anfang) löschen, nach rechts (Anfang → Ende) duplizieren.
 * Duplizieren öffnet das vorbelegte Formular; die Kopie entsteht erst beim Speichern, der Eintrag springt zurück. Für Screenreader gibt es dieselben Aktionen als
 * Bedienungshilfen-Aktionen.
 */
@Composable
internal fun SwipeableStockItem(
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Erst ab 40 % der Breite auslösen (Standard sind 56 dp – zu empfindlich, kurze Wischer beim Scrollen würden löschen/duplizieren).
    val swipeState = de.frelina.vorrat.ui.components.rememberListSwipeState()
    val scope = rememberCoroutineScope()
    val deleteLabel = stringResource(R.string.stock_swipe_delete)
    val duplicateLabel = stringResource(R.string.stock_swipe_duplicate)
    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(deleteLabel) { onDelete(); true },
                    CustomAccessibilityAction(duplicateLabel) { onDuplicate(); true },
                )
            },
        backgroundContent = { SwipeBackground(swipeState.dismissDirection, deleteLabel, duplicateLabel) },
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.StartToEnd -> {
                    onDuplicate()
                    scope.launch { swipeState.reset() }
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
    ) { content() }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue, deleteLabel: String, duplicateLabel: String) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> colors.errorContainer to colors.onErrorContainer
        // Getöntes Glas statt weißer Fläche.
        SwipeToDismissBoxValue.StartToEnd -> VorratTheme.colors.info.copy(alpha = 0.22f) to VorratTheme.colors.info
        SwipeToDismissBoxValue.Settled -> Color.Transparent to colors.onSurface
    }
    Row(
        Modifier
            .fillMaxSize()
            .background(container)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (direction == SwipeToDismissBoxValue.EndToStart) Arrangement.End else Arrangement.Start,
    ) {
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = content)
                Spacer(Modifier.width(12.dp))
                Text(duplicateLabel, color = content, style = MaterialTheme.typography.titleSmall)
            }
            SwipeToDismissBoxValue.EndToStart -> {
                Text(deleteLabel, color = content, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(12.dp))
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = content)
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
}

/** Hinweis auf Einträge ohne Ort (z. B. im Laden erfasst) mit Sprung zum Filter "Ohne Ort"; dezent in Warnfarbe. */
@Composable
private fun UnassignedBanner(count: Int, onShow: () -> Unit) {
    GlassBanner(
        icon = Icons.Outlined.Place,
        text = pluralStringResource(R.plurals.stock_unassigned_banner, count, count),
        actionLabel = stringResource(R.string.stock_unassigned_show),
        onAction = onShow,
        color = VorratTheme.colors.warning,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** Hinweis auf bald ablaufende Produkte mit Sprung zu den Rezeptvorschlägen (Glas statt weißer Fläche). */
@Composable
private fun RecipeBanner(count: Int, onShow: () -> Unit) {
    GlassBanner(
        icon = Icons.Outlined.Restaurant,
        text = pluralStringResource(R.plurals.recipes_banner, count, count),
        actionLabel = stringResource(R.string.recipes_banner_show),
        onAction = onShow,
        color = VorratTheme.colors.accent,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
