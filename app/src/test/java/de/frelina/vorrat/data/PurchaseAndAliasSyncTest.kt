package de.frelina.vorrat.data

import de.frelina.vorrat.data.purchase.PurchaseDraft
import de.frelina.vorrat.data.purchase.PurchaseDraftCodec
import de.frelina.vorrat.data.purchase.PurchaseDraftStore
import de.frelina.vorrat.data.repo.ShoppingAliasStore
import de.frelina.vorrat.data.sync.RemoteChange
import de.frelina.vorrat.data.sync.RemoteCollection
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.SyncApplier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.UUID

/** Einkauf (`purchases`) und gemerkte Listennamen (`shoppingAliases`): Room, Firestore-Schreibpfad, Sync-Übernahme. */
@RunWith(RobolectricTestRunner::class)
class PurchaseAndAliasSyncTest : DbTestBase() {

    private val store by lazy { PurchaseDraftStore(db.purchaseDraftDao(), writer, images) }

    private fun setCalls(c: RemoteCollection) =
        remote.calls.filterIsInstance<FakeRemoteStore.Call.Set>().filter { it.collection == c }

    private fun deleteCalls(c: RemoteCollection) =
        remote.calls.filterIsInstance<FakeRemoteStore.Call.Delete>().filter { it.collection == c }

    @Test fun `Artikel anlegen aendern entfernen erzeugt Set und Delete in purchases`() = runBlocking {
        val added = store.addScanned(PurchaseDraft(barcode = "1", name = "Milch"))
        assertEquals(1, setCalls(RemoteCollection.PURCHASES).size)
        assertEquals(added.id, setCalls(RemoteCollection.PURCHASES).single().id)
        val doc = remote.doc(RemoteCollection.PURCHASES, added.id)!!
        assertEquals("Milch", PurchaseDraftCodec.decode(doc["data"] as String)!!.name)

        store.update(store.get(added.id)!!.copy(name = "H-Milch"))
        assertEquals(2, setCalls(RemoteCollection.PURCHASES).size)
        assertEquals("H-Milch", PurchaseDraftCodec.decode(remote.doc(RemoteCollection.PURCHASES, added.id)!!["data"] as String)!!.name)

        store.remove(added.id)
        assertEquals(listOf(added.id), deleteCalls(RemoteCollection.PURCHASES).map { it.id })
        assertNull(remote.doc(RemoteCollection.PURCHASES, added.id))
        assertTrue(store.all().isEmpty())
    }

    @Test fun `Unveraenderte Artikel werden nicht erneut gesendet`() = runBlocking {
        store.addScanned(PurchaseDraft(barcode = "1", name = "Milch"))
        store.addScanned(PurchaseDraft(barcode = "2", name = "Brot"))
        remote.calls.clear()
        store.update(store.all().first().copy(name = "Milch 2"))
        assertEquals(1, setCalls(RemoteCollection.PURCHASES).size)
    }

    @Test fun `Alias remember erzeugt Set mit URL-kodierter Dokument-ID`() = runBlocking {
        aliases.remember("Milch Sahne", "p1")
        val set = setCalls(RemoteCollection.SHOPPING_ALIASES).single()
        assertEquals("milch+sahne", set.id)
        assertEquals("milch sahne", set.data["key"])
        assertEquals("p1", set.data["productId"])
        assertEquals(mapOf("milch sahne" to "p1"), aliases.all())
    }

    @Test fun `Alias-Schluessel mit Schraegstrich funktioniert und ist umkehrbar`() = runBlocking {
        aliases.remember("Obst/Gemüse", "p2")
        val set = setCalls(RemoteCollection.SHOPPING_ALIASES).single()
        assertFalse('/' in set.id)
        assertEquals("obst/gemüse", RemoteMapper.aliasKeyFromDocId(set.id))
        assertEquals("obst/gemüse", RemoteMapper.aliasKeyFromDocId(RemoteMapper.aliasDocId("obst/gemüse")))
        assertEquals(mapOf("obst/gemüse" to "p2"), aliases.all())
    }

    @Test fun `Remote-Upsert und Entfernen eines Artikels landen im Store-Flow`() = runBlocking {
        val applier = SyncApplier(db)
        val draft = PurchaseDraft(id = "d1", name = "Käse", createdAt = 5)
        val data = mapOf<String, Any?>("data" to PurchaseDraftCodec.encode(draft), "createdAt" to 5L)
        applier.apply(RemoteCollection.PURCHASES, listOf(RemoteChange.Upsert("d1", data)))
        val list = store.drafts.first()
        assertEquals(listOf("Käse"), list.map { it.name })
        assertEquals(5L, list.single().createdAt)

        applier.apply(RemoteCollection.PURCHASES, listOf(RemoteChange.Removed("d1")))
        assertTrue(store.drafts.first().isEmpty())
    }

    @Test fun `Remote-Upsert und Entfernen eines Alias landen im Store-Flow`() = runBlocking {
        val applier = SyncApplier(db)
        val docId = RemoteMapper.aliasDocId("obst/gemüse")
        val data = mapOf<String, Any?>("key" to "obst/gemüse", "productId" to "p9", "updatedAt" to 7L)
        applier.apply(RemoteCollection.SHOPPING_ALIASES, listOf(RemoteChange.Upsert(docId, data)))
        assertEquals(mapOf("obst/gemüse" to "p9"), aliases.aliases.first())

        applier.apply(RemoteCollection.SHOPPING_ALIASES, listOf(RemoteChange.Removed(docId)))
        assertTrue(aliases.aliases.first().isEmpty())
    }

