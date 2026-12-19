package de.frelina.vorrat.data

import de.frelina.vorrat.data.repo.CategoryRuleStore
import de.frelina.vorrat.data.sync.RemoteChange
import de.frelina.vorrat.data.sync.RemoteCollection
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.SyncApplier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Gelernte Zuordnungen Kategorie → Gruppe: Room, Firestore-Schreibpfad, Sync-Übernahme. */
@RunWith(RobolectricTestRunner::class)
class CategoryRuleStoreTest : DbTestBase() {

    private val store by lazy { CategoryRuleStore(db.categoryRuleDao(), writer) }

    private fun sets() = remote.calls.filterIsInstance<FakeRemoteStore.Call.Set>()
        .filter { it.collection == RemoteCollection.CATEGORY_RULES }

    private fun deletes() = remote.calls.filterIsInstance<FakeRemoteStore.Call.Delete>()
        .filter { it.collection == RemoteCollection.CATEGORY_RULES }

    @Test fun `learn speichert lokal und schreibt mit URL-kodierter ID`() = runBlocking {
        store.learn(" en:Cheeses ", "cream_cheese")
        assertEquals(mapOf("en:cheeses" to "cream_cheese"), store.all())
        val set = sets().single()
        assertEquals(RemoteMapper.aliasDocId("en:cheeses"), set.id)
        assertEquals("cream_cheese", set.data["groupId"])
        // gleiche Regel nochmal: kein weiterer Schreibvorgang
        store.learn("en:cheeses", "cream_cheese")
        assertEquals(1, sets().size)
        // andere Gruppe ueberschreibt
        store.learn("en:cheeses", "feta")
        assertEquals(mapOf("en:cheeses" to "feta"), store.rules.first())
    }

    @Test fun `leere Kategorie, null oder unbekannte Gruppe lernen nichts`() = runBlocking {
        store.learn("  ", "feta")
        store.learn(null, "feta")
        store.learn("en:cheeses", null)
        store.learn("en:cheeses", "gibt_es_nicht")
        assertTrue(store.all().isEmpty())
        assertTrue(remote.calls.isEmpty())
    }

    @Test fun `forget loescht nur, wenn die Regel auf die alte Gruppe zeigt`() = runBlocking {
        store.learn("en:cheeses", "feta")
        store.forget("en:cheeses", "cheese")
        assertEquals(mapOf("en:cheeses" to "feta"), store.all())
        assertTrue(deletes().isEmpty())
        store.forget("en:cheeses", "feta")
        assertTrue(store.all().isEmpty())
        assertEquals(listOf(RemoteMapper.aliasDocId("en:cheeses")), deletes().map { it.id })
        // nichts vorhanden: kein weiterer Aufruf
        store.forget("en:cheeses", "feta")
        assertEquals(1, deletes().size)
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
        store.learn("en:cheeses", "feta")
        assertTrue(remote.calls.isEmpty())
        val repo = de.frelina.vorrat.data.household.HouseholdRepository(remote, householdStore, db, writer)
        assertEquals(de.frelina.vorrat.data.household.HouseholdResult.Success, repo.create())
        val ids = remote.docs[RemoteCollection.CATEGORY_RULES]!!.keys.toSet()
        assertEquals(setOf(RemoteMapper.aliasDocId("en:cheeses")), ids)
        SyncApplier(db).apply(RemoteCollection.CATEGORY_RULES, emptyList(), fullIds = ids)
        assertEquals(mapOf("en:cheeses" to "feta"), store.all())
        assertNull(null)
    }
}
