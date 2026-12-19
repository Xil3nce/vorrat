package de.frelina.vorrat.domain

/**
 * Gelernte Haushaltsregeln "Kategorie → Zutatengruppe". Schlüssel ist die Kategorie des Produkts: der spezifischste
 * OFF-Tag ("en:cheeses") oder der vom Nutzer getippte Freitext (getrimmt, kleingeschrieben).
 */
object CategoryRules {
    private const val MAX_KEY_LENGTH = 160

    /** Normalisierter Regel-Schlüssel oder null (leer/zu lang). */
    fun key(category: String?): String? =
        category?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it.length <= MAX_KEY_LENGTH }

    /** Anzeigename für die Einstellungen: "en:hazelnut-spreads" → "hazelnut spreads". */
    fun displayName(key: String): String = CategoryResolver.displayName(key) ?: key
}
