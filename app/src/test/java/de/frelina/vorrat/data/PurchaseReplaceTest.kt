package de.frelina.vorrat.data

import de.frelina.vorrat.data.db.ProductEntity
import de.frelina.vorrat.data.purchase.PurchaseDraft
import de.frelina.vorrat.data.purchase.PurchaseDraftStore
import de.frelina.vorrat.data.purchase.PurchaseLogic
import de.frelina.vorrat.data.repo.ProductRepository
import de.frelina.vorrat.data.repo.ShoppingRepository
import de.frelina.vorrat.data.repo.StockRepository
import de.frelina.vorrat.domain.ShopMode
import de.frelina.vorrat.ui.purchase.PurchaseCommitter
import de.frelina.vorrat.ui.shopping.withoutPurchased
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "+ Bestand": Ein ähnlicher Artikel der Scan-Liste wird durch den tatsächlich gekauften ersetzt. */
@RunWith(RobolectricTestRunner::class)
class PurchaseReplaceTest : DbTestBase() {

    private val store by lazy { PurchaseDraftStore(db.purchaseDraftDao(), writer, images) }
    private val stockRepo get() = StockRepository(db, db.stockEntryDao(), db.productDao(), writer)
    private val shopping get() = ShoppingRepository(db.shoppingDao(), db.productDao(), db.stockEntryDao(), db.unitDao(), writer, images, aliases)
    private val committer
        get() = PurchaseCommitter(store, stockRepo, ProductRepository(db.productDao(), images, writer), shopping, images)

    private suspend fun type() = db.quantityTypeDao().findBySymbol("Stck.")!!.id

    private suspend fun known(name: String, brand: String, barcode: String, category: String? = null, minStock: Int? = null): ProductEntity {
        val p = db.productDao().getById(product(name, barcode, category))!!.copy(brand = brand, minStock = minStock)
        db.productDao().update(p)
        return p
    }

    private suspend fun meggle(minStock: Int? = null) = known("Meggle Streichzart", "Meggle", "4000000000011", minStock = minStock)

    private suspend fun jaScan(locationId: String? = null) = PurchaseDraft(
        barcode = "4000000000028", name = "Streichzart", brand = "Ja!", fromOff = true, expiry = "24.12.2027",
        locationId = locationId, quantityTypeId = type(),
    )

    private suspend fun check(key: String, p: ProductEntity, quantity: Int = 1, place: ShopMode.Placement = ShopMode.Placement(null, null, null)) =
        store.addChecked(ShopMode.draft(key, p, p.name, quantity, null, null, place, type()))

    private suspend fun candidates(scan: PurchaseDraft) = PurchaseLogic.linkCandidates(store.all(), scan)

    @Test
    fun meggleOnList_jaScanned_replacesOnlyTheRow() = runBlocking {
        val meggle = meggle()
        val fridge = location("Kühlschrank")
        val oldEntry = entry(meggle.id, fridge)
        val item = shopping.addProduct(meggle, quantity = 2)
        check(ShopMode.itemKey(item.id), meggle, 2, ShopMode.Placement(fridge, 1, 3))
        val row = store.all().single()

        assertEquals(listOf(row.id), candidates(jaScan()).map { it.id })
        val replaced = store.addScanned(jaScan(), linkTo = row.id)

        // Produktangaben vom Scan, Zeile/Anzahl/Listenbezug bleiben; der Platz nur, weil der Scan keinen hat.
        assertEquals(replaced, store.all().single())
        assertEquals(row.id, replaced.id)
        assertNull(replaced.productId)
        assertEquals("Streichzart", replaced.name)
        assertEquals("Ja!", replaced.brand)
        assertEquals("4000000000028", replaced.barcode)
        assertEquals("2", replaced.quantity)
        assertEquals("24.12.2027", replaced.expiry)
        assertEquals(listOf(fridge, "1", "3"), listOf(replaced.locationId, replaced.level, replaced.shelf))
        assertEquals(meggle.id, replaced.replacedProductId)
        assertTrue(withoutPurchased(shopping.observe().first(), store.all()).isEmpty)

        assertEquals(1, committer.commitAll().committed)

        val ja = db.productDao().getByBarcode("4000000000028")!!
        assertEquals(2, db.stockEntryDao().getEntriesForProduct(ja.id).single().quantity)
        assertTrue(shopping.observe().first().isEmpty)
        // Meggle bleibt samt Bestand unverändert, und der Name meint künftig weiter Meggle.
        assertEquals(meggle, db.productDao().getById(meggle.id))
        assertEquals(listOf(oldEntry), db.stockEntryDao().getEntriesForProduct(meggle.id).map { it.id })
        assertEquals(2, db.stockEntryDao().getEntriesForProduct(meggle.id).single().quantity)
        assertTrue(aliases.all().isEmpty())
        assertEquals(meggle.id, shopping.addText("Meggle Streichzart")!!.productId)
    }

