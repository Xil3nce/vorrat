package de.frelina.vorrat.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.frelina.vorrat.R
import de.frelina.vorrat.data.purchase.PurchaseDraftStore
import de.frelina.vorrat.data.purchase.PurchaseLogic
import de.frelina.vorrat.data.repo.CatalogRepository
import de.frelina.vorrat.data.repo.CategoryRuleStore
import de.frelina.vorrat.data.repo.DepartmentRepository
import de.frelina.vorrat.data.repo.ShoppingRepository
import de.frelina.vorrat.domain.BoardRow
import de.frelina.vorrat.domain.DepartmentDefaults
import de.frelina.vorrat.domain.ShopMode
import de.frelina.vorrat.domain.ShoppingBoard
import de.frelina.vorrat.ui.components.MessageTone
import de.frelina.vorrat.ui.components.UiMessage
import de.frelina.vorrat.ui.components.UiMessages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShopModeUiState(
    val loading: Boolean = true,
    /** Offene Einträge mit Abteilungs-Überschriften, in der Reihenfolge der Abteilungen. */
    val open: List<BoardRow<ShoppingPayload>> = emptyList(),
    /** Abgehakte Einträge ("Im Wagen"). */
    val checked: List<BoardRow<ShoppingPayload>> = emptyList(),
    /** Abteilungs-ID → Name. */
    val departmentNames: Map<String, String> = emptyMap(),
    /** Einheiten-ID → Symbol (Packungsgröße der Produkte). */
    val units: Map<String, String> = emptyMap(),
    /** Artikel im Einkauf insgesamt (abgehakt und gescannt). */
    val cartCount: Int = 0,
) {
    val total: Int get() = open.count { !it.isHeader } + checked.size
}

/** Einkaufsmodus: Einkaufsliste im Laden abhaken; Abgehaktes landet im Einkauf ("+ Bestand"). */
@HiltViewModel
class ShopModeViewModel @Inject constructor(
    repository: ShoppingRepository,
    departmentRepository: DepartmentRepository,
    private val store: PurchaseDraftStore,
    private val draftFactory: ShopDraftFactory,
    catalogRepository: CatalogRepository,
    private val messages: UiMessages,
    categoryRules: CategoryRuleStore,
) : ViewModel() {

    val state: StateFlow<ShopModeUiState> = combine(
        repository.observe(),
        departmentRepository.observeDepartments(),
        departmentRepository.observeAssignments(),
        catalogRepository.observeUnits(),
        store.drafts.combine(categoryRules.rules) { drafts, rules -> drafts to rules },
    ) { list, stored, assignments, units, (drafts, rules) ->
        val departments = stored.ifEmpty { DepartmentDefaults.entities() }
        val rows = ShoppingBoard.build(departments, assignments, shoppingInputs(list), rules)
        val split = ShopMode.split(rows) { row ->
            PurchaseLogic.forShoppingEntry(drafts, row.key, row.payload?.productId).isNotEmpty()
        }
        ShopModeUiState(
            loading = false,
            open = split.open,
            checked = split.checked,
            departmentNames = departments.associate { it.id to it.name },
            units = units.associate { it.id to it.symbol },
            cartCount = drafts.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShopModeUiState())

    /** Abhaken: Artikel in den Einkauf legen. */
    fun check(row: BoardRow<ShoppingPayload>) = viewModelScope.launch {
        val payload = row.payload ?: return@launch
        store.addChecked(draftFactory.forPayload(row.key, payload))
    }

    /** Haken entfernen: Artikel wieder aus dem Einkauf nehmen (mit Rückgängig). */
    fun uncheck(row: BoardRow<ShoppingPayload>) = viewModelScope.launch {
        val payload = row.payload ?: return@launch
        val all = store.all()
        val mine = PurchaseLogic.forShoppingEntry(all, row.key, payload.productId)
        if (mine.isEmpty()) return@launch
        val positions = mine.map { draft -> draft to all.indexOf(draft) }
        mine.forEach { store.remove(it.id) }
        messages.show(
            UiMessage(
                text = R.string.shop_mode_unchecked,
                args = listOf(payload.name),
                actionLabel = R.string.action_undo,
                onAction = { positions.forEach { (draft, index) -> store.restore(draft, index) } },
                tone = MessageTone.INFO,
            ),
        )
    }
}
