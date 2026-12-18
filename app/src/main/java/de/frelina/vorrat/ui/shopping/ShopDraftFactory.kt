package de.frelina.vorrat.ui.shopping

import de.frelina.vorrat.data.db.ProductEntity
import de.frelina.vorrat.data.purchase.PurchaseDraft
import de.frelina.vorrat.data.purchase.PurchaseDraftStore
import de.frelina.vorrat.data.repo.CatalogRepository
import de.frelina.vorrat.data.repo.StockRepository
import de.frelina.vorrat.data.settings.SettingsRepository
import de.frelina.vorrat.domain.ShopMode
import kotlinx.coroutines.flow.first
import java.math.BigDecimal
import javax.inject.Inject

/**
 * Baut aus einem Eintrag der Einkaufsliste einen Artikel für den Einkauf ("+ Bestand") – im Einkaufsmodus beim
 * Abhaken und in der normalen Liste beim Wischen nach rechts.
 */
class ShopDraftFactory @Inject constructor(
    private val store: PurchaseDraftStore,
    private val stockRepository: StockRepository,
    private val catalogRepository: CatalogRepository,
    private val settings: SettingsRepository,
) {
    suspend fun build(
        key: String,
        product: ProductEntity?,
        name: String,
        quantity: Int,
        packageSize: BigDecimal?,
        unitSymbol: String?,
    ): PurchaseDraft {
        // Bekanntes Produkt: Ort und Menge-Art wie beim vorhandenen Bestand vorschlagen.
        val match = product?.let { stockRepository.itemsForProduct(it.id).firstOrNull() }
        val placement = ShopMode.placement(
            scanLocationId = settings.scanLocationId.first(),
            scanLevel = settings.scanLevel.first(),
            scanShelf = settings.scanShelf.first(),
            locations = catalogRepository.observeLocations().first(),
            match = match,
        )
        return ShopMode.draft(
            key = key,
            product = product,
            name = name,
            quantity = quantity,
            packageSize = packageSize,
            unitId = unitSymbol?.let { catalogRepository.findUnitIdBySymbol(it) },
            placement = placement,
            quantityTypeId = match?.quantityTypeId ?: catalogRepository.observeQuantityTypes().first().firstOrNull()?.id,
        )
    }

    /** Artikel aus Einkaufsliste bzw. Einkaufsmodus ([key] = Schlüssel der Zeile, "s-…"/"i-…") für den Einkauf. */
    suspend fun forPayload(key: String, payload: ShoppingPayload): PurchaseDraft {
        val item = (payload as? ShoppingPayload.Item)?.entry?.item
        return build(
            key = key,
            product = when (payload) {
                is ShoppingPayload.Short -> payload.shortage.product
                is ShoppingPayload.Item -> payload.entry.product
            },
            name = payload.name,
            quantity = when (payload) {
                is ShoppingPayload.Short -> payload.shortage.missing
                is ShoppingPayload.Item -> payload.entry.item.quantity
            },
            packageSize = item?.packageSize,
            unitSymbol = item?.unitSymbol,
        )
    }
}
