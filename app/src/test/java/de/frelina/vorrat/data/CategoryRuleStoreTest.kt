package de.frelina.vorrat.data

import de.frelina.vorrat.data.db.CategoryRuleEntity
import de.frelina.vorrat.data.repo.CategoryRuleStore
import de.frelina.vorrat.data.sync.RemoteChange
import de.frelina.vorrat.data.sync.RemoteCollection
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.SyncApplier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Gelernte Zuordnungen Kategorie → Gruppe: Löschen, Sync-Übernahme, Upload beim Anlegen. */
@RunWith(RobolectricTestRunner::class)
class CategoryRuleStoreTest : DbTestBase() {

    private val store by lazy { CategoryRuleStore(db.categoryRuleDao(), writer) }

    private fun deletes() = remote.calls.filterIsInstance<FakeRemoteStore.Call.Delete>()
        .filter { it.collection == RemoteCollection.CATEGORY_RULES }

    private fun seed(key: String, groupId: String) = runBlocking {
        db.categoryRuleDao().upsert(CategoryRuleEntity(key, groupId, 1L))
    }

    @Test fun `delete loescht lokal und in Firestore`() = runBlocking {
        seed("en:cheeses", "feta")
        assertEquals(mapOf("en:cheeses" to "feta"), store.rules.first())
        store.delete("en:cheeses")
        assertTrue(store.all().isEmpty())
        assertEquals(listOf(RemoteMapper.aliasDocId("en:cheeses")), deletes().map { it.id })
    }

    @Test fun `Remote-Upsert und Entfernen landen im Flow`() = runBlocking {
        val applier = SyncApplier(db)
        val docId = RemoteMapper.aliasDocId("en:cheeses")
        val data = mapOf<String, Any?>("key" to "en:cheeses", "groupId" to "feta", "updatedAt" to 7L)
        applier.apply(RemoteCollection.CATEGORY_RULES, listOf(RemoteChange.Upsert(docId, data)))
        assertEquals(mapOf("en:cheeses" to "feta"), store.rules.first())
        applier.apply(RemoteCollection.CATEGORY_RULES, listOf(RemoteChange.Removed(docId)))
        assertTrue(store.rules.first().isEmpty())
    }

    @Test fun `Haushalt anlegen laedt die Regeln hoch`() = runBlocking {
        householdStore.clear()
        seed("en:cheeses", "feta")
        assertTrue(remote.calls.isEmpty())
        val repo = de.frelina.vorrat.data.household.HouseholdRepository(remote, householdStore, db, writer)
        assertEquals(de.frelina.vorrat.data.household.HouseholdResult.Success, repo.create())
        val ids = remote.docs[RemoteCollection.CATEGORY_RULES]!!.keys.toSet()
        assertEquals(setOf(RemoteMapper.aliasDocId("en:cheeses")), ids)
        SyncApplier(db).apply(RemoteCollection.CATEGORY_RULES, emptyList(), fullIds = ids)
        assertEquals(mapOf("en:cheeses" to "feta"), store.all())
    }
}
