package de.frelina.vorrat.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.frelina.vorrat.R
import de.frelina.vorrat.ui.theme.VorratTheme

/**
 * Wählbare Icons für Orte. [key] steht in Room, Firestore und Backup (`LocationEntity.icon`) und darf sich nie ändern;
 * [STANDARD] wird als null gespeichert. Unbekannte Schlüssel (neuere App-Version) zeigen [STANDARD].
 */
enum class LocationIcon(val key: String?, @param:StringRes val label: Int, @param:DrawableRes val drawable: Int) {
    KUEHLSCHRANK("kuehlschrank", R.string.location_icon_kuehlschrank, R.drawable.ic_loc_kuehlschrank),
    GEFRIERSCHRANK("gefrierschrank", R.string.location_icon_gefrierschrank, R.drawable.ic_loc_gefrierschrank),
    GEFRIERFACH("gefrierfach", R.string.location_icon_gefrierfach, R.drawable.ic_loc_gefrierfach),
    GETRAENKEKUEHLER("getraenkekuehler", R.string.location_icon_getraenkekuehler, R.drawable.ic_loc_getraenkekuehler),
    OBERSCHRANK("oberschrank", R.string.location_icon_oberschrank, R.drawable.ic_loc_oberschrank),
    UNTERSCHRANK("unterschrank", R.string.location_icon_unterschrank, R.drawable.ic_loc_unterschrank),
    NUDELSCHUBLADE("nudelschublade", R.string.location_icon_nudelschublade, R.drawable.ic_loc_nudelschublade),
    WANDREGAL("wandregal", R.string.location_icon_wandregal, R.drawable.ic_loc_wandregal),
    KOMMODE("kommode", R.string.location_icon_kommode, R.drawable.ic_loc_kommode),
    ROLLWAGEN("rollwagen", R.string.location_icon_rollwagen, R.drawable.ic_loc_rollwagen),
    KELLER("keller", R.string.location_icon_keller, R.drawable.ic_loc_keller),
    SPEISEKAMMER("speisekammer", R.string.location_icon_speisekammer, R.drawable.ic_loc_speisekammer),
    GARAGE("garage", R.string.location_icon_garage, R.drawable.ic_loc_garage),
    BUERO("buero", R.string.location_icon_buero, R.drawable.ic_loc_buero),
    BALKON("balkon", R.string.location_icon_balkon, R.drawable.ic_loc_balkon),
    KISTE("kiste", R.string.location_icon_kiste, R.drawable.ic_loc_kiste),
    KARTON("karton", R.string.location_icon_karton, R.drawable.ic_loc_karton),
    GETRAENKEKISTE("getraenkekiste", R.string.location_icon_getraenkekiste, R.drawable.ic_loc_getraenkekiste),
    OBSTSCHALE("obstschale", R.string.location_icon_obstschale, R.drawable.ic_loc_obstschale),
    MEDIZIN("medizin", R.string.location_icon_medizin, R.drawable.ic_loc_medizin),
    HAUSTIER("haustier", R.string.location_icon_haustier, R.drawable.ic_loc_haustier),
    PUTZMITTEL("putzmittel", R.string.location_icon_putzmittel, R.drawable.ic_loc_putzmittel),
    STANDARD(null, R.string.location_icon_standard, R.drawable.ic_loc_standard);

    companion object {
        fun of(key: String?): LocationIcon = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

/** Icon eines Orts neben seinem Namen (rein dekorativ, der Name steht daneben). */
@Composable
fun LocationGlyph(
    icon: LocationIcon,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    Icon(painterResource(icon.drawable), contentDescription = null, modifier = modifier.size(size), tint = tint)
}

private const val PICKER_COLUMNS = 5

/** Icon-Auswahl beim Anlegen/Bearbeiten eines Orts; [selected] und [onSelect] arbeiten mit [LocationIcon.key]. */
@Composable
fun LocationIconPicker(selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    val current = LocationIcon.of(selected)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.locations_icon, stringResource(current.label)),
            style = MaterialTheme.typography.bodyMedium,
            color = VorratTheme.colors.textSecondary,
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LocationIcon.entries.chunked(PICKER_COLUMNS).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { icon -> IconOption(icon, icon == current, { onSelect(icon.key) }, Modifier.weight(1f)) }
                    repeat(PICKER_COLUMNS - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun IconOption(icon: LocationIcon, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = VorratTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val name = stringResource(icon.label)
    Box(
        modifier
            .height(48.dp)
            .clip(shape)
            .background(if (selected) colors.accent else colors.glassStrong)
            .border(1.dp, if (selected) colors.accent else colors.glassBorder, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        LocationGlyph(icon, size = 26.dp, tint = if (selected) colors.onAccent else MaterialTheme.colorScheme.onSurface)
    }
}