    @Test
    fun scanWithLocation_keepsItsOwnPlace() = runBlocking {
        val meggle = meggle()
        check("i-1", meggle, place = ShopMode.Placement(location("Kühlschrank"), 1, 3))
        val cellar = location("Keller")
        val replaced = store.addScanned(jaScan(cellar), linkTo = store.all().single().id)
        assertEquals(listOf(cellar, "", ""), listOf(replaced.locationId, replaced.level, replaced.shelf))
    }

    @Test
    fun minStock_isCoveredBySubstitute_untilItIsUsedUp() = runBlocking {
        val meggle = meggle(minStock = 2)
        // Zusätzlich von Hand eingetragen: darf nach dem Einbuchen nicht wieder auftauchen.
        shopping.addProduct(meggle)
        check(ShopMode.shortageKey(meggle.id), meggle, 2)
        store.addScanned(jaScan(), linkTo = store.all().single().id)
        assertTrue(withoutPurchased(shopping.observe().first(), store.all()).isEmpty)

        assertEquals(1, committer.commitAll().committed)
        assertTrue(shopping.observe().first().isEmpty)
        assertEquals(false, shopping.isOnList(meggle.id))
        assertEquals(2, db.productDao().getById(meggle.id)!!.minStock)

        // Ersatz verbraucht: Meggle steht wieder auf der Einkaufsliste.
        val ja = db.productDao().getByBarcode("4000000000028")!!
        stockRepo.changeQuantity(db.stockEntryDao().getEntriesForProduct(ja.id).single().id, -1)
        val shortage = shopping.observe().first().shortages.single()
        assertEquals(meggle.id to 1, shortage.product.id to shortage.missing)
    }

    @Test
    fun severalCandidates_areSelectable_unsuitableIsNotOffered() = runBlocking {
        val meggle = meggle()
        val kerrygold = known("Kerrygold extra Streichzart", "Kerrygold", "4000000000035")
        val nutella = known("Nutella", "Ferrero", "4000000000042", category = "en:hazelnut-spreads")
        check("i-1", meggle)
        check("i-2", nutella)
        check("i-3", kerrygold)

        val offered = candidates(jaScan())
        assertEquals(listOf(meggle.id, kerrygold.id), offered.map { it.productId })

        store.addScanned(jaScan(), linkTo = offered[1].id)
        assertEquals(listOf(meggle.id, nutella.id, null), store.all().map { it.productId })
        assertEquals(kerrygold.id, store.all().last().replacedProductId)
    }

    @Test
    fun onlyUnsuitableArticle_noQuestion() = runBlocking {
        check("i-1", known("Nutella", "Ferrero", "4000000000042", category = "en:hazelnut-spreads"))
        assertTrue(candidates(jaScan()).isEmpty())
    }

    @Test
    fun addAsNewArticle_leavesTheListedOne_andDoesNotAskAgain() = runBlocking {
        val meggle = meggle()
        check("i-1", meggle)
        store.addScanned(jaScan(), linkTo = null)
        assertEquals(listOf(meggle.id, null), store.all().map { it.productId })
        assertTrue(store.all().all { it.replacedProductId == null })
        // Zweite Packung: steht schon auf der Liste, also nur hochzählen.
        assertTrue(candidates(jaScan()).isEmpty())
        assertEquals("2", store.addScanned(jaScan()).quantity)
    }

    @Test
    fun exactScan_andAlreadyScannedOrEditedRows_areNotQuestioned() = runBlocking {
        val meggle = meggle()
        check("i-1", meggle)
        val exact = PurchaseDraft(barcode = meggle.barcode, productId = meggle.id, name = meggle.name, brand = "Meggle", quantityTypeId = type())
        assertTrue(candidates(exact).isEmpty())
        val row = store.all().single()
        store.update(row.copy(edited = true))
        assertTrue(candidates(jaScan()).isEmpty())
        store.update(row)
        assertNull(store.addScanned(exact).replacedProductId)
        assertTrue(candidates(jaScan()).isEmpty())
    }
}
