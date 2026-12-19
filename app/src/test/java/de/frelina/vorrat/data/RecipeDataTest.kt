package de.frelina.vorrat.data

import de.frelina.vorrat.data.db.ProductEntity
import de.frelina.vorrat.data.db.ProductSource
import de.frelina.vorrat.data.db.RecipeEntity
import de.frelina.vorrat.data.repo.BuiltinRecipeSource
import de.frelina.vorrat.data.repo.RecipeRepository
import de.frelina.vorrat.data.repo.ShoppingRepository
import de.frelina.vorrat.data.sync.RemoteChange
import de.frelina.vorrat.data.sync.RemoteCollection
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.SyncApplier
import de.frelina.vorrat.domain.Recipe
import de.frelina.vorrat.domain.RecipeIngredient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecipeDataTest : DbTestBase() {

    private val builtinRecipe = Recipe(
        id = "builtin:test", title = "Eingebaut", minutes = 10, servings = 2,
        ingredients = listOf(RecipeIngredient("Nudeln", "200 g", "pasta", false)),
        steps = listOf("Kochen"),
    )
    private val repo get() = RecipeRepository(db.recipeDao(), writer, images, BuiltinRecipeSource { listOf(builtinRecipe) })

    private fun own(title: String = "Mein Rezept") = Recipe(
        id = "", title = title, minutes = 20, servings = 4,
        ingredients = listOf(RecipeIngredient("Sahne", "1 Becher", "cream", false), RecipeIngredient("Salz", null, null, true)),
        steps = listOf("Eins", "Zwei"), vegetarian = true,
    )

    @Test fun `Eigenes Rezept wird gespeichert, synchronisiert und wieder geladen`() = runBlocking {
        val id = repo.save(own())
        assertEquals(36, id.length)
        val loaded = repo.get(id)!!
        assertEquals("Mein Rezept", loaded.title)
        assertEquals(listOf("Eins", "Zwei"), loaded.steps)
        assertEquals("cream", loaded.ingredients.first().group)
        assertTrue(loaded.vegetarian)
        assertEquals("Mein Rezept", remote.doc(RemoteCollection.RECIPES, id)!!["title"])
        assertEquals(listOf("Mein Rezept", "Eingebaut"), repo.observeAll().first().map { it.title })
    }

    @Test fun `Aendern behaelt die ID, Kopie eines eingebauten Rezepts bekommt eine neue`() = runBlocking {
        val id = repo.save(own())
        val again = repo.save(repo.get(id)!!.copy(title = "Neu"))
        assertEquals(id, again)
        assertEquals("Neu", db.recipeDao().getById(id)!!.title)
        assertEquals(1, db.recipeDao().getAll().size)

        val copyId = repo.save(builtinRecipe)
        assertNotEquals("builtin:test", copyId)
        assertEquals(2, db.recipeDao().getAll().size)
    }

    @Test fun `Loeschen entfernt lokal und in Firestore, eingebaute bleiben`() = runBlocking {
        val id = repo.save(own())
        repo.delete(id)
        repo.delete("builtin:test")
        assertNull(db.recipeDao().getById(id))
        assertNull(remote.doc(RemoteCollection.RECIPES, id))
        assertNotNull(repo.get("builtin:test"))
    }

    @Test fun `Rezeptfoto wird mitsynchronisiert, ersetzt und beim Loeschen entfernt`() = runBlocking {
        val first = images.saveBytes(byteArrayOf(1, 2, 3))
        val id = repo.save(own().copy(imagePath = first))
        assertEquals(first, repo.get(id)!!.imagePath)
        assertEquals(first, remote.doc(RemoteCollection.RECIPES, id)!!["imagePath"])
        assertEquals(listOf(first), db.recipeDao().getAllImagePaths())

        val second = images.saveBytes(byteArrayOf(4, 5, 6))
        repo.save(repo.get(id)!!.copy(imagePath = second))
        assertNull(images.fileOrNull(first))
        assertNotNull(images.fileOrNull(second))

        repo.delete(id)
        assertNull(images.fileOrNull(second))
        assertTrue(db.recipeDao().getAllImagePaths().isEmpty())
    }

    @Test fun `RemoteMapper uebernimmt nur sichere Bildnamen am Rezept`() {
        val base = mapOf<String, Any?>("title" to "X", "ingredients" to "[]")
        assertEquals("abc.jpg", RemoteMapper.recipe("r", base + ("imagePath" to "abc.jpg"))!!.imagePath)
        assertNull(RemoteMapper.recipe("r", base + ("imagePath" to "../boese.jpg"))!!.imagePath)
    }

    @Test fun `SyncApplier uebernimmt Rezepte und loescht sie`() = runBlocking {
        val applier = SyncApplier(db)
        val entity = RecipeEntity(
            id = "r1", title = "Suppe", minutes = 30, servings = 2, ingredients = "[]", steps = "A\nB",
            vegetarian = true, createdAt = 1, updatedAt = 2,
        )
        applier.apply(RemoteCollection.RECIPES, listOf(RemoteChange.Upsert("r1", RemoteMapper.toMap(entity))))
        assertEquals(entity, db.recipeDao().getById("r1"))
        // Echo ist idempotent
        applier.apply(RemoteCollection.RECIPES, listOf(RemoteChange.Upsert("r1", RemoteMapper.toMap(entity))))
        assertEquals(1, db.recipeDao().getAll().size)
        applier.apply(RemoteCollection.RECIPES, listOf(RemoteChange.Removed("r1")))
        assertTrue(db.recipeDao().getAll().isEmpty())
    }

    @Test fun `RemoteMapper lehnt ungueltige Rezepte ab`() {
        assertNull(RemoteMapper.recipe("x", mapOf("title" to "  ", "ingredients" to "[]")))
        assertNull(RemoteMapper.recipe("x", mapOf("title" to "A")))
        val ok = RemoteMapper.recipe("x", mapOf("title" to "A", "ingredients" to "[]", "minutes" to 0L, "servings" to 4L))!!
        assertNull(ok.minutes)
        assertEquals(4, ok.servings)
    }

    @Test fun `Zutatengruppe am Produkt wird synchronisiert und validiert`() {
        val p = ProductEntity(
            id = "p", barcode = null, name = "X", brand = null, category = null, packageSize = null, unitId = null,
            imagePath = null, source = ProductSource.MANUAL, createdAt = 1, updatedAt = 2, ingredientGroup = "cream",
        )
        assertEquals("cream", RemoteMapper.product("p", RemoteMapper.toMap(p))!!.ingredientGroup)
        val bad = RemoteMapper.toMap(p) + ("ingredientGroup" to "Böse; DROP")
        assertNull(RemoteMapper.product("p", bad)!!.ingredientGroup)
    }

    @Test fun `OFF-Kategorie-Tags am Produkt werden synchronisiert, alte Dokumente ohne Feld laden`() {
        val p = ProductEntity(
            id = "p", barcode = null, name = "X", brand = null, category = "en:pastas", packageSize = null, unitId = null,
            imagePath = null, source = ProductSource.MANUAL, createdAt = 1, updatedAt = 2,
            categoryTags = "en:plant-based-foods,en:pastas",
        )
        assertEquals("en:plant-based-foods,en:pastas", RemoteMapper.product("p", RemoteMapper.toMap(p))!!.categoryTags)
        assertNull(RemoteMapper.product("p", RemoteMapper.toMap(p) - "categoryTags")!!.categoryTags)
        val junk = RemoteMapper.toMap(p) + ("categoryTags" to "de:nudeln, en:pastas ,; DROP")
        assertEquals("en:pastas", RemoteMapper.product("p", junk)!!.categoryTags)
    }

    @Test fun `Gelernte Regel wird gemappt und validiert`() {
        val rule = de.frelina.vorrat.data.db.CategoryRuleEntity("en:cheeses", "cream_cheese", 5)
        val docId = RemoteMapper.aliasDocId(rule.key)
        assertEquals(rule, RemoteMapper.categoryRule(docId, RemoteMapper.toMap(rule)))
        // ohne Feld "key": Schluessel aus der Dokument-ID
        assertEquals("en:cheeses", RemoteMapper.categoryRule(docId, mapOf("groupId" to "cream_cheese"))!!.key)
        assertNull(RemoteMapper.categoryRule(docId, mapOf("key" to "x", "groupId" to "Boese; DROP")))
        assertNull(RemoteMapper.categoryRule(docId, mapOf("key" to "x")))
        assertNull(RemoteMapper.categoryRule("..", mapOf("key" to "..", "groupId" to "cheese")))
    }

    @Test fun `Fehlendes auf die Einkaufsliste ohne Duplikate`() = runBlocking {
        val shopping = ShoppingRepository(db.shoppingDao(), db.productDao(), db.stockEntryDao(), db.unitDao(), writer, images, aliases)
        assertEquals(2, shopping.addMissing(listOf("Eier", "Mehl", " ")))
        assertEquals(1, shopping.addMissing(listOf("eier", "Butter", "Mehl")))
        assertEquals(3, db.shoppingDao().getAll().size)
    }
}
