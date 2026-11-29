package de.frelina.vorrat.data

import de.frelina.vorrat.data.repo.ProductRepository
import de.frelina.vorrat.data.sync.RemoteCollection
import de.frelina.vorrat.data.sync.RemoteMapper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Mindestbestand von der Einkaufsliste aus ändern: Room und Firestore (Fake) werden beide aktualisiert. */
@RunWith(RobolectricTestRunner::class)
class MinStockTest : DbTestBase() {

    private val repo get() = ProductRepository(db.productDao(), images, writer)

    @Test fun `Mindestbestand setzen schreibt Room und Firestore`() = runBlocking {
        val p = product()
        repo.setMinStock(p, 3)
        assertEquals(3, db.productDao().getById(p)!!.minStock)
        assertEquals(3L, remote.doc(RemoteCollection.PRODUCTS, p)!!["minStock"])
    }

    @Test fun `Mindestbestand entfernen setzt null`() = runBlocking {
        val p = product()
        repo.setMinStock(p, 2)
        repo.setMinStock(p, null)
        assertNull(db.productDao().getById(p)!!.minStock)
        val doc = remote.doc(RemoteCollection.PRODUCTS, p)!!
        assertTrue(doc.containsKey("minStock"))
        assertNull(doc["minStock"])
    }

    @Test fun `Werte ausserhalb der Grenzen`() = runBlocking {
        val p = product()
        repo.setMinStock(p, 5000)
        assertEquals(RemoteMapper.MAX_COUNT, db.productDao().getById(p)!!.minStock)
        repo.setMinStock(p, 0)
        assertNull(db.productDao().getById(p)!!.minStock)
    }

    @Test fun `unveraendert oder unbekannt schreibt nichts`() = runBlocking {
        val p = product()
        repo.setMinStock(p, 4)
        remote.calls.clear()
        repo.setMinStock(p, 4)
        repo.setMinStock("gibt-es-nicht", 2)
        assertTrue(remote.calls.isEmpty())
    }
}
