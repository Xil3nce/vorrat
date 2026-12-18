package de.frelina.vorrat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.frelina.vorrat.ui.theme.VorratTheme
import de.frelina.vorrat.ui.winter.drawSnowCap

/**
 * Runder Hinzufügen-Knopf der Listen (Bestand, Einkaufsliste, Rezepte, Orte …): nur das Plus, Farben wie der
 * bisherige Knopf mit Text. [contentDescription] sagt, was hinzugefügt wird (für Screenreader).
 * Im Winter-Design weihnachtsrot mit weißem Plus und kleiner Schneehaube.
 */
@Composable
fun AddFab(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier) {
    val colors = VorratTheme.colors
    Box(modifier) {
        FloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = colors.fab,
            contentColor = colors.onFab,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = contentDescription)
        }
        // Rein dekorativ, ohne Pointer-Input: Tipps gehen an den Knopf.
        if (colors.winter) Canvas(Modifier.matchParentSize()) { drawSnowCap() }
    }
}
