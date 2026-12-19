package de.frelina.vorrat.ui.recipes

import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import de.frelina.vorrat.R
import de.frelina.vorrat.data.repo.MealPlanRepository
import de.frelina.vorrat.data.repo.PlannedItem
import de.frelina.vorrat.data.repo.RecipeRepository
import de.frelina.vorrat.data.repo.ShoppingRepository
import de.frelina.vorrat.data.repo.StockRepository
import de.frelina.vorrat.domain.RecipeMatch
import de.frelina.vorrat.domain.RecipeMatcher
import de.frelina.vorrat.data.repo.CategoryRuleStore
import de.frelina.vorrat.ui.components.MessageTone
import de.frelina.vorrat.ui.components.UiMessage
import de.frelina.vorrat.ui.components.UiMessages
import de.frelina.vorrat.ui.navigation.RecipeDetailRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class RecipeDetailUiState(
    val loading: Boolean = true,
    /** null nach dem Laden = Rezept nicht (mehr) vorhanden. */
    val match: RecipeMatch? = null,
    val today: LocalDate = LocalDate.now(),
)

@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val recipes: RecipeRepository,
    private val shopping: ShoppingRepository,
    private val mealPlan: MealPlanRepository,
    private val stockRepository: StockRepository,
    private val messages: UiMessages,
    private val trash: de.frelina.vorrat.data.repo.TrashRepository,
    categoryRules: CategoryRuleStore,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<RecipeDetailRoute>()
    val recipeId: String = route.id

    /** Vom Wochenplan vorgegebene Personenzahl (null = wie im Rezept). */
    val initialPersons: Int? = route.persons

    val state: StateFlow<RecipeDetailUiState> = combine(recipes.observe(recipeId), categoryRules.observePantry(stockRepository.observeItems())) { recipe, pantry ->
        val today = LocalDate.now()
        RecipeDetailUiState(
            loading = false,
            match = recipe?.let { RecipeMatcher.evaluate(it, pantry, today) },
            today = today,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeDetailUiState())

    /** Ausgewählte fehlende Zutaten (Menge und Rezept werden getrennt gespeichert) auf die Einkaufsliste – ohne Duplikate gleichen Namens. */
    fun addMissingToShopping(lines: List<MissingLine>) = viewModelScope.launch {
        val added = shopping.addPlanned(lines.map { PlannedItem(it.name, it.amount, listOf(it.recipe)) })
        messages.show(
            if (added > 0) UiMessage(R.string.recipe_missing_added) else UiMessage(R.string.recipe_missing_none_added, tone = MessageTone.INFO),
        )
    }

    /** "Gekocht": je Eintrag die Anzahl entnehmen (Verlauf wie beim normalen Entnehmen). */
    fun cooked(amounts: Map<String, Int>) = viewModelScope.launch {
        var taken = 0
        amounts.forEach { (entryId, count) ->
            if (count > 0) {
                stockRepository.changeQuantity(entryId, -count)
                taken++
            }
        }
        if (taken > 0) messages.show(UiMessage(R.string.recipe_cooked_done))
    }

    /** Rezept für [date] mit [persons] Personen in den Wochenplan setzen. */
    fun addToPlan(date: LocalDate, persons: Int) = viewModelScope.launch {
        val title = state.value.match?.recipe?.title ?: return@launch
        mealPlan.add(date, recipeId, persons)
        messages.show(UiMessage(R.string.mealplan_added, args = listOf(title)))
    }

    /** Löschen → Papierkorb; "Rückgängig" holt das Rezept gleich zurück. */
    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        val deleted = recipes.delete(recipeId)
        onDone()
        if (deleted) {
            messages.show(
                UiMessage(
                    text = R.string.recipe_deleted_trash,
                    actionLabel = R.string.action_undo,
                    onAction = { trash.restore(de.frelina.vorrat.data.trash.TrashKind.RECIPE, recipeId) },
                ),
            )
        }
    }
}
