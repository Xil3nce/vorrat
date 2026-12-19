package de.frelina.vorrat.ui.product

import de.frelina.vorrat.ui.theme.VorratTheme
import de.frelina.vorrat.ui.components.SectionLabel
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import de.frelina.vorrat.ui.components.GlassIconButton
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.WrongLocation
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import de.frelina.vorrat.ui.components.GlassCard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.frelina.vorrat.R
import de.frelina.vorrat.data.db.LocationEntity
import de.frelina.vorrat.data.db.QuantityTypeEntity
import de.frelina.vorrat.data.db.UnitEntity
import de.frelina.vorrat.data.off.LookupErrorKind
import de.frelina.vorrat.data.repo.SaveResult
import de.frelina.vorrat.ui.components.AutocompleteField
import de.frelina.vorrat.ui.components.DateField
import de.frelina.vorrat.ui.components.ErrorSupportingText
import de.frelina.vorrat.ui.components.NumberField
import de.frelina.vorrat.ui.components.ProductImage
import de.frelina.vorrat.ui.components.SelectField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockFormScreen(
    onDone: () -> Unit,
    /** Barcode-Scanner öffnen (Argument: Produktname für den Titel); null = kein Scan-Knopf. */
    onScanBarcode: ((String) -> Unit)? = null,
    /** Scanner nach dem Laden einmal von selbst öffnen (z. B. "Barcode scannen" im Einkauf). */
    autoScan: Boolean = false,
    viewModel: StockFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var autoScanDone by rememberSaveable { mutableStateOf(!autoScan) }
    LaunchedEffect(state.loading) {
        if (!state.loading && !autoScanDone) {
            autoScanDone = true
            if (onScanBarcode != null && state.mode == FormMode.NEW_PRODUCT && state.product.barcode.isBlank()) {
                onScanBarcode(state.product.name)
            }
        }
    }
    val locations by viewModel.locations.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    val types by viewModel.quantityTypes.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val manualNames by viewModel.manualProductNames.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.saved.collect { onDone() } }

    val title = if (viewModel.draftMode) R.string.purchase_edit_title else when (state.mode) {
        FormMode.NEW_PRODUCT -> when {
            state.frozenMode -> R.string.frozen_add_title
            viewModel.fromScan -> R.string.add_title
            else -> R.string.add_manual_title
        }
        FormMode.EXISTING_PRODUCT -> if (viewModel.duplicating) R.string.duplicate_entry_title else R.string.add_title
        FormMode.EDIT_ENTRY -> R.string.edit_entry_title
        FormMode.EDIT_PRODUCT -> R.string.edit_product_title
    }

    val editableProduct = state.mode == FormMode.NEW_PRODUCT || state.mode == FormMode.EDIT_PRODUCT
    val showProductExtras = editableProduct && !state.frozenMode
    val showEntry = state.mode != FormMode.EDIT_PRODUCT
    // "Weitere Angaben": beim Neuanlegen zu; beim Bearbeiten offen, wenn dort Werte stehen. Fehler öffnen sie immer.
    var extrasOpen by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val extrasSummary = extrasSummary(state, showProductExtras, showEntry, units)
    val extrasError = (showProductExtras && state.product.hasExtraError()) || (showEntry && state.entry.hasExtraError())
    LaunchedEffect(state.loading) {
        if (!state.loading && extrasOpen == null) {
            val editing = state.mode != FormMode.NEW_PRODUCT || viewModel.draftMode
            extrasOpen = editing && extrasSummary.isNotEmpty()
        }
    }
    LaunchedEffect(extrasError) { if (extrasError) extrasOpen = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onDone, Modifier.padding(start = 8.dp))
                },
            )
        },
        bottomBar = {
            if (!state.loading) {
                // Fester Speichern-Knopf unten auf leichtem Verlauf (bleibt über der Tastatur).
                val bar = VorratTheme.colors.bar
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to bar, 1f to bar))
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
                ) {
                    Button(
                        onClick = viewModel::save,
                        enabled = !state.saving,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.add_loading_off))
                }
            }
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LookupHints(state)

            if (editableProduct && state.frozenMode) {
                AutocompleteField(
                    value = state.product.name,
                    onValueChange = { v -> viewModel.updateProduct { it.copy(name = v, nameError = null) } },
                    label = stringResource(R.string.frozen_name_label),
                    suggestions = manualNames,
                    supportingText = {
                        if (state.product.nameError != null) ErrorSupportingText(state.product.nameError!!)
                        else Text(stringResource(R.string.frozen_name_hint))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (editableProduct) {
                ProductHeader(
                    form = state.product,
                    imageError = state.imageError,
                    onChange = viewModel::updateProduct,
                    onImagePicked = viewModel::onImagePicked,
                    onRemoveImage = viewModel::removeImage,
                )
                // Neues Produkt ohne Barcode (z. B. nur mit Namen abgehakt): Barcode scannen übernimmt die Produktdaten.
                if (onScanBarcode != null && state.mode == FormMode.NEW_PRODUCT && state.product.barcode.isBlank()) {
                    OutlinedButton(
                        onClick = { onScanBarcode(state.product.name) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.form_scan_barcode))
                    }
                }
            } else {
                state.existingProduct?.let { p ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProductImage(p.imagePath, size = 56.dp, name = p.name)
                        Column {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            p.brand?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VorratTheme.colors.textSecondary) }
                        }
                    }
                }
            }

            if (showEntry) {
                SectionTitle(R.string.section_stock)
                StockFields(
                    form = state.entry,
                    locations = locations,
                    onChange = viewModel::updateEntry,
                    onCreateLocation = viewModel::createLocation,
                    onSetFrozen = viewModel::setFrozen,
                    nfcEntryId = viewModel.nfcEntryId,
                    onNfcWritten = viewModel::onNfcWritten,
                    onClearNfc = viewModel::clearNfcTag,
                )
            }

            if (showProductExtras || showEntry) {
                ExtrasCard(
                    expanded = extrasOpen == true || extrasError,
                    onToggle = { extrasOpen = extrasOpen != true },
                    subtitle = when {
                        extrasSummary.isNotEmpty() -> extrasSummary
                        showProductExtras -> stringResource(R.string.form_more_hint)
                        else -> stringResource(R.string.form_more_hint_entry)
                    },
                ) {
                    if (showProductExtras) {
                        ProductExtraFields(form = state.product, units = units, categories = categories, rules = rules, onChange = viewModel::updateProduct)
                    }
                    if (showEntry) {
                        EntryExtraFields(form = state.entry, locations = locations, types = types, onChange = viewModel::updateEntry)
                    }
                }
            }
        }
    }

    state.barcodeConflict?.let { other ->
        BarcodeConflictDialog(
            other = other,
            barcode = state.product.barcode,
            canUseOther = state.mode == FormMode.NEW_PRODUCT,
            // Im Einkauf nicht: dort wird der Artikel einfach zum gescannten Produkt.
            canTakeOver = !viewModel.draftMode,
            onUseOther = viewModel::useConflictingProduct,
            onTakeOver = viewModel::takeOverBarcode,
            onDismiss = viewModel::dismissBarcodeConflict,
        )
    }

    state.mergeOffer?.let { offer ->
        AlertDialog(
            onDismissRequest = viewModel::dismissMerge,
            title = { Text(stringResource(R.string.merge_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.merge_text,
                        offer.target.quantity,
                        offer.entry.quantity,
                        offer.target.quantity + offer.entry.quantity,
                    ),
                )
            },
            confirmButton = { TextButton(onClick = viewModel::confirmMerge) { Text(stringResource(R.string.merge_confirm)) } },
            dismissButton = { TextButton(onClick = viewModel::keepSeparate) { Text(stringResource(R.string.merge_keep_separate)) } },
        )
    }
}

