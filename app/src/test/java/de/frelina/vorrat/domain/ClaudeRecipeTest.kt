package de.frelina.vorrat.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeRecipeTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

    @Test
    fun `Antwort von Claude wird zum Rezept`() {
        val answer = json.decodeFromString<ClaudeRecipe>(
            """
            {"found":true,"title":" Pfannkuchen ","servings":4,"minutes":0,"vegetarian":true,
             "ingredients":[{"name":"Mehl","amount":"250 g","optional":false},
                            {"name":"  ","amount":"1","optional":false},
                            {"name":"Zucker","amount":"","optional":true}],
             "steps":["Alles verrühren.","","In der Pfanne ausbacken."]}
            """,
        )
        val r = ClaudeRecipeMapper.toRecipe(answer)
        assertEquals("Pfannkuchen", r.title)
        assertEquals(4, r.servings)
        assertNull(r.minutes)
        assertTrue(r.vegetarian)
        assertEquals(listOf("Mehl", "Zucker"), r.ingredients.map { it.name })
        assertEquals("250 g", r.ingredients[0].amount)
        assertNull(r.ingredients[1].amount)
        assertTrue(r.ingredients[1].optional)
        assertEquals(listOf("Alles verrühren.", "In der Pfanne ausbacken."), r.steps)
        assertFalse(ClaudeRecipeMapper.isEmpty(r))
    }

    @Test
    fun `kein Rezept erkannt`() {
        val answer = json.decodeFromString<ClaudeRecipe>("""{"found":false,"title":"","ingredients":[],"steps":[]}""")
        assertFalse(answer.found)
        assertTrue(ClaudeRecipeMapper.isEmpty(ClaudeRecipeMapper.toRecipe(answer)))
    }

    @Test
    fun `Längen werden begrenzt`() {
        val r = ClaudeRecipeMapper.toRecipe(
            ClaudeRecipe(title = "x".repeat(500), ingredients = List(100) { ClaudeIngredient("Zutat $it") }),
        )
        assertEquals(100, r.title.length)
        assertEquals(60, r.ingredients.size)
    }
}