    @Test fun `restore behaelt createdAt und damit die alte Position`() = runBlocking {
        val a = store.addScanned(PurchaseDraft(barcode = "1", name = "A"))
        val b = store.addScanned(PurchaseDraft(barcode = "2", name = "B"))
        store.addScanned(PurchaseDraft(barcode = "3", name = "C"))
        val removed = store.get(b.id)!!
        store.remove(b.id)
        assertEquals(listOf("A", "C"), store.all().map { it.name })
        store.restore(removed, 1)
        assertEquals(listOf("A", "B", "C"), store.drafts.first().map { it.name })
        assertEquals(removed.createdAt, store.get(b.id)!!.createdAt)
        assertNotNull(store.get(a.id))
    }

    @Test fun `Altdaten-Import uebernimmt Datei, laedt hoch und loescht sie`() = runBlocking {
        val purchaseFile = File(context.cacheDir, "drafts-${UUID.randomUUID()}.json")
        purchaseFile.writeText("""[{"id":"o1","name":"Milch"},{"id":"o2","name":"Brot"}]""")
        val aliasFile = File(context.cacheDir, "aliases-${UUID.randomUUID()}.json")
        aliasFile.writeText("""{"milch":"p1"}""")

        val legacyStore = PurchaseDraftStore(db.purchaseDraftDao(), writer, images, purchaseFile)
        val legacyAliases = ShoppingAliasStore(db.shoppingAliasDao(), writer, aliasFile)

        val drafts = legacyStore.drafts.first()
        assertEquals(listOf("Milch", "Brot"), drafts.map { it.name })
        assertTrue(drafts[0].createdAt in 1 until drafts[1].createdAt)
        assertEquals(setOf("o1", "o2"), setCalls(RemoteCollection.PURCHASES).map { it.id }.toSet())
        assertFalse(purchaseFile.exists())

        assertEquals(mapOf("milch" to "p1"), legacyAliases.all())
        assertEquals("p1", remote.doc(RemoteCollection.SHOPPING_ALIASES, "milch")!!["productId"])
        assertFalse(aliasFile.exists())
    }

    @Test fun `Haushalt anlegen laedt Einkauf und Aliase hoch, erster Snapshot loescht sie nicht`() = runBlocking {
        householdStore.clear()
        val draft = store.addScanned(PurchaseDraft(barcode = "1", name = "Milch"))
        aliases.remember("Milch/Sahne", "p1")
        assertTrue(remote.calls.isEmpty())

        val repo = de.frelina.vorrat.data.household.HouseholdRepository(remote, householdStore, db, writer)
        assertEquals(de.frelina.vorrat.data.household.HouseholdResult.Success, repo.create())
        val purchaseIds = remote.docs[RemoteCollection.PURCHASES]!!.keys.toSet()
        val aliasIds = remote.docs[RemoteCollection.SHOPPING_ALIASES]!!.keys.toSet()
        assertEquals(setOf(draft.id), purchaseIds)
        assertEquals(setOf(RemoteMapper.aliasDocId("milch/sahne")), aliasIds)

        // Erster Server-Snapshot nach dem Anlegen: alles ist vorhanden, nichts wird lokal gelöscht.
        val applier = SyncApplier(db)
        applier.apply(RemoteCollection.PURCHASES, emptyList(), fullIds = purchaseIds)
        applier.apply(RemoteCollection.SHOPPING_ALIASES, emptyList(), fullIds = aliasIds)
        assertEquals(listOf(draft.id), store.all().map { it.id })
        assertEquals(mapOf("milch/sahne" to "p1"), aliases.all())
    }

    @Test fun `Altdaten-Import kopiert Cache-Bild in den ImageStore`() = runBlocking {
        val cached = images.saveBytes(byteArrayOf(1, 2, 3))
        val purchaseFile = File(context.cacheDir, "drafts-${UUID.randomUUID()}.json")
        purchaseFile.writeText("""[{"id":"o1","name":"Milch","imagePath":"$cached","imageFromCache":true}]""")
        val legacyStore = PurchaseDraftStore(db.purchaseDraftDao(), writer, images, purchaseFile)

        val imported = legacyStore.all().single()
        assertFalse(imported.imageFromCache)
        assertTrue(imported.imagePath != null && imported.imagePath != cached)
        assertNotNull(images.fileOrNull(imported.imagePath))
        assertNotNull(images.fileOrNull(cached)) // Cache-Bild bleibt dem OFF-Cache
    }

    @Test fun `Cache-Bild wird beim Speichern in den ImageStore kopiert`() = runBlocking {
        val cached = images.saveBytes(byteArrayOf(1, 2, 3))
        val saved = store.addScanned(PurchaseDraft(barcode = "1", name = "Milch", imagePath = cached, imageFromCache = true))
        val stored = store.get(saved.id)!!
        assertFalse(stored.imageFromCache)
        assertNotNull(stored.imagePath)
        assertTrue(stored.imagePath != cached)
        assertNotNull(images.fileOrNull(stored.imagePath))

        // Erneutes Speichern kopiert nicht noch einmal
        val files = images.directory.list()!!.size
        store.update(stored.copy(name = "Milch 2"))
        assertEquals(files, images.directory.list()!!.size)
    }
}