/**
 * Der Barcode gehört schon einem anderen Produkt: zeigt es (Bild, Name, Marke, Herkunft) und bietet an, dieses
 * Produkt zu verwenden oder den Barcode für das eigene Produkt zu übernehmen.
 */
@Composable
private fun BarcodeConflictDialog(
    other: de.frelina.vorrat.data.db.ProductEntity,
    barcode: String,
    canUseOther: Boolean,
    canTakeOver: Boolean,
    onUseOther: () -> Unit,
    onTakeOver: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.barcode_conflict_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.barcode_conflict_text, barcode))
                de.frelina.vorrat.ui.components.GlassCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        de.frelina.vorrat.ui.components.ProductImage(other.imagePath, 48.dp, name = other.name)
                        Column(Modifier.weight(1f)) {
                            Text(other.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            other.brand?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = VorratTheme.colors.textSecondary)
                            }
                            Text(
                                stringResource(
                                    if (other.source == de.frelina.vorrat.data.db.ProductSource.OPEN_FOOD_FACTS) {
                                        R.string.barcode_conflict_source_off
                                    } else {
                                        R.string.barcode_conflict_source_manual
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = VorratTheme.colors.textTertiary,
                            )
                        }
                    }
                }
                if (canTakeOver) {
                    Text(
                        stringResource(R.string.barcode_conflict_takeover_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = VorratTheme.colors.textSecondary,
                    )
                }
                if (canUseOther) {
                    androidx.compose.material3.OutlinedButton(onClick = onUseOther, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.barcode_conflict_use_other))
                    }
                }
                if (canTakeOver) {
                    androidx.compose.material3.Button(onClick = onTakeOver, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.barcode_conflict_take_over))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SectionTitle(text: Int) {
    SectionLabel(stringResource(text))
}

