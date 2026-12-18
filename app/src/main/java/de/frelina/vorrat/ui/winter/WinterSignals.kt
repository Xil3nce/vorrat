package de.frelina.vorrat.ui.winter

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** App-weite Signale für die Winter-Animationen. */
object WinterSignals {
    /** Anzahl gerade sichtbarer Kamera-Vorschauen (Scanner, Ablaufdatum lesen …). */
    internal val cameraUsers = mutableIntStateOf(0)

    val cameraActive: Boolean get() = cameraUsers.intValue > 0
}

/** In jede Kamera-Vorschau setzen: solange sie sichtbar ist, fallen und fliegen keine Winter-Animationen. */
@Composable
fun MarkCameraInUse() {
    DisposableEffect(Unit) {
        WinterSignals.cameraUsers.intValue++
        onDispose { WinterSignals.cameraUsers.intValue-- }
    }
}

/** Systemeinstellung "Animationen entfernen" (Animator-Dauer 0); wird bei jeder Rückkehr neu gelesen. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember { mutableStateOf(animationsRemoved(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reduced = animationsRemoved(context) }
    return reduced
}

private fun animationsRemoved(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
