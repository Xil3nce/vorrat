package de.frelina.vorrat.ui.shopping

import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.frelina.vorrat.R
import de.frelina.vorrat.data.db.DepartmentEntity
import de.frelina.vorrat.data.db.ProductEntity
import de.frelina.vorrat.data.off.LookedUpProduct
import de.frelina.vorrat.data.off.LookupErrorKind
import de.frelina.vorrat.data.off.OpenFoodFactsSource
import de.frelina.vorrat.data.off.SearchResult
import de.frelina.vorrat.data.purchase.PurchaseDraft
import de.frelina.vorrat.data.purchase.PurchaseDraftStore
import de.frelina.vorrat.data.purchase.PurchaseLogic
import de.frelina.vorrat.data.repo.ProductRepository
import de.frelina.vorrat.data.repo.ProductSearchRepository
import de.frelina.vorrat.data.repo.DepartmentRepository
import de.frelina.vorrat.data.repo.ShoppingEntry
import de.frelina.vorrat.data.repo.ShoppingItemUpdate
import de.frelina.vorrat.data.repo.ShoppingList
import de.frelina.vorrat.data.repo.ShoppingRepository
import de.frelina.vorrat.data.repo.CatalogRepository
import de.frelina.vorrat.data.settings.SettingsRepository
import de.frelina.vorrat.domain.BoardInput
import de.frelina.vorrat.domain.BoardRow
import de.frelina.vorrat.domain.DepartmentDefaults
import de.frelina.vorrat.domain.DepartmentResolver
import de.frelina.vorrat.domain.ProductSuggest
import de.frelina.vorrat.domain.Shortage
import de.frelina.vorrat.domain.ShoppingBoard
import de.frelina.vorrat.domain.ShopMode
import de.frelina.vorrat.ui.components.UiMessage
import de.frelina.vorrat.ui.components.UiMessages
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Eintrag der gruppierten Liste: berechnet (unter Mindestbestand) oder manuell hinzugefügt. */
sealed interface ShoppingPayload {
    val name: String
    val productId: String?

    data class Short(val shortage: Shortage) : ShoppingPayload {
        override val name: String get() = shortage.product.name
        override val productId: String get() = shortage.product.id
    }

    data class Item(val entry: ShoppingEntry) : ShoppingPayload {
        override val name: String get() = entry.item.name
        override val productId: String? get() = entry.item.productId ?: entry.product?.id
    }
}

data class ShoppingUiState(
    val loading: Boolean = true,
    val list: ShoppingList = ShoppingList(emptyList(), emptyList()),
    /** Nach Abteilungen gruppieren (Einstellung dieses Geräts). */
    val grouped: Boolean = true,
    /** Abteilungen in der gespeicherten Reihenfolge (Standard-Abteilungen, solange noch keine vorliegen). */
    val departments: List<DepartmentEntity> = emptyList(),
    /** Einheiten-ID → Symbol (Packungsgröße der Produkte). */
    val units: Map<String, String> = emptyMap(),
    /** Gemerkte Zuordnungen "Artikel → Abteilung" (Schlüssel wie in DepartmentResolver). */
    val assignments: Map<String, String> = emptyMap(),
    /** Gelernte Zuordnungen Kategorie → Zutatengruppe (für die Abteilung der Einträge). */
    val rules: Map<String, String> = emptyMap(),
    /** Flache Liste aus Überschriften und Einträgen. */
    val rows: List<BoardRow<ShoppingPayload>> = emptyList(),
    /** Artikel im Einkauf (nach rechts gewischt, abgehakt im Einkaufsmodus oder gescannt). */
    val inPurchase: Int = 0,
)

/** Einkaufsliste ohne die Einträge, die schon im Einkauf liegen (erscheinen nach dem Übernehmen nicht mehr). */
internal fun withoutPurchased(list: ShoppingList, drafts: List<PurchaseDraft>): ShoppingList = ShoppingList(
    shortages = list.shortages.filter { PurchaseLogic.forShoppingEntry(drafts, ShopMode.shortageKey(it.product.id), it.product.id).isEmpty() },
    items = list.items.filter {
        PurchaseLogic.forShoppingEntry(drafts, ShopMode.itemKey(it.item.id), it.item.productId ?: it.product?.id).isEmpty()
    },
)

/** Im Hinzufügen-Dialog gewählter Treffer (eigenes Produkt oder Open Food Facts). */
sealed interface AddPick {
    data class Local(val product: ProductEntity) : AddPick
    data class Remote(val product: LookedUpProduct) : AddPick
}