@Composable
private fun LookupHints(state: StockFormState) {
    val messages = buildList {
        if (state.prefilledFromOff) add(R.string.add_prefilled_hint)
        if (state.packageUnparsed) add(R.string.add_package_unparsed)
        if (state.lookupNotFound) add(R.string.scan_off_not_found)
        when (state.lookupError) {
            LookupErrorKind.NO_NETWORK -> add(R.string.scan_error_network)
            LookupErrorKind.TIMEOUT -> add(R.string.scan_error_timeout)
            LookupErrorKind.RATE_LIMITED -> add(R.string.scan_error_rate_limited)
            LookupErrorKind.SERVER -> add(R.string.scan_error_server)
            null -> Unit
        }
    }
    if (messages.isEmpty()) return
    GlassCard(border = BorderStroke(1.dp, VorratTheme.colors.info.copy(alpha = 0.5f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            messages.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = VorratTheme.colors.info) }
        }
    }
}

private fun ProductForm.hasExtraError() = packageSizeError != null || minStockError != null || barcodeDuplicate

private fun EntryForm.hasExtraError() = levelError != null || shelfError != null || quantityTypeMissing

/** Kurzfassung der ausgefüllten Felder in "Weitere Angaben" (leer = nichts eingetragen). */
@Composable
private fun extrasSummary(state: StockFormState, product: Boolean, entry: Boolean, units: List<UnitEntity>): String {
    val parts = mutableListOf<String>()
    if (product) {
        val p = state.product
        p.brand.takeIf { it.isNotBlank() }?.let(parts::add)
        p.category.takeIf { it.isNotBlank() }?.let(parts::add)
        p.packageSize.takeIf { it.isNotBlank() }?.let { size ->
            val unit = units.firstOrNull { it.id == p.unitId }?.symbol.orEmpty()
            parts += "$size $unit".trim()
        }
        p.barcode.takeIf { it.isNotBlank() }?.let(parts::add)
        p.minStock.takeIf { it.isNotBlank() }?.let { parts += stringResource(R.string.form_min_stock_value, it) }
    }
    if (entry) {
        val e = state.entry
        e.level.trim().toIntOrNull()?.let { parts += stringResource(R.string.level_label, it) }
        e.shelf.trim().toIntOrNull()?.let { parts += stringResource(R.string.shelf_label, it) }
        e.note.takeIf { it.isNotBlank() }?.let { parts += it.trim().lines().first() }
    }
    return parts.joinToString(" · ")
}

