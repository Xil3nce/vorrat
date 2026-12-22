package de.frelina.vorrat.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.frelina.vorrat.data.DbTestBase
import de.frelina.vorrat.data.repo.CatalogRepository
import de.frelina.vorrat.data.repo.StockRepository
import de.frelina.vorrat.ui.locations.LocationsScreen
import de.frelina.vorrat.ui.locations.LocationsViewModel
import de.frelina.vorrat.ui.theme.VorratTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Icon-Auswahl im Orte-Dialog: beim Anlegen wählen, beim Bearbeiten vorausgewählt. */
@RunWith(AndroidJUnit4::class)
class LocationIconDialogTest : DbTestBase() {

    @get:Rule
    val rule = createComposeRule()

    @Test fun `Gewaehltes Icon wird gespeichert und ist beim Bearbeiten vorausgewaehlt`() {
        val viewModel = LocationsViewModel(
            CatalogRepository(db.locationDao(), db.unitDao(), db.quantityTypeDao(), writer),
            StockRepository(db, db.stockEntryDao(), db.productDao(), writer),
        )
        rule.setContent { VorratTheme { LocationsScreen(onBack = null, onOpenLocation = {}, viewModel = viewModel) } }

        rule.onNodeWithContentDescription("Ort hinzufügen").performClick()
        rule.onNodeWithContentDescription("Standard").assertIsSelected()
        rule.onNodeWithText("Name des Orts").performTextInput("Nudeln")
        rule.onNodeWithContentDescription("Nudelschublade").performScrollTo().performClick()
        rule.onNodeWithText("Icon: Nudelschublade").assertExists()
        rule.onNodeWithText("Speichern").performClick()

        rule.waitUntil(5_000) { runBlocking { db.locationDao().getAll() }.isNotEmpty() }
        assertEquals("nudelschublade", runBlocking { db.locationDao().getAll() }.single().icon)

        val edit = "„Nudeln“ bearbeiten"
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithContentDescription(edit).assertExists() }.isSuccess }
        rule.onNodeWithContentDescription(edit).performClick()
        rule.onNodeWithContentDescription("Nudelschublade").assertIsSelected()
    }
}
