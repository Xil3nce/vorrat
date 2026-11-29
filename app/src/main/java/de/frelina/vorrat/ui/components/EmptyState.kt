package de.frelina.vorrat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.frelina.vorrat.ui.theme.VorratTheme

/** Knopf eines Leerzustands; [icon] optional vor dem Text. */
data class EmptyStateAction(val label: String, val onClick: () -> Unit, val icon: ImageVector? = null)

/**
 * Zentrierter Leerzustand: großes Symbol in Primärfarbe auf getöntem Kreis, Titel, erklärender Text und
 * bis zu zwei Aktionen ([primaryAction] gefüllt, [secondaryAction] umrandet).
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    primaryAction: EmptyStateAction? = null,
    secondaryAction: EmptyStateAction? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(96.dp).clip(CircleShape).background(primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = primary, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = VorratTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (primaryAction != null || secondaryAction != null) Spacer(Modifier.height(8.dp))
        val buttonModifier = Modifier.widthIn(min = 220.dp).height(48.dp)
        primaryAction?.let { action ->
            Button(onClick = action.onClick, modifier = buttonModifier) { ActionContent(action) }
        }
        secondaryAction?.let { action ->
            OutlinedButton(onClick = action.onClick, modifier = buttonModifier) { ActionContent(action) }
        }
    }
}

@Composable
private fun ActionContent(action: EmptyStateAction) {
    action.icon?.let {
        Icon(it, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
    }
    Text(action.label)
}

/** Einheitlicher Titel der Haupt-Tabs (groß, fett, linksbündig in der Kopfzeile). */
@Composable
fun ScreenTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
}
