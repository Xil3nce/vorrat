package de.frelina.vorrat.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.frelina.vorrat.data.db.LookupCacheEntity
import de.frelina.vorrat.data.off.LookedUpProduct
import de.frelina.vorrat.data.off.LookupErrorKind
import de.frelina.vorrat.data.off.LookupResult
import de.frelina.vorrat.data.off.ProductLookupSource
import de.frelina.vorrat.data.off.SearchResult
import de.frelina.vorrat.data.repo.CategoryTagsBackfill
import de.frelina.vorrat.data.settings.SettingsRepository
import de.frelina.vorrat.data.sync.RemoteCollection
import de.frelina.vorrat.domain.CategoryTagsBackfillLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class CategoryTagsBackfillTest : DbTestBase() {

    private class FakeSource : ProductLookupSource {
        val results = mutableMapOf<String, LookupResult>()
        val calls = mutableListOf<String>()
        override suspend fun lookup(barcode: String): LookupResult {
            calls += barcode
            return results[barcode] ?: LookupResult.NotFound
        }
        override suspend fun search(query: String): SearchResult = SearchResult.Hits(emptyList())
        override suspend fun downloadImage(url: String): ByteArray? = null
    }

    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsRepository
    private val source = FakeSource()
    private lateinit var backfill: CategoryTagsBackfill

    @Before
    fun setUpBackfill() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(context.cacheDir, "bf-${UUID.randomUUID()}.preferences_pb")
        settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { file })
        backfill = CategoryTagsBackfill(db.productDao(), db.lookupCacheDao(), source, writer, settings)
        backfill.throttleMs = 0
    }

    @After
    fun tearDownBackfill() = scope.cancel()

    private fun found(barcode: String, tags: String?) = LookupResult.Found(
        LookedUpProduct(barcode, "X", null, tags?.substringAfterLast(','), null, null, null, categoryTags = tags),
    )

    private fun productSets() = remote.calls.filterIsInstance<FakeRemoteStore.Call.Set>()
        .filter { it.collection == RemoteCollection.PRODUCTS }

    @Test fun `ergaenzt Tags und synchronisiert, ohne Verlauf`() = runBlocking {
        val id = product(name = "Penne", barcode = "111", category = "en:pastas", imagePath = "bild.jpg")
        source.results["111"] = found("111", "en:foods,en:pastas")
        assertEquals(CategoryTagsBackfill.Outcome.DONE, backfill.run())
        val p = db.productDao().getById(id)!!
        assertEquals("en:foods,en:pastas", p.categoryTags)
        assertEquals("Penne", p.name)
        assertEquals("bild.jpg", p.imagePath)
        assertEquals(2L, p.updatedAt)
        val set = productSets().single()
        assertEquals("en:foods,en:pastas", set.data["categoryTags"])
        assertEquals(0, remote.docs[RemoteCollection.HISTORY]?.size ?: 0)
        assertEquals(0, db.historyDao().getIds().size)
        // Bild wird nicht erneut hochgeladen
        assertEquals(0, remote.calls.filterIsInstance<FakeRemoteStore.Call.Set>().count { it.collection == RemoteCollection.IMAGES })
    }

    @Test fun `leere Kategorie wird aus dem spezifischsten Tag gesetzt`() = runBlocking {
        val id = product(barcode = "111", category = null)
        source.results["111"] = found("111", "en:foods,en:pastas")
        backfill.run()
        assertEquals("en:pastas", db.productDao().getById(id)!!.category)
    }

    @Test fun `geaenderte Kategorie bleibt unberuehrt, nichts wird geschrieben`() = runBlocking {
        val id = product(barcode = "111", category = "Meine Nudeln")
        source.results["111"] = found("111", "en:foods,en:pastas")
        backfill.run()
        val p = db.productDao().getById(id)!!
        assertEquals("Meine Nudeln", p.category)
        assertNull(p.categoryTags)
        assertEquals(0, productSets().size)
    }

    @Test fun `nicht gefunden oder ohne Tags wird nur einmal versucht`() = runBlocking {
        product(name = "A", barcode = "111")
        product(name = "B", barcode = "222")
        source.results["222"] = found("222", null)
        backfill.run()
        backfill.run()
        // Reihenfolge folgt den zufälligen Produkt-IDs – geprüft wird nur "jedes genau einmal".
        assertEquals(listOf("111", "222"), source.calls.sorted())
    }

    @Test fun `Netzwerkfehler fuehrt zu Retry und wird erneut versucht`() = runBlocking {
        val id = product(barcode = "111", category = "en:pastas")
        source.results["111"] = LookupResult.Failed(LookupErrorKind.NO_NETWORK)
        assertEquals(CategoryTagsBackfill.Outcome.RETRY, backfill.run())
        source.results["111"] = found("111", "en:pastas")
        assertEquals(CategoryTagsBackfill.Outcome.DONE, backfill.run())
        assertEquals("en:pastas", db.productDao().getById(id)!!.categoryTags)
    }

    @Test fun `Produkte ohne Barcode oder mit Tags werden uebersprungen`() = runBlocking {
        product(name = "A", barcode = null)
        val id = product(name = "B", barcode = "222", category = "en:pastas")
        db.productDao().update(db.productDao().getById(id)!!.copy(categoryTags = "en:pastas"))
        backfill.run()
        assertEquals(emptyList<String>(), source.calls)
    }

    @Test fun `Cache-Zeile mit Tags spart die Abfrage, Cache ohne Tags wird ergaenzt`() = runBlocking {
        val a = product(name = "A", barcode = "111", category = "en:pastas")
        db.lookupCacheDao().upsert(LookupCacheEntity("111", true, "A", null, "en:pastas", null, null, null, 1L, categoryTags = "en:foods,en:pastas"))
        val b = product(name = "B", barcode = "222", category = "en:rices")
        db.lookupCacheDao().upsert(LookupCacheEntity("222", true, "B", null, "en:rices", null, null, null, 1L))
        source.results["222"] = found("222", "en:foods,en:rices")
        backfill.run()
        assertEquals(listOf("222"), source.calls)
        assertEquals("en:foods,en:pastas", db.productDao().getById(a)!!.categoryTags)
        assertEquals("en:foods,en:rices", db.productDao().getById(b)!!.categoryTags)
        assertEquals("en:foods,en:rices", db.lookupCacheDao().get("222")!!.categoryTags)
    }

    @Test fun `schon vorhandene Tags werden nicht ueberschrieben (anderes Handy war schneller)`() {
        val p = de.frelina.vorrat.data.db.ProductEntity(
            barcode = "1", name = "N", brand = null, category = "en:pastas", packageSize = null, unitId = null,
            imagePath = null, source = de.frelina.vorrat.data.db.ProductSource.MANUAL, createdAt = 1, updatedAt = 2,
            categoryTags = "en:pastas",
        )
        assertNull(CategoryTagsBackfillLogic.apply(p, "en:foods,en:pastas"))
        assertEquals("en:foods,en:pastas", CategoryTagsBackfillLogic.apply(p.copy(categoryTags = null), "en:foods,en:pastas")!!.categoryTags)
    }

    @Test fun `Limit pro Lauf fuehrt zu Retry mit Rest`() = runBlocking {
        product(name = "A", barcode = "111")
        product(name = "B", barcode = "222")
        assertEquals(CategoryTagsBackfill.Outcome.RETRY, backfill.run(maxLookups = 1))
        assertEquals(CategoryTagsBackfill.Outcome.DONE, backfill.run(maxLookups = 1))
    }
}
