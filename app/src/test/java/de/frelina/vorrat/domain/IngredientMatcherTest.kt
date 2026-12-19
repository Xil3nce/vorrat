package de.frelina.vorrat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientMatcherTest {

    private fun m(name: String, category: String? = null, tags: String? = null) =
        IngredientMatcher.match(name, category, tags)

    @Test fun `Gruppen haben eindeutige IDs und Labels`() {
        val all = IngredientGroups.all
        assertTrue(all.size >= 60)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(all.size, all.map { it.label }.toSet().size)
        assertTrue(IngredientGroups.isBasic("spices"))
        assertTrue(IngredientGroups.isBasic("oil"))
        assertTrue(IngredientGroups.isBasic("water"))
        assertEquals(all.size, IngredientGroups.sortedByLabel.size)
    }

    @Test fun `einfache Namen`() {
        assertEquals("pasta", m("Spaghetti"))
        assertEquals("pasta", m("Penne Rigate"))
        assertEquals("filled_pasta", m("Frische Tortellini mit Ricotta"))
        assertEquals("filled_pasta", m("Ravioli"))
        assertEquals("eggs", m("Eier"))
        assertEquals("milk", m("Vollmilch"))
        assertEquals("butter", m("Butter"))
        assertEquals("onions", m("Zwiebeln"))
        assertEquals("potatoes", m("Kartoffeln"))
        assertEquals("canned_tomatoes", m("Gehackte Tomaten"))
        assertEquals("cream", m("Schlagsahne"))
    }

    @Test fun `Gross-Kleinschreibung und Umlaute werden ignoriert`() {
        assertEquals(m("Käse"), m("KAESE"))
        assertEquals(m("Käse"), m("käse"))
        assertEquals("cheese", m("Bergkäse"))
    }

    @Test fun `Kategorie hat Vorrang vor dem Namen`() {
        assertEquals("pasta", m("Barilla Nr. 5", "en:pastas"))
        assertEquals("milk", m("Irgendwas", "en:milks"))
        assertEquals("filled_pasta", m("Irgendwas", "en:stuffed-pastas"))
    }

    @Test fun `Fehltreffer werden vermieden`() {
        assertEquals("yogurt", m("Sahnejoghurt"))
        assertEquals("rice", m("Milchreis"))
        assertEquals("garlic", m("Knoblauch"))
        assertEquals("leek", m("Lauch"))
        assertNotEquals("rice", m("Reisnudeln"))
    }

    @Test fun `unbekannte oder leere Namen ergeben null`() {
        assertNull(m(""))
        assertNull(m("   "))
        assertNull(m("Xyzzy"))
    }

    @Test fun `Kategorie zaehlt nur mit dem Kopfwort am Ende`() {
        assertNotEquals("rice", m("Reiswaffeln", "en:rice-cakes"))
        assertNull(m("Reiswaffeln", "en:rice-cakes"))
        assertNull(m("Bio Reis Cakes", "rice cakes"))
        assertNull(m("Hühnersuppe", "en:chicken-soups"))
        assertNull(m("Irgendwas", "chicken soups"))
        assertNull(m("Apfelschorle", "en:apple-juices"))
        assertNull(m("Tomate Mozzarella", "en:tomato-soups"))
        assertNull(m("Chicken Nuggets", "en:chicken-nuggets"))
    }

    @Test fun `Mehrzahl und Mehrwort-Stichwoerter in der Kategorie`() {
        assertEquals("pasta", m("Barilla Nr. 5", "en:pastas"))
        assertEquals("rice", m("Basmati", "en:rices"))
        assertEquals("potatoes", m("Irgendwas", "en:potatoes"))
        assertEquals("apples", m("Irgendwas", "en:apples"))
        assertEquals("apples", m("Irgendwas", "en:applesauces"))
        assertEquals("tomato_sauce", m("Barilla Basilico", "en:tomato-sauces"))
        assertEquals("tomato_sauce", m("Barilla Basilico", "en:pasta-sauces"))
        assertNotEquals("pasta", m("Barilla Basilico", "en:pasta-sauces"))
        assertEquals("canned_tomatoes", m("Irgendwas", "en:canned-tomatoes"))
        assertEquals("pasta", m("Irgendwas", "en:egg-noodles"))
    }

    @Test fun `Ausgeschlossene Kategorie sperrt auch den Namen`() {
        assertNull(m("Spaghetti Bolognese", "en:ready-meals"))
        assertNull(m("Milch Schokolade", "en:cakes"))
        assertNull(m("Hafermilch", "en:oat-milks"))
    }

    @Test fun `Widerspruch zwischen Kategorie und Name ist unklar`() {
        assertNull(m("Philadelphia Frischkaese", "en:cheeses"))
        assertEquals("cheese", m("Gouda jung", "en:cheeses"))
        assertEquals("cream_cheese", m("Philadelphia Frischkaese", null))
    }

    @Test fun `Freitext-Kategorie zaehlt wie ein Name`() {
        assertEquals("pasta", m("Barilla Nr. 5", "Nudeln"))
        assertNull(m("Kartoffelsuppe", "Suppe"))
        assertEquals("pasta", m("Barilla Nr. 5", "Pasta"))
    }

    @Test fun `Tag-Zuordnung gewinnt, spezifischster zugeordneter Tag zaehlt`() {
        val tags = "en:plant-based-foods-and-beverages,en:cereals-and-potatoes,en:cereals-and-their-products,en:pastas"
        assertEquals("pasta", m("Penne Rigate", "en:pastas", tags))
        assertEquals("pasta", m("Irgendwas", "en:pastas", tags))
        // gespeicherte Tags gewinnen sogar gegen einen widersprechenden Namen
        assertEquals("pasta", m("Gouda", "en:pastas", tags))
        assertEquals(
            "filled_pasta",
            m("Tortelloni", "en:stuffed-pastas", "en:foods,en:pastas,en:stuffed-pastas"),
        )
        assertEquals(
            "tomato_sauce",
            m("Barilla", "en:tomato-sauces", "en:groceries,en:sauces,en:tomato-sauces"),
        )
        assertEquals(
            "minced_meat",
            m("Hack", "en:minced-meats", "en:meats-and-their-products,en:meats,en:minced-meats"),
        )
    }

    @Test fun `Sperr-Tag verhindert die Rohzutat`() {
        val tags = "en:meats-and-their-products,en:poultries,en:soups,en:chicken-soups"
        assertNull(m("Hühnersuppe", "en:chicken-soups", tags))
        assertNotEquals("chicken", m("Chicken Noodle", "en:chicken-soups", tags))
        assertNull(m("Hähnchenbrust", "en:chicken-soups", tags))
        // ein spezifischerer zugeordneter Tag hinter dem Sperr-Tag gewinnt
        assertEquals("stock", m("Brühe", "en:chicken-broths", "en:soups,en:broths,en:chicken-broths"))
        // fertige Reiswaffeln
        assertNull(m("Reiswaffeln", "en:rice-cakes", "en:cereals-and-potatoes,en:rices,en:snacks,en:rice-cakes"))
    }

    @Test fun `Tags ohne Treffer fallen auf die Stichwortsuche zurueck`() {
        assertEquals("yogurt", m("Sahnejoghurt", "en:desserts-x", "en:foods,en:desserts-x"))
        assertEquals("pasta", m("Vollkornspaghetti", null, null))
    }

    @Test fun `veraltete Tags werden ignoriert, wenn die Kategorie geaendert wurde`() {
        val tags = "en:foods,en:pastas"
        assertEquals("pasta", m("Irgendwas", "en:pastas", tags))
        assertNull(m("Irgendwas", "Backwaren", tags))
        assertEquals("rice", m("Reis", "Backwaren", tags))
        assertNull(m("Xyzzy", null, tags))
    }

    private fun r(name: String, category: String?, tags: String?, rules: Map<String, String>) =
        IngredientMatcher.match(name, category, tags, rules)

    @Test fun `gelernte Regel schlaegt die Tag-Tabelle am selben Tag`() {
        val tags = "en:foods,en:cheeses"
        assertEquals("cheese", r("Gouda", "en:cheeses", tags, emptyMap()))
        assertEquals("cream_cheese", r("Gouda", "en:cheeses", tags, mapOf("en:cheeses" to "cream_cheese")))
    }

    @Test fun `gelernte Regel schlaegt einen Sperr-Tag am selben und spaeteren Tag`() {
        val tags = "en:foods,en:sauces,en:pasta-sauces"
        assertNull(r("Basilico", "en:pasta-sauces", tags, emptyMap()))
        assertEquals("pesto", r("Basilico", "en:pasta-sauces", tags, mapOf("en:pasta-sauces" to "pesto")))
        // Regel auf dem allgemeineren Tag hinter dem Sperr-Tag: der Sperr-Tag weiter hinten sperrt
        assertNull(r("Basilico", "en:pasta-sauces", tags, mapOf("en:foods" to "pesto")))
        // Regel auf dem Sperr-Tag selbst gewinnt
        assertEquals("pesto", r("Basilico", "en:pasta-sauces", tags, mapOf("en:sauces" to "pesto")))
    }

    @Test fun `gelernte Regel auf dem spezifischeren Tag gewinnt gegen die Tabelle auf dem allgemeineren`() {
        val tags = "en:foods,en:cheeses,en:goat-cheeses-x"
        assertEquals("cheese", r("Ziege", "en:goat-cheeses-x", tags, emptyMap()))
        assertEquals("feta", r("Ziege", "en:goat-cheeses-x", tags, mapOf("en:goat-cheeses-x" to "feta")))
    }

    @Test fun `gelernte Regel fuer Kategorietext ohne Tags`() {
        assertNull(r("Xyzzy", "Eigene Kategorie", null, emptyMap()))
        assertEquals("cheese", r("Xyzzy", " Eigene Kategorie ", null, mapOf("eigene kategorie" to "cheese")))
        // alte Produkte ohne Tags, OFF-Kategorie
        assertEquals("rice", r("Xyzzy", "en:cheeses", null, mapOf("en:cheeses" to "rice")))
        // ungueltige Tags (Kategorie geaendert): Regel auf dem Kategorietext
        assertEquals("rice", r("Xyzzy", "Meine", "en:foods,en:cheeses", mapOf("meine" to "rice")))
        // unbekannte Gruppe wird ignoriert
        assertNull(r("Xyzzy", "Meine", null, mapOf("meine" to "gibt_es_nicht")))
    }

    @Test fun `manuelle Gruppe schlaegt die gelernte Regel`() {
        val rules = mapOf("en:cheeses" to "rice")
        assertEquals("pasta", effectiveIngredientGroup("pasta", "Gouda", "en:cheeses", "en:foods,en:cheeses", rules))
        assertEquals("rice", effectiveIngredientGroup(null, "Gouda", "en:cheeses", "en:foods,en:cheeses", rules))
        assertEquals("cheese", effectiveIngredientGroup("gibt_es_nicht", "Gouda", "en:cheeses", "en:foods,en:cheeses"))
    }

    @Test fun `Tag-Tabelle ist in sich stimmig`() {
        val ids = IngredientGroups.all.map { it.id }.toSet()
        OffCategoryMapping.mappedTags.forEach { tag ->
            assertTrue(tag, tag.startsWith("en:"))
            assertTrue(tag, IngredientGroups.isKnown(OffCategoryMapping.groupOf(tag)))
        }
        OffCategoryMapping.blockingTags.forEach { assertTrue(it, it.startsWith("en:")) }
        assertTrue(OffCategoryMapping.mappedTags.intersect(OffCategoryMapping.blockingTags).isEmpty())
        // jeder Tag gehört zu genau einer bekannten Gruppe
        assertTrue(OffCategoryMapping.mappedTags.mapNotNull(OffCategoryMapping::groupOf).all { it in ids })
    }

    @Test fun `Tags werden kodiert und dekodiert`() {
        val list = listOf("en:foods", "de:nudeln", " en:pastas ", "en:foods")
        assertEquals("en:foods,en:pastas", CategoryResolver.encodeTags(list))
        assertNull(CategoryResolver.encodeTags(listOf("de:nudeln")))
        assertNull(CategoryResolver.encodeTags(null))
        assertEquals(listOf("en:foods", "en:pastas"), CategoryResolver.decodeTags("en:foods, en:pastas,x"))
        val long = (1..200).map { "en:category-number-$it" }
        val kept = CategoryResolver.encodeTags(long)!!
        assertTrue(kept.length <= CategoryResolver.MAX_TAGS_LENGTH)
        assertEquals("en:category-number-200", kept.split(',').last())
        assertEquals("en:foods,en:pastas", CategoryResolver.validTags("en:foods,en:pastas", " en:pastas "))
        assertNull(CategoryResolver.validTags("en:foods,en:pastas", "Nudeln"))
        assertNull(CategoryResolver.validTags("en:foods,en:pastas", null))
    }

    @Test fun `normalize entfernt Umlaute und Sonderzeichen`() {
        assertEquals("kaese brot", IngredientMatcher.normalize("Käse-Brot!"))
        assertEquals("grosse", IngredientMatcher.normalize("Große"))
    }
}
