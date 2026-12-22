package de.frelina.vorrat.domain

/**
 * Sind zwei Artikel dieselbe Produktart, nur z. B. von einer anderen Marke ("Meggle Streichzart" / "Streichzart" von
 * Ja!)? Damit fragt "+ Bestand" nach, ob ein Scan einen Artikel der Scan-Liste ersetzt (reine Funktionen).
 *
 * - Gleiche spezifischste Kategorie → ja, außer es ist nur eine Oberkategorie wie "en:dairies".
 * - Sonst entscheidet der Name ohne Marke und Beiwörter: Mehr als die Hälfte der Wörter des kürzeren Namens muss
 *   passen. Haben beide Artikel Kategorien ohne jede Gemeinsamkeit (Vollmilch / Vollmilchschokolade), dann nein.
 */
object SimilarProduct {

    data class Traits(val name: String, val brand: String, val category: String, val categoryTags: String?)

    fun isSimilar(a: Traits, b: Traits): Boolean {
        val tagsA = CategoryResolver.decodeTags(a.categoryTags)
        val tagsB = CategoryResolver.decodeTags(b.categoryTags)
        val category = AlternativeMatcher.normalize(a.category)
        if (category != null && category == AlternativeMatcher.normalize(b.category) &&
            !isTopLevel(category, tagsA) && !isTopLevel(category, tagsB)
        ) return true
        if (tagsA.isNotEmpty() && tagsB.isNotEmpty() && tagsA.none { it in tagsB }) return false
        return namesMatch(a, b)
    }

    /** Oberste Kategorie des Produkts (OFF liefert allgemein → spezifisch): sagt zu wenig über die Produktart. */
    private fun isTopLevel(category: String, tags: List<String>): Boolean = tags.firstOrNull()?.lowercase() == category

    private fun namesMatch(a: Traits, b: Traits): Boolean {
        val brands = words(a.brand) + words(b.brand)
        val wordsA = coreWords(a.name, brands)
        val wordsB = coreWords(b.name, brands)
        val (short, long) = if (wordsA.size <= wordsB.size) wordsA to wordsB else wordsB to wordsA
        if (short.isEmpty()) return false
        val hits = short.count { w -> long.any { sameKind(w, it) } }
        return hits * 2 > short.size
    }

    /** Wörter ohne Marke und Beiwörter; besteht der Name nur aus der Marke ("Nutella"), zählt er ganz. */
    private fun coreWords(name: String, brands: Set<String>): Set<String> {
        val all = words(name) - ATTRIBUTES
        return (all - brands).ifEmpty { all }
    }

    private fun words(text: String): Set<String> =
        text.lowercase().split(NON_LETTERS).filter { it.length >= MIN_WORD }.toSet()

    /** Gleiches Wort oder zusammengesetztes Wort mit demselben Grundwort am Ende ("Vollmilch" / "Milch"). */
    private fun sameKind(a: String, b: String): Boolean =
        a == b || (b.length >= MIN_HEAD && a.endsWith(b)) || (a.length >= MIN_HEAD && b.endsWith(a))

    private val NON_LETTERS = Regex("[^\\p{L}]+")
    private const val MIN_WORD = 3
    private const val MIN_HEAD = 4

    /** Beiwörter und Füllwörter, die nichts über die Produktart sagen. */
    private val ATTRIBUTES = setOf(
        "bio", "vegan", "vegetarisch", "natur", "classic", "klassik", "klassisch", "original", "light", "leicht", "fettarm",
        "laktosefrei", "glutenfrei", "zuckerfrei", "gesalzen", "ungesalzen", "frisch", "frische", "frischer", "frisches",
        "haltbar", "haltbare", "feine", "feiner", "feines", "deutsche", "deutscher", "premium", "extra", "neu",
        "packung", "stück", "fett", "mit", "ohne", "und", "aus", "der", "die", "das", "für", "von",
    )
}