/** Bild-Kachel (Tippen: Foto aufnehmen, Galerie, entfernen) neben dem Namensfeld. */
@Composable
private fun ProductHeader(
    form: ProductForm,
    imageError: Boolean,
    onChange: ((ProductForm) -> ProductForm) -> Unit,
    onImagePicked: (Uri) -> Unit,
    onRemoveImage: () -> Unit,
) {
    val context = LocalContext.current
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var imageMenu by remember { mutableStateOf(false) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let(onImagePicked)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onImagePicked)
    }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box {
            val shape = RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .size(64.dp)
                    .clip(shape)
                    .background(VorratTheme.colors.glass)
                    .border(1.dp, VorratTheme.colors.glassBorder, shape)
                    .clickable(onClickLabel = stringResource(R.string.form_image_change)) { imageMenu = true },
                contentAlignment = Alignment.Center,
            ) {
                if (form.imagePath != null) {
                    ProductImage(form.imagePath, size = 64.dp)
                } else {
                    Icon(
                        Icons.Outlined.AddAPhoto,
                        contentDescription = stringResource(R.string.form_image_change),
                        tint = VorratTheme.colors.textSecondary,
                    )
                }
            }
            DropdownMenu(expanded = imageMenu, onDismissRequest = { imageMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.image_take_photo)) },
                    leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null) },
                    onClick = {
                        imageMenu = false
                        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        cameraUri = uri
                        takePicture.launch(uri)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.image_pick_gallery)) },
                    leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                    onClick = {
                        imageMenu = false
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                if (form.imagePath != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.image_remove)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        onClick = { imageMenu = false; onRemoveImage() },
                    )
                }
            }
        }
        OutlinedTextField(
            value = form.name,
            onValueChange = { v -> onChange { it.copy(name = v, nameError = null) } },
            label = { Text(stringResource(R.string.field_name)) },
            singleLine = true,
            isError = form.nameError != null,
            supportingText = form.nameError?.let { { ErrorSupportingText(it) } },
            modifier = Modifier.weight(1f),
        )
    }
    if (imageError) Text(stringResource(R.string.image_error), color = MaterialTheme.colorScheme.error)
}

/** Aufklappbare Glas-Karte mit Titel und grauem Untertitel. */
@Composable
private fun ExtrasCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.form_more_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = VorratTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = VorratTheme.colors.textSecondary,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content() }
        }
    }
}

