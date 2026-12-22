package de.frelina.vorrat.ui.stock

import androidx.compose.ui.text.font.FontWeight
import de.frelina.vorrat.ui.theme.VorratTheme
import de.frelina.vorrat.ui.components.GlassIconButton
import java.time.LocalDate
import de.frelina.vorrat.ui.components.NumberField
import de.frelina.vorrat.ui.components.DateField
import de.frelina.vorrat.domain.ValidationError
import de.frelina.vorrat.domain.Validation
import de.frelina.vorrat.domain.Validated
import de.frelina.vorrat.domain.OpenedLogic
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import de.frelina.vorrat.ui.components.GlassCard
import de.frelina.vorrat.ui.components.LocationGlyph
import de.frelina.vorrat.ui.components.LocationIcon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.frelina.vorrat.R
import de.frelina.vorrat.domain.CategoryResolver
import de.frelina.vorrat.domain.Nutrition
import de.frelina.vorrat.domain.NutritionParser
import de.frelina.vorrat.ui.components.ProductImage
import de.frelina.vorrat.ui.components.SectionLabel
import de.frelina.vorrat.ui.components.locationText
import de.frelina.vorrat.ui.components.statusColor
import de.frelina.vorrat.data.db.StockItem
import de.frelina.vorrat.domain.ExpiryLogic
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    onBack: () -> Unit,
    /** Anderen Eintrag anstelle dieses zeigen (nach dem Abspalten einer geöffneten Packung). */
    onReplace: (String) -> Unit,
    onEditEntry: (String) -> Unit,
    onEditProduct: (String) -> Unit,
    viewModel: EntryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nutrition by viewModel.nutrition.collectAsStateWithLifecycle()
    var showNutrition by remember { mutableStateOf(false) }
    var confirmLast by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.closed.collect { onBack() } }
    LaunchedEffect(Unit) { viewModel.replaced.collect { onReplace(it) } }
    var openedDialog by remember { mutableStateOf(false) }
    var nfcDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detail_title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack, Modifier.padding(start = 8.dp))
                },
                actions = {
                    val item = state.item
                    if (item != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 8.dp)) {
                            GlassIconButton(Icons.Outlined.Edit, stringResource(R.string.detail_edit_entry), { onEditEntry(item.entryId) })
                            Box {
                                GlassIconButton(Icons.Outlined.MoreVert, stringResource(R.string.stock_more_actions), { moreMenu = true })
                                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.detail_edit_product)) },
                                        leadingIcon = { Icon(Icons.Outlined.Inventory2, contentDescription = null) },
                                        onClick = { moreMenu = false; onEditProduct(item.productId) },
                                    )
                                    if (item.nfcTagId != null) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.detail_nfc_unlink)) },
                                            leadingIcon = { Icon(Icons.Outlined.Nfc, contentDescription = null) },
                                            onClick = { moreMenu = false; viewModel.clearNfcTag() },
                                        )
                                    }
                                    val error = MaterialTheme.colorScheme.error
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.detail_delete_entry), color = error) },
                                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = error) },
                                        onClick = { moreMenu = false; viewModel.delete() },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val item = state.item
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            item == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.detail_not_found))
            }
            else -> Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeaderCard(
                    item = item,
                    state = state,
                    hasNutrition = nutrition != null,
                    onShowNutrition = { showNutrition = true },
                )
                if (nfcDialog) {
                    de.frelina.vorrat.nfc.NfcDialog(
                        mode = de.frelina.vorrat.nfc.NfcMode.Write(viewModel.nfcEntryId),
                        onDismiss = { nfcDialog = false },
                        onWritten = { tagId -> nfcDialog = false; viewModel.onNfcWritten(tagId) },
                    )
                }

                SectionLabel(stringResource(R.string.detail_quantity), Modifier.padding(top = 8.dp, start = 4.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = { if (item.quantity <= 1) confirmLast = true else viewModel.decrease() },
                            modifier = Modifier.size(48.dp),
                        ) { Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.action_decrease)) }
                        Text(
                            stringResource(R.string.quantity_label, item.quantity),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalIconButton(onClick = viewModel::increase, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.action_increase))
                        }
                    }
                }

                SectionLabel(stringResource(R.string.detail_actions), Modifier.padding(top = 8.dp, start = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ActionButton(
                        Icons.Outlined.LockOpen,
                        stringResource(if (item.openedAt == null) R.string.opened_action else R.string.opened_edit),
                        { openedDialog = true },
                        Modifier.weight(1f),
                    )
                    ActionButton(
                        Icons.Outlined.AddShoppingCart,
                        stringResource(R.string.shopping_add_short),
                        viewModel::addToShoppingList,
                        Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ActionButton(
                        Icons.Outlined.Place,
                        stringResource(if (item.locationId == null) R.string.detail_assign_location else R.string.detail_change_location),
                        { onEditEntry(item.entryId) },
                        Modifier.weight(1f),
                    )
                    ActionButton(
                        Icons.Outlined.Nfc,
                        stringResource(if (item.nfcTagId != null) R.string.nfc_rewrite else R.string.nfc_write),
                        { nfcDialog = true },
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }

    val openedItem = state.item
    if (openedDialog && openedItem != null) {
        OpenedDialog(
            initialDate = openedItem.openedAt ?: LocalDate.now(),
            initialDays = openedItem.openedDays,
            alreadyOpened = openedItem.openedAt != null,
            expiry = openedItem.expiryDate,
            suggestion = viewModel::openedDaysSuggestion,
            onDismiss = { openedDialog = false },
            onConfirm = { date, days -> openedDialog = false; viewModel.markOpened(date, days) },
            onClear = { openedDialog = false; viewModel.clearOpened() },
        )
    }
    val shownNutrition = nutrition
    if (showNutrition && shownNutrition != null) {
        NutritionDialog(shownNutrition, onDismiss = { showNutrition = false })
    }
    if (confirmLast) {
        AlertDialog(
            onDismissRequest = { confirmLast = false },
            title = { Text(stringResource(R.string.detail_last_confirm_title)) },
            text = { Text(stringResource(R.string.detail_last_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { confirmLast = false; viewModel.decrease() }) {
                    Text(stringResource(R.string.detail_remove))
                }
            },
            dismissButton = { TextButton(onClick = { confirmLast = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** Kopfkarte: Bild, Name, "Marke · Kategorie · Packung" und darunter die Eckdaten des Eintrags im Raster. */
@Composable
private fun HeaderCard(item: StockItem, state: EntryDetailState, hasNutrition: Boolean, onShowNutrition: () -> Unit) {
    val colors = VorratTheme.colors
    val product = state.product
    val packageText = product?.packageSize?.let { size ->
        val unit = state.units.firstOrNull { it.id == product.unitId }?.symbol.orEmpty()
        stringResource(R.string.detail_package_value, size.toPlainString(), unit).trim()
    }
    val subtitle = listOfNotNull(
        item.brand?.takeIf { it.isNotBlank() },
        CategoryResolver.displayName(product?.category),
        packageText,
    ).joinToString(" · ")
    GlassCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProductImage(item.imagePath, size = 72.dp, name = item.productName)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(item.productName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (subtitle.isNotEmpty()) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
                if (hasNutrition) {
                    IconButton(onClick = onShowNutrition) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.nutrition_show),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 14.dp), color = colors.glassBorder)
            val expiry = item.effectiveExpiry
            val stateLines = buildList {
                item.openedAt?.let { add(stringResource(R.string.detail_opened_since, Validation.formatDate(it))) }
                item.frozenAt?.let { add(stringResource(R.string.detail_frozen_since, Validation.formatDate(it))) }
                if (isEmpty()) add(stringResource(R.string.detail_state_unopened))
            }
            val cells = buildList {
                add(
                    DetailCell(
                        stringResource(R.string.field_location),
                        if (item.locationId == null) stringResource(R.string.detail_location_none) else locationText(item),
                        if (item.locationId == null) colors.warning else null,
                        icon = if (item.locationId == null) null else LocationIcon.of(item.locationIcon),
                    ),
                )
                add(
                    DetailCell(
                        stringResource(if (expiry != null && expiry != item.expiryDate) R.string.detail_use_by else R.string.detail_expiry),
                        expiry?.let { Validation.formatDate(it) } ?: stringResource(R.string.detail_expiry_none),
                        expiry?.let { statusColor(ExpiryLogic.status(it, state.today, state.leadDays)) },
                    ),
                )
                add(DetailCell(stringResource(R.string.detail_state), stateLines.joinToString("\n")))
                add(
                    DetailCell(
                        stringResource(R.string.detail_nfc),
                        stringResource(if (item.nfcTagId != null) R.string.detail_nfc_yes else R.string.detail_nfc_no),
                    ),
                )
                product?.barcode?.takeIf { it.isNotBlank() }?.let { add(DetailCell(stringResource(R.string.field_barcode), it)) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                cells.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { cell -> DetailValue(cell, Modifier.weight(1f)) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item.note?.takeIf { it.isNotBlank() }?.let {
                    DetailValue(DetailCell(stringResource(R.string.field_note), it), Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private data class DetailCell(val label: String, val value: String, val color: Color? = null, val icon: LocationIcon? = null)

@Composable
private fun DetailValue(cell: DetailCell, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(cell.label, style = MaterialTheme.typography.labelMedium, color = VorratTheme.colors.textSecondary)
        Row {
            cell.icon?.let { LocationGlyph(it, Modifier.padding(top = 2.dp, end = 6.dp), size = 20.dp) }
            Text(
                cell.value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = cell.color ?: MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(48.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Eine Zeile der Nährwerttabelle; [indented] für "davon …"-Werte. */
private data class NutritionRow(val label: String, val value: String?, val indented: Boolean = false)

/** Nährwerttabelle je 100 g/ml; fehlende Werte werden ausgelassen. */
@Composable
private fun NutritionDialog(nutrition: Nutrition, onDismiss: () -> Unit) {
    val g = stringResource(R.string.nutrition_unit_g)
    fun grams(value: Double?) = value?.let { NutritionParser.formatAmount(it) + " " + g }
    val energy = if (nutrition.energyKj != null && nutrition.energyKcal != null) {
        stringResource(
            R.string.nutrition_energy_value,
            NutritionParser.formatEnergy(nutrition.energyKj),
            NutritionParser.formatEnergy(nutrition.energyKcal),
        )
    } else {
        null
    }
    val rows = listOf(
        NutritionRow(stringResource(R.string.nutrition_energy), energy),
        NutritionRow(stringResource(R.string.nutrition_fat), grams(nutrition.fat)),
        NutritionRow(stringResource(R.string.nutrition_saturated_fat), grams(nutrition.saturatedFat), indented = true),
        NutritionRow(stringResource(R.string.nutrition_carbohydrates), grams(nutrition.carbohydrates)),
        NutritionRow(stringResource(R.string.nutrition_sugars), grams(nutrition.sugars), indented = true),
        NutritionRow(stringResource(R.string.nutrition_fiber), grams(nutrition.fiber)),
        NutritionRow(stringResource(R.string.nutrition_proteins), grams(nutrition.proteins)),
        NutritionRow(stringResource(R.string.nutrition_salt), grams(nutrition.salt)),
    ).filter { it.value != null }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        title = { Text(stringResource(R.string.nutrition_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(if (nutrition.perMl) R.string.nutrition_per_100ml else R.string.nutrition_per_100g),
                    style = MaterialTheme.typography.labelLarge,
                )
                HorizontalDivider()
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            row.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(start = if (row.indented) 16.dp else 0.dp),
                        )
                        Text(row.value.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
                Text(
                    stringResource(R.string.nutrition_source),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

/** "Geöffnet am": Datum (heute vorbelegt) und Haltbarkeit nach dem Öffnen in Tagen (mit Vorschlag). */
@Composable
private fun OpenedDialog(
    initialDate: LocalDate,
    initialDays: Int?,
    alreadyOpened: Boolean,
    expiry: LocalDate?,
    suggestion: suspend () -> Pair<Int?, Boolean>,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, Int?) -> Unit,
    onClear: () -> Unit,
) {
    var dateText by remember { mutableStateOf(Validation.formatDate(initialDate)) }
    var daysText by remember { mutableStateOf(initialDays?.toString().orEmpty()) }
    var fromOff by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (initialDays == null) {
            val (days, off) = suggestion()
            if (days != null && daysText.isEmpty()) {
                daysText = days.toString()
                fromOff = off
            }
        }
    }
    val date = (Validation.optionalDate(dateText) as? Validated.Ok)?.value
    val daysV = Validation.optionalWholeNumber(daysText)
    val days = (daysV as? Validated.Ok)?.value
    val useBy = OpenedLogic.useBy(date, days)
    val valid = date != null && daysV is Validated.Ok && (days == null || days <= OpenedLogic.MAX_DAYS)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.LockOpen, contentDescription = null) },
        title = { Text(stringResource(R.string.opened_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = stringResource(R.string.opened_date),
                    error = if (dateText.isNotEmpty() && date == null) ValidationError.INVALID_DATE else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                NumberField(
                    value = daysText,
                    onValueChange = { v -> daysText = v.filter(Char::isDigit).take(4); fromOff = false },
                    label = stringResource(R.string.opened_days) + " (" + stringResource(R.string.optional) + ")",
                    error = (daysV as? Validated.Error)?.error,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (fromOff) {
                    Text(stringResource(R.string.opened_days_from_off), style = MaterialTheme.typography.bodySmall)
                }
                if (useBy != null) {
                    val effective = OpenedLogic.effectiveExpiry(expiry, date, days)
                    Text(
                        stringResource(R.string.opened_use_by, Validation.formatDate(effective)),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                if (!alreadyOpened) {
                    Text(
                        stringResource(R.string.opened_split_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (date != null) onConfirm(date, days) }, enabled = valid) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (alreadyOpened) TextButton(onClick = onClear) { Text(stringResource(R.string.opened_clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