/** Suche bei Open Food Facts – nur auf Knopfdruck (OFF erlaubt höchstens 10 Suchen pro Minute). */
sealed interface OnlineSearch {
    data object Idle : OnlineSearch
    data object Loading : OnlineSearch
    data class Done(val hits: List<LookedUpProduct>) : OnlineSearch
    data class Failed(val kind: LookupErrorKind) : OnlineSearch
}

data class AddSearchState(
    /** Vorschläge aus den eigenen Produkten (offline, beim Tippen). */
    val local: List<ProductEntity> = emptyList(),
    val online: OnlineSearch = OnlineSearch.Idle,
    /** Eingabe lang genug für die Online-Suche. */
    val canSearchOnline: Boolean = false,
)

/** Einträge der Einkaufsliste für die Gruppierung nach Abteilungen (Liste und Einkaufsmodus). */
internal fun shoppingInputs(list: ShoppingList): List<BoardInput<ShoppingPayload>> =
    list.shortages.map { s ->
        BoardInput<ShoppingPayload>(
            key = "s-" + s.product.id,
            name = s.product.name,
            productId = s.product.id,
            category = s.product.category,
            manualGroup = s.product.ingredientGroup,
            payload = ShoppingPayload.Short(s),
            categoryTags = s.product.categoryTags,
        )
    } + list.items.map { e ->
        val payload = ShoppingPayload.Item(e)
        BoardInput<ShoppingPayload>(
            key = "i-" + e.item.id,
            name = e.item.name,
            productId = payload.productId,
            category = e.product?.category,
            manualGroup = e.product?.ingredientGroup,
            payload = payload,
            categoryTags = e.product?.categoryTags,
        )
    }