@Composable
private fun ProductExtraFields(
    form: ProductForm,
    units: List<UnitEntity>,
    categories: List<String>,
    rules: Map<String, String>,
    onChange: ((ProductForm) -> ProductForm) -> Unit,
) {
    OutlinedTextField(
        value = form.brand,
        onValueChange = { v -> onChange { it.copy(brand = v) } },
        label = { Text(stringResource(R.string.field_brand)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    AutocompleteField(
        value = form.category,
        onValueChange = { v -> onChange { it.copy(category = v) } },
        label = stringResource(R.string.field_category),
        suggestions = categories,
        supportingText = { Text(stringResource(R.string.field_category_help)) },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(
            value = form.packageSize,
            onValueChange = { v -> onChange { it.copy(packageSize = v, packageSizeError = null) } },
            label = stringResource(R.string.field_package_size),
            error = form.packageSizeError,
            decimal = true,
            modifier = Modifier.weight(1f),
        )
        val noneLabel = stringResource(R.string.field_unit_none)
        SelectField(
            label = stringResource(R.string.field_unit),
            options = listOf<UnitEntity?>(null) + units,
            selected = units.firstOrNull { it.id == form.unitId },
            optionLabel = { it?.symbol ?: noneLabel },
            onSelect = { u -> onChange { it.copy(unitId = u?.id) } },
            modifier = Modifier.weight(1f),
        )
    }
    OutlinedTextField(
        value = form.barcode,
        onValueChange = { v -> onChange { it.copy(barcode = v.filter(Char::isLetterOrDigit), barcodeDuplicate = false) } },
        label = { Text(stringResource(R.string.field_barcode)) },
        singleLine = true,
        isError = form.barcodeDuplicate,
        supportingText = if (form.barcodeDuplicate) {
            { Text(stringResource(R.string.error_duplicate_barcode), color = MaterialTheme.colorScheme.error) }
        } else {
            null
        },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    NumberField(
        value = form.minStock,
        onValueChange = { v -> onChange { it.copy(minStock = v.filter(Char::isDigit).take(3), minStockError = null) } },
        label = stringResource(R.string.field_min_stock),
        error = form.minStockError,
        modifier = Modifier.fillMaxWidth(),
    )
    if (form.minStockError == null) {
        Text(
            stringResource(R.string.field_min_stock_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val detected = remember(form.name, form.category, form.categoryTags, rules) {
        de.frelina.vorrat.domain.IngredientMatcher.match(form.name, form.category.ifBlank { null }, form.categoryTags, rules)
            ?.let(de.frelina.vorrat.domain.IngredientGroups::label)
    }
    de.frelina.vorrat.ui.components.IngredientGroupField(
        label = stringResource(R.string.field_ingredient_group),
        selected = form.ingredientGroup,
        nullOptionLabel = if (detected != null) {
            stringResource(R.string.ingredient_group_auto_detected, detected)
        } else {
            stringResource(R.string.ingredient_group_auto_none)
        },
        onSelect = { g -> onChange { it.copy(ingredientGroup = g) } },
        supportingText = { Text(stringResource(R.string.field_ingredient_group_help)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Abschnitt "Bestand": Anzahl, Ort, Ablaufdatum, Eingefroren (mit Datum und NFC-Chip). */
@Composable
private fun StockFields(
    form: EntryForm,
    locations: List<LocationEntity>,
    onChange: ((EntryForm) -> EntryForm) -> Unit,
    onCreateLocation: suspend (String) -> SaveResult,
    onSetFrozen: (Boolean) -> Unit,
    nfcEntryId: String,
    onNfcWritten: (String) -> Unit,
    onClearNfc: () -> Unit,
) {
    var newLocationDialog by remember { mutableStateOf(false) }
    var nfcDialog by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(
            onClick = {
                onChange {
                    val n = (it.quantity.toIntOrNull() ?: 1) - 1
                    it.copy(quantity = n.coerceAtLeast(1).toString(), quantityError = null)
                }
            },
            modifier = Modifier.size(48.dp),
        ) { Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.action_decrease)) }
        NumberField(
            value = form.quantity,
            onValueChange = { v -> onChange { it.copy(quantity = v, quantityError = null) } },
            label = stringResource(R.string.field_quantity),
            error = form.quantityError,
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(
            onClick = {
                onChange {
                    val n = (it.quantity.toIntOrNull() ?: 0) + 1
                    it.copy(quantity = n.coerceAtLeast(1).toString(), quantityError = null)
                }
            },
            modifier = Modifier.size(48.dp),
        ) { Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.action_increase)) }
    }

    if (locations.isEmpty()) {
        Text(stringResource(R.string.add_no_locations), style = MaterialTheme.typography.bodyMedium)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SelectField(
            label = stringResource(R.string.field_location),
            options = locations,
            selected = locations.firstOrNull { it.id == form.locationId },
            optionLabel = { it.name },
            onSelect = { loc -> onChange { it.copy(locationId = loc.id) } },
            emptyText = stringResource(R.string.location_none_later),
            supportingText = if (form.locationId == null) {
                { Text(stringResource(R.string.field_location_optional_hint)) }
            } else {
                null
            },
            modifier = Modifier.weight(1f),
            extraItem = { close ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.location_none_later)) },
                    leadingIcon = { Icon(Icons.Outlined.WrongLocation, contentDescription = null) },
                    onClick = { close(); onChange { it.copy(locationId = null, level = "", shelf = "") } },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.add_new_location)) },
                    leadingIcon = { Icon(Icons.Outlined.AddLocationAlt, contentDescription = null) },
                    onClick = { close(); newLocationDialog = true },
                )
            },
        )
        IconButton(onClick = { newLocationDialog = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.AddLocationAlt, contentDescription = stringResource(R.string.add_new_location))
        }
    }
    DateField(
        value = form.expiry,
        onValueChange = { v -> onChange { it.copy(expiry = v, expiryError = null) } },
        label = stringResource(R.string.field_expiry),
        error = form.expiryError,
        modifier = Modifier.fillMaxWidth(),
        scanEnabled = true,
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.AcUnit, contentDescription = null)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.frozen_switch), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.frozen_switch_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = form.frozen, onCheckedChange = onSetFrozen)
    }
    if (form.frozen) {
        DateField(
            value = form.frozenAt,
            onValueChange = { v -> onChange { it.copy(frozenAt = v, frozenAtError = null) } },
            label = stringResource(R.string.frozen_at_field),
            error = form.frozenAtError,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Nfc, contentDescription = null)
            Text(
                stringResource(if (form.nfcTagId != null) R.string.nfc_linked else R.string.nfc_not_linked),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (form.nfcTagId != null) {
                TextButton(onClick = onClearNfc) { Text(stringResource(R.string.nfc_unlink)) }
            }
            OutlinedButton(onClick = { nfcDialog = true }) {
                Text(stringResource(if (form.nfcTagId != null) R.string.nfc_rewrite else R.string.nfc_write))
            }
        }
    }
    if (nfcDialog) {
        de.frelina.vorrat.nfc.NfcDialog(
            mode = de.frelina.vorrat.nfc.NfcMode.Write(nfcEntryId),
            onDismiss = { nfcDialog = false },
            onWritten = { tagId -> nfcDialog = false; onNfcWritten(tagId) },
        )
    }
    if (newLocationDialog) {
        NameDialog(
            title = stringResource(R.string.locations_new),
            label = stringResource(R.string.locations_name),
            initial = "",
            onDismiss = { newLocationDialog = false },
            onConfirm = onCreateLocation,
        )
    }
}

