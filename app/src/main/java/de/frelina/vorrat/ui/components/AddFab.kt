package de.frelina.vorrat.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Runder Hinzufügen-Knopf der Listen (Bestand, Einkaufsliste, Rezepte, Orte …): nur das Plus, Farben wie der
 * bisherige Knopf mit Text. [contentDescription] sagt, was hinzugefügt wird (für Screenreader).
 */
@Composable
fun AddFab(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier) {
    FloatingActionButton(onClick = onClick, shape = CircleShape, modifier = modifier) {
        Icon(Icons.Outlined.Add, contentDescription = contentDescription)
    }
}
