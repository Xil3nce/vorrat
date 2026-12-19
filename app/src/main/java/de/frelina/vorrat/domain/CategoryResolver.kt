package de.frelina.vorrat.domain

/**
 * Bestimmt die "spezifischste Kategorie" aus den OFF-Kategorien eines Produkts.
 *
 * Grundlage (OFF-API-Doku, schemas/product_base_tags.yaml + tags/taxonomy_tag_entry.yaml):
 * `categories_tags` enthält die Kategorien inkl. automatisch ergänzter Oberkategorien.
 * Einträge haben die Form "<Sprachcode>:<Name>"; Einträge, die zur Taxonomie gehören,
 * sind kanonische IDs wie "en:hazelnut-spreads". Beim Bearbeiten gibt man laut OFF nur die
 * spezifischste Kategorie an, die Eltern werden automatisch ergänzt.
 *
 * Festlegung für diese App (siehe README):
 * - Die Liste wird in der gelieferten Reihenfolge betrachtet (allgemein → spezifisch).
 * - Spezifischste Kategorie = der letzte Eintrag mit Präfix "en:" (kanonische Taxonomie-ID).
 * - Gibt es keinen "en:"-Eintrag, wird der letzte Eintrag überhaupt verwendet.
 * - Leere Liste → keine Kategorie.
 *
 * Unsicherheit: Die OFF-Doku garantiert die Reihenfolge der Liste nicht ausdrücklich;
 * sie entspricht aber dem beobachteten Verhalten der API.
 */
object CategoryResolver {

    fun mostSpecific(categoriesTags: List<String>?): String? {
        val tags = categoriesTags.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        if (tags.isEmpty()) return null
        return tags.lastOrNull { it.startsWith("en:") } ?: tags.last()
    }

    /**
     * Alle kanonischen Tags ("en:…") kommagetrennt zum Speichern am Produkt (allgemein → spezifisch). Bei zu langer
     * Liste bleiben die spezifischsten Tags (der letzte Tag entspricht immer [mostSpecific]). Ohne "en:"-Tags null.
     */
    fun encodeTags(categoriesTags: List<String>?): String? {
        val en = categoriesTags.orEmpty().map { it.trim() }.filter { it.length > 3 && it.startsWith("en:") && ',' !in it }
            .distinct()
        val kept = ArrayDeque<String>()
        var length = 0
        for (tag in en.asReversed()) {
            length += tag.length + 1
            if (length > MAX_TAGS_LENGTH) break
            kept.addFirst(tag)
        }
        return kept.joinToString(",").takeIf { it.isNotEmpty() }
    }

    /** Gegenstück zu [encodeTags]; Reihenfolge bleibt erhalten, Unbrauchbares entfällt. */
    fun decodeTags(stored: String?): List<String> =
        stored.orEmpty().split(',').map { it.trim() }.filter { it.length > 3 && it.startsWith("en:") }

    /**
     * Gehören die gespeicherten [tags] noch zur [category]? Ja, wenn der spezifischste Tag die Kategorie ist; wurde die
     * Kategorie nachträglich von Hand geändert, sind die Tags veraltet und werden nicht mehr verwendet.
     */
    fun tagsMatchCategory(tags: List<String>, category: String?): Boolean =
        tags.isNotEmpty() && !category.isNullOrBlank() && tags.last() == category.trim()

    /** Die gespeicherten Tags, falls sie zur [category] passen, sonst null (zum Speichern am Produkt). */
    fun validTags(stored: String?, category: String?): String? =
        stored?.takeIf { tagsMatchCategory(decodeTags(it), category) }

    const val MAX_TAGS_LENGTH = 1000

    /** Anzeigeform: "en:hazelnut-spreads" → "hazelnut spreads". Freitext bleibt unverändert. */
    fun displayName(category: String?): String? {
        if (category.isNullOrBlank()) return null
        val match = Regex("^[a-z]{2}:(.+)$").matchEntire(category.trim()) ?: return category.trim()
        return match.groupValues[1].replace('-', ' ')
    }
}
