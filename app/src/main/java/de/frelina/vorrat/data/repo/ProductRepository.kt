package de.frelina.vorrat.data.repo

import de.frelina.vorrat.data.db.ProductDao
import de.frelina.vorrat.data.db.ProductEntity
import de.frelina.vorrat.data.image.ImageStore
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.RemoteWriter
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProductRepository @Inject constructor(
    private val productDao: ProductDao,
    private val imageStore: ImageStore,
    private val remote: RemoteWriter,
) {
    suspend fun getById(id: String): ProductEntity? = productDao.getById(id)

    fun observeById(id: String): Flow<ProductEntity?> = productDao.observeById(id)

    suspend fun getByBarcode(barcode: String): ProductEntity? = productDao.getByBarcode(barcode.trim())

    fun observeCategories(): Flow<List<String>> = productDao.observeCategories()

    fun observeAll(): Flow<List<ProductEntity>> = productDao.observeAll()

    /** Produkt ohne Barcode mit diesem Namen (z. B. "Bolognese" beim nächsten Einfrieren wiederverwenden). */
    suspend fun findWithoutBarcodeByName(name: String): ProductEntity? = productDao.findWithoutBarcodeByName(name.trim())

    /** Speichert Änderungen; ein ersetztes Bild wird aus dem Speicher entfernt. */
    suspend fun update(product: ProductEntity) {
        val old = productDao.getById(product.id)
        val updated = product.copy(updatedAt = System.currentTimeMillis())
        productDao.update(updated)
        remote.putProduct(updated, previousImage = old?.imagePath)
        if (old?.imagePath != null && old.imagePath != product.imagePath) {
            imageStore.delete(old.imagePath)
        }
    }

    /**
     * Mindestbestand setzen (z. B. von der Einkaufsliste aus); null oder ≤ 0 entfernt ihn, Werte über
     * [RemoteMapper.MAX_COUNT] werden gekappt. Geht wie [update] über Room und den Haushalt-Sync.
     */
    suspend fun setMinStock(productId: String, minStock: Int?) {
        val product = productDao.getById(productId) ?: return
        val value = minStock?.takeIf { it > 0 }?.coerceAtMost(RemoteMapper.MAX_COUNT)
        if (product.minStock == value) return
        update(product.copy(minStock = value))
    }
}
