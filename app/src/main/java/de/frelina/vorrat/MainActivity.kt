package de.frelina.vorrat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.frelina.vorrat.ui.components.UiMessages
import de.frelina.vorrat.ui.household.HouseholdViewModel
import de.frelina.vorrat.ui.household.OnboardingScreen
import de.frelina.vorrat.ui.household.RootState
import de.frelina.vorrat.ui.navigation.VorratRoot
import de.frelina.vorrat.ui.theme.VorratTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var messages: UiMessages

    @Inject lateinit var settings: de.frelina.vorrat.data.settings.SettingsRepository

    /** Tippen auf die Erinnerung → Bestand mit Filter "läuft bald ab". */
    private val openSoonFilter = Channel<Unit>(Channel.CONFLATED)

    /** Tippen auf einen Hinweis aus dem Haushalt → Verlauf. */
    private val openHistory = Channel<Unit>(Channel.CONFLATED)

    /** Schnellkachel "Scannen" → Scanner. */
    private val openScan = Channel<Unit>(Channel.CONFLATED)

    /** NFC-Chip (vorrat://entry/…) gescannt, während die App nicht im Lese-Dialog war. */
    private val nfcTags = Channel<de.frelina.vorrat.nfc.NfcTagRead>(Channel.CONFLATED)

    /** Per "Teilen" empfangener Text (Chefkoch-Link oder Rezepttext) → Rezept-Import. */
    private val sharedRecipes = Channel<String>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Immer dunkles Design → helle Symbole in Status- und Navigationsleiste.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        // Gespeicherten Stand vor dem ersten Bild lesen (kleine DataStore-Datei), sonst blitzt beim Start kurz das
        // Winter-Design auf, obwohl es ausgeschaltet ist.
        val winterAtStart = runBlocking { settings.winterTheme.first() }
        setContent {
            // Winter-Design (Standard an) wirkt sofort, sobald der Schalter umgelegt wird.
            val winter by settings.winterTheme.collectAsStateWithLifecycle(initialValue = winterAtStart)
            VorratTheme(winter = winter) {
                val household: HouseholdViewModel = hiltViewModel()
                val root by household.root.collectAsStateWithLifecycle()
                when (root) {
                    RootState.LOADING -> Unit
                    RootState.NEEDS_HOUSEHOLD -> OnboardingScreen(household)
                    RootState.READY -> VorratRoot(
                        messages = messages,
                        openSoonFilter = openSoonFilter.receiveAsFlow(),
                        openHistory = openHistory.receiveAsFlow(),
                        openScan = openScan.receiveAsFlow(),
                        nfcTags = nfcTags.receiveAsFlow(),
                        sharedRecipes = sharedRecipes.receiveAsFlow(),
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Chips im Vordergrund immer selbst lesen, damit kein System-Fenster die App überlagert.
        de.frelina.vorrat.nfc.NfcReader.enable(this) { tag ->
            val read = de.frelina.vorrat.nfc.NfcTags.read(tag)
            if (read.entryId != null) nfcTags.trySend(read)
        }
    }

    override fun onPause() {
        de.frelina.vorrat.nfc.NfcReader.disable(this)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_OPEN_FILTER)) {
            FILTER_SOON -> {
                openSoonFilter.trySend(Unit)
                intent.removeExtra(EXTRA_OPEN_FILTER)
            }
            OPEN_HISTORY -> {
                openHistory.trySend(Unit)
                intent.removeExtra(EXTRA_OPEN_FILTER)
            }
            OPEN_SCAN -> {
                openScan.trySend(Unit)
                intent.removeExtra(EXTRA_OPEN_FILTER)
            }
        }
        de.frelina.vorrat.nfc.NfcTags.fromIntent(intent)?.let { nfcTags.trySend(it) }
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { sharedRecipes.trySend(it.take(MAX_SHARED_TEXT)) }
            intent.removeExtra(Intent.EXTRA_TEXT)
        }
    }

    companion object {
        const val EXTRA_OPEN_FILTER = "open_filter"
        const val FILTER_SOON = "soon"
        const val OPEN_HISTORY = "history"
        const val OPEN_SCAN = "scan"
        const val ACTION_OPEN_SCAN = "de.frelina.vorrat.action.OPEN_SCAN"

        /** Längster übernommener geteilter Text (reicht für ein ausführliches Rezept). */
        const val MAX_SHARED_TEXT = 8000
    }
}
