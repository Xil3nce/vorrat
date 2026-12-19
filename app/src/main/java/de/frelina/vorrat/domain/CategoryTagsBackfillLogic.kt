package de.frelina.vorrat.domain

import de.frelina.vorrat.data.db.ProductEntity

/** Entscheidung beim nachträglichen Laden der OFF-Kategorie-Tags für bestehende Produkte. */
object CategoryTagsBackfillLogic {

    /**
     * Das Produkt mit den nachgeladenen [tags] (kommagetrennt, siehe [CategoryResolver.encodeTags]) oder null, wenn
     * nichts zu schreiben ist:
     * - Produkt hat schon Tags (ein anderes Handy war schneller) oder es gibt keine → null.
     * - Kategorie leer → Kategorie und Tags übernehmen.
     * - Kategorie gleich dem spezifischsten Tag → nur Tags ergänzen.
     * - Kategorie weicht ab (vom Nutzer geändert) → null: weder Kategorie überschreiben noch Tags speichern
     *   (sie wären nach [CategoryResolver.tagsMatchCategory] ungültig).
     * Alle anderen Felder bleiben unverändert (auch [ProductEntity.updatedAt]).
     */
    fun apply(product: ProductEntity, tags: String?): ProductEntity? {
        if (product.categoryTags != null) return null
        val decoded = CategoryResolver.decodeTags(tags)
        if (decoded.isEmpty()) return null
        val most = decoded.last()
        val category = product.category?.trim().orEmpty()
        return when {
            category.isEmpty() -> product.copy(category = most, categoryTags = tags)
            category == most -> product.copy(categoryTags = tags)
            else -> null
        }
    }
}
