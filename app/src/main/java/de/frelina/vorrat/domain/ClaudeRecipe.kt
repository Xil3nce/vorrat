package de.frelina.vorrat.domain

import kotlinx.serialization.Serializable

/**
 * Antwort von Claude beim Auslesen von Rezeptfotos (JSON nach dem Schema in `ClaudeRecipeReader`).
 * Zahlen 0 bedeuten "steht nicht im Rezept"; [found] = false, wenn auf den Fotos gar kein Rezept zu sehen ist.
 */
@Serializable
data class ClaudeRecipe(
    val found: Boolean = true,
    val title: String = "",
    val servings: Int = 0,
    val minutes: Int = 0,
    val vegetarian: Boolean = false,
    val ingredients: List<ClaudeIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
)

@Serializable
data class ClaudeIngredient(
    val name: String = "",
    val amount: String = "",
    val optional: Boolean = false,
)

object ClaudeRecipeMapper {

    private const val MAX_TITLE = 100
    private const val MAX_NAME = 80
    private const val MAX_AMOUNT = 40
    private const val MAX_INGREDIENTS = 60
    private const val MAX_STEPS = 60
    private const val MAX_STEP_CHARS = 2000

    /** Macht aus der Antwort ein Rezept für den Editor (Längen begrenzt, Gruppen wie beim Foto-Import vorgeschlagen). */
    fun toRecipe(answer: ClaudeRecipe): Recipe = Recipe(
        id = "",
        title = answer.title.trim().take(MAX_TITLE),
        minutes = answer.minutes.takeIf { it in 1..9999 },
        servings = answer.servings.takeIf { it in 1..999 },
        vegetarian = answer.vegetarian,
        ingredients = answer.ingredients
            .mapNotNull { i ->
                val name = i.name.trim().take(MAX_NAME)
                if (name.isEmpty()) {
                    null
                } else {
                    RecipeIngredient(
                        name = name,
                        amount = i.amount.trim().take(MAX_AMOUNT).ifEmpty { null },
                        group = IngredientMatcher.matchName(name),
                        optional = i.optional,
                    )
                }
            }
            .take(MAX_INGREDIENTS),
        steps = answer.steps.map { it.trim().take(MAX_STEP_CHARS) }.filter { it.isNotEmpty() }.take(MAX_STEPS),
    )

    /** Nichts Brauchbares erkannt. */
    fun isEmpty(recipe: Recipe): Boolean = recipe.title.isBlank() && recipe.ingredients.isEmpty() && recipe.steps.isEmpty()
}