@HiltViewModel
class ShoppingViewModel @Inject constructor(
    private val repository: ShoppingRepository,
    private val departmentRepository: DepartmentRepository,
    private val settings: SettingsRepository,
    private val messages: UiMessages,
    private val search: ProductSearchRepository,
    private val productRepository: ProductRepository,
    private val draftFactory: ShopDraftFactory,
    private val store: PurchaseDraftStore,
    catalogRepository: CatalogRepository,
    categoryRules: de.frelina.vorrat.data.repo.CategoryRuleStore,
) : ViewModel() {

    private val addQuery = MutableStateFlow("")
    private val online = MutableStateFlow<OnlineSearch>(OnlineSearch.Idle)
    private var onlineJob: Job? = null

    val addSearch: StateFlow<AddSearchState> = combine(addQuery, search.observeProducts(), online) { q, products, o ->
        AddSearchState(
            local = ProductSuggest.suggest(q, products),
            online = o,
            canSearchOnline = OpenFoodFactsSource.searchQuery(q) != null,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddSearchState())

    /** Eingabe im Namensfeld; ein geänderter Begriff verwirft alte Online-Treffer. */
    fun setAddQuery(query: String) {
        if (query.trim() != addQuery.value.trim()) {
            onlineJob?.cancel()
            online.value = OnlineSearch.Idle
        }
        addQuery.value = query
    }

    fun searchOnline() {
        val query = addQuery.value
        if (OpenFoodFactsSource.searchQuery(query) == null) return
        onlineJob?.cancel()
        online.value = OnlineSearch.Loading
        onlineJob = viewModelScope.launch {
            online.value = when (val result = search.searchOnline(query)) {
                is SearchResult.Hits -> OnlineSearch.Done(result.products)
                is SearchResult.Failed -> OnlineSearch.Failed(result.kind)
            }
        }
    }

    fun resetAddSearch() {
        onlineJob?.cancel()
        online.value = OnlineSearch.Idle
        addQuery.value = ""
    }

    val state: StateFlow<ShoppingUiState> = combine(
        combine(repository.observe(), store.drafts, categoryRules.rules) { all, drafts, rules ->
            Triple(withoutPurchased(all, drafts), drafts.size, rules)
        },
        departmentRepository.observeDepartments(),
        departmentRepository.observeAssignments(),
        settings.groupShoppingByDepartment,
        catalogRepository.observeUnits(),
    ) { (list, inPurchase, rules), stored, assignments, grouped, units ->
        val departments = stored.ifEmpty { DepartmentDefaults.entities() }
        ShoppingUiState(
            inPurchase = inPurchase,
            loading = false,
            list = list,
            grouped = grouped,
            departments = departments,
            units = units.associate { it.id to it.symbol },
            assignments = assignments,
            rows = if (grouped) ShoppingBoard.build(departments, assignments, shoppingInputs(list), rules) else emptyList(),
            rules = rules,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShoppingUiState())

    /** Neuer Artikel aus dem Hinzufügen-Dialog (Name passt zu Produkt → verknüpft; steht schon drauf → Menge erhöht). */
    fun add(name: String, quantity: Int = 1, packageSize: java.math.BigDecimal? = null, unitSymbol: String? = null) =
        viewModelScope.launch { repository.addText(name, quantity, packageSize, unitSymbol) }

    /** Gewählten Suchtreffer hinzufügen (OFF-Treffer werden samt Bild als Produkt angelegt). */
    fun addPicked(pick: AddPick, quantity: Int, packageSize: java.math.BigDecimal?, unitSymbol: String?) =
        viewModelScope.launch {
            when (pick) {
                is AddPick.Local -> repository.addProduct(pick.product, quantity, packageSize, unitSymbol)
                is AddPick.Remote -> {
                    val image = pick.product.imageUrl?.let { search.downloadImage(it) }
                    repository.addLookedUp(pick.product, image, quantity, packageSize, unitSymbol)
                }
            }
        }

    /**
     * Alles aus dem Bearbeiten-Sheet speichern. Ein neu gewählter Treffer ([pick]) bestimmt das Produkt (OFF-Treffer
     * werden samt Bild als Produkt angelegt); [departmentId] ist die gewählte Abteilung (null = unverändert) und wird
     * wie beim Ziehen als Zuordnung des Artikels gemerkt.
     */
    fun saveEntry(id: String, update: ShoppingItemUpdate, pick: AddPick?, departmentId: String?) =
        viewModelScope.launch {
            val productId = when (pick) {
                null -> update.productId
                is AddPick.Local -> pick.product.id
                is AddPick.Remote -> repository.ensureProduct(pick.product, pick.product.imageUrl?.let { search.downloadImage(it) })?.id
            }
            repository.updateDetails(id, update.copy(productId = productId))
            val name = update.name.trim()
            if (departmentId != null && name.isNotEmpty()) {
                DepartmentResolver.assignmentKey(productId, name)?.let { departmentRepository.assign(it, departmentId) }
            }
        }

    /** Eintrag aus dem Bearbeiten-Sheet entfernen (mit Rückgängig wie beim Abhaken). */
    fun delete(id: String) = check(id)

    fun setQuantity(id: String, quantity: Int) = viewModelScope.launch {
        if (quantity >= 1) repository.setQuantity(id, quantity)
    }

    /** Abhaken: Eintrag entfernen, mit Rückgängig. */
    fun check(id: String) = viewModelScope.launch {
        val removed = repository.remove(id) ?: return@launch
        messages.show(
            UiMessage(
                text = R.string.shopping_checked,
                args = listOf(removed.name),
                actionLabel = R.string.action_undo,
                onAction = { repository.restore(removed) },
            ),
        )
    }

    /**
     * Nach rechts gewischt ("Gekauft"): Artikel in den Einkauf legen. Er verschwindet aus der Liste, lässt sich im
     * Einkauf ergänzen (Barcode, Ablaufdatum, Ort) und wird von dort gesammelt in den Bestand übernommen.
     */
    fun toPurchase(key: String, payload: ShoppingPayload) = viewModelScope.launch {
        val added = store.addChecked(draftFactory.forPayload(key, payload))
        messages.show(
            UiMessage(
                text = R.string.shopping_moved_to_purchase,
                args = listOf(payload.name),
                actionLabel = R.string.action_undo,
                onAction = {
                    if (added) PurchaseLogic.forShoppingEntry(store.all(), key, null).forEach { store.remove(it.id) }
                },
            ),
        )
    }

    fun setGrouped(on: Boolean) = viewModelScope.launch { settings.setGroupShoppingByDepartment(on) }

    /** Artikel in eine Abteilung legen (Drag & Drop oder Auswahldialog); gilt künftig auch für diesen Artikel. */
    fun moveToDepartment(payload: ShoppingPayload, departmentId: String) = viewModelScope.launch {
        val key = DepartmentResolver.assignmentKey(payload.productId, payload.name) ?: return@launch
        departmentRepository.assign(key, departmentId)
        val name = state.value.departments.firstOrNull { it.id == departmentId }?.name
            ?: DepartmentDefaults.nameOf(departmentId).orEmpty()
        messages.show(UiMessage(R.string.shopping_department_assigned, listOf(payload.name, name)))
    }

    /** Mindestbestand eines Produkts ändern (null = entfernen); die Liste folgt über die Flows. */
    fun setMinStock(productId: String, minStock: Int?) = viewModelScope.launch {
        productRepository.setMinStock(productId, minStock)
    }

    /** Reihenfolge der sichtbaren Abteilungen speichern (gilt im ganzen Haushalt); leere behalten ihren Platz. */
    fun saveDepartmentOrder(visibleOrder: List<String>) = viewModelScope.launch {
        val all = departmentRepository.getAll().map { it.id }
        if (all.isEmpty()) return@launch
        departmentRepository.saveOrder(ShoppingBoard.mergeOrder(all, visibleOrder))
    }
}
