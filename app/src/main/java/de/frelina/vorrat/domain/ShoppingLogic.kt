package de.frelina.vorrat.domain

import de.frelina.vorrat.data.db.ProductEntity
import de.frelina.vorrat.data.db.StockItem

/** Produkt unter Mindestbestand: [have] vorhanden (Summe aller Einträge), [min] gewünscht. */
data class Shortage(val product: ProductEntity, val have: Int, val min: Int) {
    val missing: Int get() = min - have
}

object ShoppingLogic {

    /** Packungsgröße für die Anzeige: "500 g", "1,5 l"; ohne Größe null. */
    fun packageLabel(size: java.math.BigDecimal?, unit: String?): String? {
        if (size == null || size.signum() <= 0) return null
        val number = size.stripTrailingZeros().toPlainString().replace('.', ',')
        return listOfNotNull(number, unit?.trim()?.takeIf { it.isNotEmpty() }).joinToString(" ")
    }

    /**
     * Produkte, deren Bestand (Summe der Anzahlen aller Einträge) unter dem Mindestbestand liegt. Der Bestand von
     * Produkten, die als Ersatz gekauft wurden ([aliases], siehe [substituteKey]), zählt mit: Solange die Ja!-Butter
     * da ist, muss die von Meggle nicht nachgekauft werden.
     */
    fun shortages(
        products: List<ProductEntity>,
        stock: List<StockItem>,
        aliases: Map<String, String> = emptyMap(),
    ): List<Shortage> {
        val totals = stock.groupBy { it.productId }.mapValues { (_, items) -> items.sumOf { it.quantity } }
        return products.mapNotNull { p ->
            val min = p.minStock?.takeIf { it > 0 } ?: return@mapNotNull null
            val have = (totals[p.id] ?: 0) + substitutesOf(p.id, aliases).sumOf { totals[it] ?: 0 }
            if (have < min) Shortage(p, have, min) else null
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.product.name })
    }

    /**
     * Freitext einem Produkt zuordnen, wenn der Name exakt (ohne Groß-/Kleinschreibung) passt, sonst über einen
     * gemerkten Namen ([aliases], Schlüssel aus [aliasKey] → Produkt-ID), unter dem das Produkt schon gekauft wurde.
     */
    fun matchProduct(name: String, products: List<ProductEntity>, aliases: Map<String, String> = emptyMap()): ProductEntity? {
        val n = name.trim()
        products.firstOrNull { it.name.trim().equals(n, ignoreCase = true) }?.let { return it }
        val aliasId = aliasKey(n)?.let(aliases::get) ?: return null
        return products.firstOrNull { it.id == aliasId }
    }

    /** Schlüssel für einen gemerkten Freitext-Namen: getrimmt, Kleinbuchstaben, Leerraum vereinheitlicht; leer → null. */
    fun aliasKey(name: String): String? =
        name.trim().lowercase().replace(Regex("\\s+"), " ").takeIf { it.isNotEmpty() }

    /**
     * Schlüssel, unter dem bei den gemerkten Namen steht, dass [substituteId] statt [productId] gekauft wurde
     * (Wert = [substituteId]). So gilt es ohne eigene Sammlung im ganzen Haushalt.
     */
    fun substituteKey(productId: String, substituteId: String): String = "$SUBSTITUTE_PREFIX$productId:$substituteId"

    /** Produkte, die statt [productId] gekauft wurden. */
    fun substitutesOf(productId: String, aliases: Map<String, String>): Set<String> =
        aliases.filterKeys { it.startsWith("$SUBSTITUTE_PREFIX$productId:") }.values.toSet() - productId

    private const val SUBSTITUTE_PREFIX = "ersatz:"

    /** Gemerkte Namen ([aliasKey]) eines Produkts. */
    fun aliasesOf(productId: String, aliases: Map<String, String>): Set<String> =
        aliases.filterValues { it == productId }.keys
}