/** Optionale Angaben zum Eintrag: Ebene/Fach, Menge-Art, Notiz. */
@Composable
private fun EntryExtraFields(
    form: EntryForm,
    locations: List<LocationEntity>,
    types: List<QuantityTypeEntity>,
    onChange: ((EntryForm) -> EntryForm) -> Unit,
) {
    val location = locations.firstOrNull { it.id == form.locationId }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SlotField(
            value = form.level,
            count = location?.levels,
            onValueChange = { v -> onChange { it.copy(level = v, levelError = null) } },
            label = stringResource(R.string.field_level),
            error = form.levelError,
            modifier = Modifier.weight(1f),
        )
        SlotField(
            value = form.shelf,
            count = location?.shelves,
            onValueChange = { v -> onChange { it.copy(shelf = v, shelfError = null) } },
            label = stringResource(R.string.field_shelf),
            error = form.shelfError,
            modifier = Modifier.weight(1f),
        )
    }
    SelectField(
        label = stringResource(R.string.field_quantity_type),
        options = types,
        selected = types.firstOrNull { it.id == form.quantityTypeId },
        optionLabel = { "${it.symbol} – ${it.name}" },
        onSelect = { t -> onChange { it.copy(quantityTypeId = t.id, quantityTypeMissing = false) } },
        isError = form.quantityTypeMissing,
        supportingText = if (form.quantityTypeMissing) {
            { Text(stringResource(R.string.error_required), color = MaterialTheme.colorScheme.error) }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = form.note,
        onValueChange = { v -> onChange { it.copy(note = v) } },
        label = { Text(stringResource(R.string.field_note)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Ebene bzw. Fach: Hat der Ort eine Anzahl festgelegt ([count]), Auswahlliste 1 … count (plus "keine Angabe"
 * und ggf. ein bisher gespeicherter Wert außerhalb des Bereichs); sonst freie Zahleneingabe.
 */
@Composable
private fun SlotField(
    value: String,
    count: Int?,
    onValueChange: (String) -> Unit,
    label: String,
    error: de.frelina.vorrat.domain.ValidationError?,
    modifier: Modifier = Modifier,
) {
    if (count == null || count <= 0) {
        NumberField(value = value, onValueChange = onValueChange, label = label, error = error, modifier = modifier)
        return
    }
    val current = value.trim().toIntOrNull()
    val options: List<Int?> = remember(count, current) {
        listOf<Int?>(null) + ((1..count).toSet() + listOfNotNull(current)).sorted()
    }
    val none = stringResource(R.string.field_slot_none)
    SelectField(
        label = label,
        options = options,
        selected = current,
        optionLabel = { it?.toString() ?: none },
        onSelect = { onValueChange(it?.toString().orEmpty()) },
        modifier = modifier,
    )
}

/**
 * Dialog zur Eingabe eines Namens; [onConfirm] liefert das Speicherergebnis,
 * damit Fehler (leer/doppelt) direkt im Dialog angezeigt werden.
 */
@Composable
fun NameDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> SaveResult,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                label = { Text(label) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { e -> { Text(stringResource(e), color = MaterialTheme.colorScheme.error) } },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    when (onConfirm(text)) {
                        is SaveResult.Saved -> onDismiss()
                        SaveResult.Blank -> error = R.string.error_required
                        SaveResult.Duplicate -> error = R.string.error_duplicate_name
                    }
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
