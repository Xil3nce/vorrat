package de.frelina.vorrat.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Feste dunkle Palette ("Glas"-Look). Einzige Stelle mit Hex-Werten – Screens nutzen
 * Material-Farbrollen oder [VorratTheme.colors].
 */
private object Palette {
    val Ink = Color(0xFF0B1B2E)
    val Mid = Color(0xFF0D2536)
    val Teal = Color(0xFF0A2E33)
    val Glow = Color(0xFF14445A)
    val Text = Color(0xFFF2F6F8)
    val TextSecondary = Color(0xFFA9B8C3)
    val TextTertiary = Color(0xFFC9D5DD)
    val Accent = Color(0xFF8BE38A)
    val Warning = Color(0xFFF5B94C)
    val Danger = Color(0xFFFF8A8A)
    val Info = Color(0xFF7FC4FF)
    val Dialog = Color(0xFF17304A)
    val Menu = Color(0xFF132A3C)
    val Sheet = Color(0xFF10263A)
}

/** Winter-Palette: Tannengrün bis Nachtblau, warmes Goldglühen, Frost-Glas, Weihnachtsrot für den Plus-Knopf. */
private object WinterPalette {
    val Ink = Color(0xFF08161A)
    val Pine = Color(0xFF0E2A24)
    val Mid = Color(0xFF0E2328)
    val Night = Color(0xFF0F1B2B)
    val Text = Color(0xFFFFF8EE)
    val TextSecondary = Color(0xFFB9C4BD)
    val TextTertiary = Color(0xFFDCE3DA)
    val Accent = Color(0xFF7FD99A)
    val Warning = Color(0xFFF4BA4E)
    val Danger = Color(0xFFFF8A80)
    val Info = Color(0xFF8FCBF0)
    val Dialog = Color(0xFF163430)
    val Menu = Color(0xFF122B28)
    val Sheet = Color(0xFF102521)
}

/**
 * Farben der Winter-Deko (Eiszapfen, Lichterkette, Schnee, Eisblumen, Rentier-Schweif). Nur im Winter-Design
 * genutzt; einzige Stelle mit diesen Hex-Werten.
 */
object WinterDecorColors {
    val Gold = Color(0xFFE8C27A)
    val WarmWhite = Color(0xFFFFF3D6)
    val ChristmasRed = Color(0xFFC8372D)
    val LampRed = Color(0xFFFF6B5E)
    val LampGreen = Color(0xFF7FE39A)
    val Wire = Color(0xFF2C3B33)
    val IceLight = Color(0xFFF2FAFF)
    val IceMid = Color(0xFFBFE0F2)
    val Frost = Color(0xFFCFE7F5)
    val Snow = Color(0xFFFFFFFF)
    val SnowShade = Color(0xFFD8E9F4)
}

/** Zusatzfarben, die Material 3 nicht als Rolle kennt. */
@Immutable
data class VorratColors(
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    /** Fläche der Glas-Karten. */
    val glass: Color,
    /** Etwas kräftigere Glasfläche (Eingabefelder, Kopf-Buttons). */
    val glassStrong: Color,
    val glassBorder: Color,
    /** Hintergrund-Spur von Ringen und Balken. */
    val track: Color,
    /** Schwebende Navigationsleiste. */
    val bar: Color,
    /** Meldungen (Glas-Pille): fast deckend, damit Text darunter nicht durchscheint. */
    val toast: Color,
    /** Pastellflächen für Produkt-Kacheln und Orte (ohne Bild). */
    val pastels: List<Color>,
    /** Runder Plus-Knopf (AddFab) und sein Symbol. */
    val fab: Color,
    val onFab: Color,
    /** Aktiver Punkt der unteren Navigationsleiste. */
    val navSelected: Color,
    /** Winter-Design aktiv (Deko: Eisblumen, Mütze, Schneehaube). */
    val winter: Boolean = false,
)

private val Colors = VorratColors(
    textSecondary = Palette.TextSecondary,
    textTertiary = Palette.TextTertiary,
    accent = Palette.Accent,
    onAccent = Palette.Ink,
    warning = Palette.Warning,
    danger = Palette.Danger,
    info = Palette.Info,
    glass = Color.White.copy(alpha = 0.06f),
    glassStrong = Color.White.copy(alpha = 0.09f),
    glassBorder = Color.White.copy(alpha = 0.12f),
    track = Color.White.copy(alpha = 0.12f),
    bar = Color(0xE6102233),
    toast = Color(0xF51C3446),
    pastels = listOf(
        Color(0xFFF6E2B3), Color(0xFFCDE7FF), Color(0xFFC8B6FF), Color(0xFF9EE6E0),
        Color(0xFFFFC2B8), Color(0xFFD9F2B4), Color(0xFFF7C8E0),
    ),
    fab = Palette.Accent,
    onFab = Palette.Ink,
    navSelected = Palette.Accent,
)

private val WinterColors = VorratColors(
    textSecondary = WinterPalette.TextSecondary,
    textTertiary = WinterPalette.TextTertiary,
    accent = WinterPalette.Accent,
    onAccent = WinterPalette.Ink,
    warning = WinterPalette.Warning,
    danger = WinterPalette.Danger,
    info = WinterPalette.Info,
    glass = Color.White.copy(alpha = 0.06f),
    glassStrong = Color.White.copy(alpha = 0.09f),
    // Frost-Glas: eisig-heller Rand statt reinem Weiß.
    glassBorder = WinterDecorColors.Frost.copy(alpha = 0.18f),
    track = WinterDecorColors.Frost.copy(alpha = 0.13f),
    bar = Color(0xE60C2120),
    toast = Color(0xF5173430),
    pastels = Colors.pastels,
    fab = WinterDecorColors.ChristmasRed,
    onFab = Color.White,
    navSelected = WinterDecorColors.Gold,
    winter = true,
)

