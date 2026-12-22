package de.frelina.vorrat.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarProductTest {

    private fun traits(name: String, brand: String = "", tags: String? = null, category: String = tags?.substringAfterLast(',').orEmpty()) =
        SimilarProduct.Traits(name, brand, category, tags)

    private fun similar(a: SimilarProduct.Traits, b: SimilarProduct.Traits): Boolean {
        val result = SimilarProduct.isSimilar(a, b)
        assertTrue("muss in beide Richtungen gleich sein", result == SimilarProduct.isSimilar(b, a))
        return result
    }

    @Test
    fun otherBrand_sameName_isSimilar_evenWithoutCategory() {
        assertTrue(similar(traits("Meggle Streichzart", "Meggle"), traits("Streichzart", "Ja!")))
        assertTrue(similar(traits("Meggle Streichzart ungesalzen", "Meggle"), traits("ja! Streichzart gesalzen 250g", "Ja!")))
        assertTrue(similar(traits("Weihenstephan Haltbare Vollmilch", "Weihenstephan"), traits("H-Milch 1,5 %", "Ja!")))
    }

    @Test
    fun sameSpecificCategory_isSimilar_butTopLevelCategoryIsNot() {
        assertTrue(similar(traits("Rama", "Rama", "en:fats,en:margarines"), traits("Lätta", "Lätta", "en:fats,en:margarines")))
        assertFalse(similar(traits("Gouda", "Ja!", "en:dairies"), traits("Schlagsahne", "Meggle", "en:dairies")))
    }

    @Test
    fun sharedBrandOrAttribute_isNotEnough() {
        assertFalse(similar(traits("Meggle Kräuterbaguette", "Meggle"), traits("Meggle Streichzart", "Meggle")))
        assertFalse(similar(traits("Bio Äpfel"), traits("Bio Milch")))
        assertFalse(similar(traits("Erdbeer Joghurt"), traits("Erdbeer Marmelade")))
        assertFalse(similar(traits(""), traits("")))
    }

    @Test
    fun unrelatedCategories_overruleTheName() {
        assertFalse(
            similar(
                traits("Vollmilch", "Ja!", "en:dairies,en:milks,en:whole-milks"),
                traits("Vollmilch Schokolade", "Milka", "en:snacks,en:chocolates,en:milk-chocolates"),
            ),
        )
    }
}
