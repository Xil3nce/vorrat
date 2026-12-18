package de.frelina.vorrat.ui.winter

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize

/**
 * Winter-Deko über allen Seiten: Eiszapfen und Lichterkette oben, Schneeflocken und Rentier.
 * Ohne Pointer-Input – alle Tipps gehen durch. Auf Kamera-Seiten ([camera]) entfällt alles;
 * bei "Animationen entfernen" bleibt nur die ruhige Deko.
 */
@Composable
fun WinterOverlay(camera: Boolean, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val cameraVisible = camera || WinterSignals.cameraActive
    val area = remember { IntArray(2) }
    Box(modifier.fillMaxSize().onSizeChanged { area[0] = it.width; area[1] = it.height }) {
        if (!cameraVisible) TopGarland(animate = !reduced)
        if (!reduced) {
            Snowfall(paused = cameraVisible)
            ReindeerFlight(paused = cameraVisible, areaSize = { IntSize(area[0], area[1]) })
        }
    }
}