private val LocalVorratColors = staticCompositionLocalOf { Colors }

private fun scheme(
    ink: Color, text: Color, textSecondary: Color, textTertiary: Color, accent: Color, warning: Color, danger: Color,
    dialog: Color, menu: Color, sheet: Color, outline: Color,
) = darkColorScheme(
    primary = accent,
    onPrimary = ink,
    primaryContainer = accent,
    onPrimaryContainer = ink,
    inversePrimary = Color(0xFF2E7D4F),
    secondary = textTertiary,
    onSecondary = ink,
    // Aktive Filter-Pillen: weiß gefüllt, dunkle Schrift.
    secondaryContainer = text,
    onSecondaryContainer = ink,
    tertiary = warning,
    onTertiary = ink,
    tertiaryContainer = Color(0xFF4A3A1E),
    onTertiaryContainer = Color(0xFFFFD58A),
    error = danger,
    onError = ink,
    errorContainer = Color(0xFF4D2329),
    onErrorContainer = Color(0xFFFFC2C2),
    // Hintergrund kommt aus dem Verlauf in [VorratTheme]; Flächen sind darum durchsichtig.
    background = Color.Transparent,
    onBackground = text,
    surface = Color.Transparent,
    onSurface = text,
    surfaceVariant = Color.White.copy(alpha = 0.08f),
    onSurfaceVariant = textSecondary,
    surfaceTint = Color.Transparent,
    inverseSurface = text,
    inverseOnSurface = ink,
    outline = outline.copy(alpha = 0.22f),
    outlineVariant = outline.copy(alpha = 0.12f),
    scrim = Color.Black,
    // Dialoge, Menüs und Sheets liegen über dem Inhalt und brauchen deckende Flächen.
    surfaceBright = dialog,
    surfaceDim = ink,
    surfaceContainerLowest = ink,
    surfaceContainerLow = sheet,
    surfaceContainer = menu,
    surfaceContainerHigh = dialog,
    surfaceContainerHighest = Color.White.copy(alpha = 0.06f),
)

private val Scheme = scheme(
    Palette.Ink, Palette.Text, Palette.TextSecondary, Palette.TextTertiary, Palette.Accent, Palette.Warning,
    Palette.Danger, Palette.Dialog, Palette.Menu, Palette.Sheet, Color.White,
)

private val WinterScheme = scheme(
    WinterPalette.Ink, WinterPalette.Text, WinterPalette.TextSecondary, WinterPalette.TextTertiary,
    WinterPalette.Accent, WinterPalette.Warning, WinterPalette.Danger, WinterPalette.Dialog, WinterPalette.Menu,
    WinterPalette.Sheet, WinterDecorColors.Frost,
)

private val VorratShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    // Chips als Pillen.
    small = RoundedCornerShape(percent = 50),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Nur dunkel: feste Palette, Glas-Flächen über einem Verlauf von Nachtblau nach Petrol.
 * [winter] schaltet auf die Winter-Palette (Tannengrün/Nachtblau mit Goldglühen) um.
 */
@Composable
fun VorratTheme(winter: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalVorratColors provides if (winter) WinterColors else Colors) {
        MaterialTheme(colorScheme = if (winter) WinterScheme else Scheme, shapes = VorratShapes) {
            Box(Modifier.fillMaxSize().vorratBackground(winter)) { content() }
        }
    }
}

object VorratTheme {
    val colors: VorratColors
        @Composable @ReadOnlyComposable get() = LocalVorratColors.current
}

/** Verlauf (170°) mit Schimmer oben rechts; im Winter Tannengrün → Nachtblau mit Kerzenlicht-Glühen von oben. */
fun Modifier.vorratBackground(winter: Boolean = false): Modifier =
    if (winter) winterBackground() else defaultBackground()

private fun Modifier.winterBackground(): Modifier = background(WinterPalette.Night).drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to WinterPalette.Pine, 0.55f to WinterPalette.Mid, 1f to WinterPalette.Night,
            start = Offset(size.width * 0.4f, 0f),
            end = Offset(size.width * 0.6f, size.height),
        ),
    )
    drawRect(
        Brush.radialGradient(
            0f to WinterDecorColors.Gold.copy(alpha = 0.20f),
            0.45f to WinterDecorColors.Gold.copy(alpha = 0.07f),
            1f to WinterDecorColors.Gold.copy(alpha = 0f),
            center = Offset(size.width * 0.5f, -size.width * 0.15f),
            radius = size.width * 1.05f,
        ),
    )
}

private fun Modifier.defaultBackground(): Modifier = background(Palette.Ink).drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to Palette.Ink, 0.6f to Palette.Mid, 1f to Palette.Teal,
            start = Offset(size.width * 0.4f, 0f),
            end = Offset(size.width * 0.6f, size.height),
        ),
    )
    drawRect(
        Brush.radialGradient(
            0f to Palette.Glow, 1f to Palette.Glow.copy(alpha = 0f),
            center = Offset(size.width * 0.85f, 0f),
            radius = size.width * 1.1f,
        ),
    )
}
