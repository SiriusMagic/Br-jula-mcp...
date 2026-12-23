package com.zirakusa.brujula.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.zirakusa.brujula.BuildConfig
import com.zirakusa.brujula.R
import com.zirakusa.familia.Familia
import com.zirakusa.familia.FamiliaApp
import com.zirakusa.familia.FamiliaColors
import com.zirakusa.familia.FamiliaHost

/** Ajustes › Temas: follow the phone, always light or always dark. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Ajustes › Color de acento: the heading line, the north triangle, switches and buttons. [ink] is drawn on the accent. */
enum class Accent(val color: Color, val ink: Color) {
    ROJO(Color(0xFFFF3B30), Color(0xFFFFFFFF)),
    NARANJA(Color(0xFFFF5A1F), Color(0xFF111111)),
    AMARILLO(Color(0xFFF5C518), Color(0xFF111111)),
    VERDE(Color(0xFF4CC38A), Color(0xFF111111)),
    AZUL(Color(0xFF4FA3F7), Color(0xFF111111)),
    MORADO(Color(0xFFA78BFA), Color(0xFF111111)),
}

/** Lo de fábrica (y lo que deja «Restablecer personalización»): oscuro grafito con el naranja #FF5A1F. */
object LookDefaults {
    val accent = Accent.NARANJA
    const val AMOLED = false
}

/**
 * The app's colours for one mode. [tick] is the dial's small marks. [ok] says «good» (level, on course, calibrated),
 * [goal] is the «Ir a» arrow and [sun] the sun on the dial: each picked to read on this mode's background.
 */
data class Palette(val background: Color, val card: Color, val raised: Color, val chip: Color, val text: Color, val muted: Color,
    val tick: Color, val light: Boolean, val ok: Color = Color(0xFF3DD68C), val goal: Color = Color(0xFF2EC4B6),
    val sun: Color = Color(0xFFFFC247),
    /** «Alineación»: the disc of the ring (near and far from the light) and the shaded side of the white object. */
    val ground: Color = Color(0xFF23262C), val groundFar: Color = Color(0xFF14161A), val shade: Color = Color(0xFF6F7685))

private val Amoled = Palette(Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFF2A2A2C), Color(0xFF2C2C2E), Color(0xFFF2F2F2),
    Color(0xFF9A9A9E), Color(0xFF6E6E73), light = false)
/** Oscuro (el de fábrica): fondo #0E0F12, superficies #1A1C20 y lecturas en blanco puro. */
private val Dark = Amoled.copy(background = Color(0xFF0E0F12), card = Color(0xFF1A1C20), raised = Color(0xFF22252A),
    chip = Color(0xFF2A2D33), text = Color(0xFFFFFFFF), muted = Color(0xFF8E9199), tick = Color(0xFF5A5D66))
private val Light = Palette(Color(0xFFF5F5F7), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFE9E9EC), Color(0xFF151515),
    Color(0xFF7C7C80), Color(0xFFA8A8AE), light = true, ok = Color(0xFF12855A), goal = Color(0xFF0B7F78), sun = Color(0xFFC98A00),
    ground = Color(0xFFE6E8ED), groundFar = Color(0xFFD3D7DF), shade = Color(0xFF98A0AF))

/**
 * The global theme, like Notas: every screen reads its colours here; they follow Ajustes › Temas (state, so a change
 * repaints at once). Default: dark graphite (#0E0F12, surfaces #1A1C20) with the orange accent #FF5A1F; pure black
 * (AMOLED) and the other accents stay in Ajustes.
 */
object CompassColors {
    var palette by mutableStateOf(Dark); private set
    var chosen: com.zirakusa.brujula.ui.theme.Accent by mutableStateOf(com.zirakusa.brujula.ui.theme.Accent.NARANJA); private set

    val Background get() = palette.background
    val Card get() = palette.card
    val Raised get() = palette.raised
    val Chip get() = palette.chip
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Tick get() = palette.tick
    val Accent: Color get() = Familia.accent(chosen.color)
    val OnAccent: Color get() = Familia.onAccent(chosen.color, chosen.ink)
    val Danger = Color(0xFFFF6B6B)
    /** «Good»: the level, on course, «Brújula calibrada» and the figure-8 of «Calibrar» (the family's mint, darker in light). */
    val Guide get() = palette.ok
    /** The «Ir a» arrow on the dial and the rulers. */
    val Goal get() = palette.goal
    /** The sun on the dial. */
    val Sun get() = palette.sun
    /** Not there yet, in «Alineación» and «Giro»: the same amber as the sun. */
    val Pending get() = palette.sun
    val Ground get() = palette.ground
    val GroundFar get() = palette.groundFar
    val Shade get() = palette.shade
    val isLight get() = palette.light

    /** Changes only what differs, so painting with the same theme never asks for another frame. */
    fun use(dark: Boolean, amoled: Boolean, accent: com.zirakusa.brujula.ui.theme.Accent) {
        val next = if (!dark) Light else if (amoled) Amoled else Dark
        if (palette != next) palette = next
        if (chosen != accent) chosen = accent
    }
}

@Composable fun BrujulaTheme(mode: ThemeMode = ThemeMode.DARK, amoled: Boolean = LookDefaults.AMOLED, accent: Accent = LookDefaults.accent, content: @Composable () -> Unit) {
    Familia.loadOnce(LocalContext.current)
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    CompassColors.use(dark, amoled, accent)
    val c = CompassColors
    val scheme = if (dark) darkColorScheme(primary = c.Accent, onPrimary = c.OnAccent, background = c.Background, surface = c.Raised,
        surfaceContainer = c.Raised, surfaceContainerHigh = c.Raised, onBackground = c.Text, onSurface = c.Text, onSurfaceVariant = c.Muted, error = c.Danger)
    else lightColorScheme(primary = c.Accent, onPrimary = c.OnAccent, background = c.Background, surface = c.Raised,
        surfaceContainer = c.Raised, surfaceContainerHigh = c.Raised, onBackground = c.Text, onSurface = c.Text, onSurfaceVariant = c.Muted, error = c.Danger)
    MaterialTheme(scheme) { CompositionLocalProvider(LocalContentColor provides c.Text) { FamiliaHost(familiaApp(), familiaColors(), content) } }
}

/** This app for the family's shared settings (module `familia`, from Stone): name, version, repository and privacy. */
@Composable private fun familiaApp() = FamiliaApp(stringResource(R.string.app_name), BuildConfig.VERSION_NAME, "SiriusMagic/br-jula-mcp...",
    stringResource(R.string.privacy_text))

/** The app's colours, so the shared pages look like the rest of it. */
@Composable private fun familiaColors() = CompassColors.let { c ->
    FamiliaColors(c.Background, c.Card, c.Chip, c.Text, c.Muted, c.Accent, c.OnAccent, c.Accent, c.Danger, c.isLight)
}
