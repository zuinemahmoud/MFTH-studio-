package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Selectable studio color themes for PulseForge.
 * All palettes maintain crisp dark-studio contrast with high-legibility accents.
 */
enum class StudioThemePreset(
    val id: String,
    val label: String,
    val description: String
) {
    CYBER_AMBER("cyber", "Cyber Ambre", "Cyan électrique & ambre néon"),
    SYNTHWAVE("synthwave", "Synthwave", "Magenta néon & or couchant"),
    ACID_MATRIX("acid", "Acid Matrix", "Vert acide & lime laser"),
    TITANIUM_PRO("titanium", "Titanium", "Bleu acier & cuivre studio"),
    OBSIDIAN_RED("obsidian", "Obsidian Rouge", "Carbone profond, rouge studio & or"),
    ARCTIC_ICE("arctic", "Arctique", "Glacier haute clarté & menthe polaire"),
    ROYAL_GOLD("royal_gold", "Or Impérial", "Noir velours, or champagne & émeraude"),
    DEEP_VIOLET("deep_violet", "Nuit Violette", "Indigo profond, lavande & cyan glacial"),
    EMERALD_NOIR("emerald_noir", "Émeraude Noir", "Velours sombre, émeraude studio & cuivre"),
    SUNSET_BRONZE("sunset_bronze", "Bronze Crépuscule", "Anthracite chaud, corail couchant & sable"),
    DAYLIGHT_STUDIO("daylight", "Clair Studio", "Fond clair haute lisibilité pour plein jour");

    companion object {
        fun fromId(id: String?): StudioThemePreset =
            entries.firstOrNull { it.id == id } ?: CYBER_AMBER
    }
}

@Immutable
data class StudioPalette(
    val preset: StudioThemePreset,
    val background: Color,
    val console: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val borderSubtle: Color,
    val primary: Color,
    val primaryDim: Color,
    val secondary: Color,
    val secondaryDim: Color,
    val positive: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val stepEven: Color,
    val stepOdd: Color,
    val isLight: Boolean = false
)

private val CyberPalette = StudioPalette(
    preset = StudioThemePreset.CYBER_AMBER,
    background = DefaultVoidBlack,
    console = DefaultConsoleSlate,
    surface = DefaultRackSurface,
    surfaceElevated = DefaultRackSurfaceElevated,
    border = DefaultRackBorder,
    borderSubtle = DefaultRackBorderSubtle,
    primary = DefaultElectricCyan,
    primaryDim = DefaultElectricCyanDim,
    secondary = DefaultCyberAmber,
    secondaryDim = DefaultCyberAmberDim,
    positive = DefaultNeonMint,
    danger = DefaultNeonCoral,
    textPrimary = DefaultTextPrimary,
    textSecondary = DefaultTextSecondary,
    textMuted = DefaultTextMuted,
    stepEven = DefaultStepInactiveEven,
    stepOdd = DefaultStepInactiveOdd
)

private val SynthwavePalette = StudioPalette(
    preset = StudioThemePreset.SYNTHWAVE,
    background = Color(0xFF0A0614),
    console = Color(0xFF140B24),
    surface = Color(0xFF1C1033),
    surfaceElevated = Color(0xFF281747),
    border = Color(0xFF3E266B),
    borderSubtle = Color(0xFF2B1A4D),
    primary = Color(0xFFFF3CAC),
    primaryDim = Color(0xFF6B1445),
    secondary = Color(0xFFFFB703),
    secondaryDim = Color(0xFF664700),
    positive = Color(0xFF38F9D7),
    danger = Color(0xFFFF4D6D),
    textPrimary = Color(0xFFFAF0FF),
    textSecondary = Color(0xFFC2A8DC),
    textMuted = Color(0xFF7D6399),
    stepEven = Color(0xFF24163D),
    stepOdd = Color(0xFF1A0F2E)
)

private val AcidMatrixPalette = StudioPalette(
    preset = StudioThemePreset.ACID_MATRIX,
    background = Color(0xFF050A07),
    console = Color(0xFF0A140E),
    surface = Color(0xFF101F16),
    surfaceElevated = Color(0xFF182E21),
    border = Color(0xFF264A35),
    borderSubtle = Color(0xFF1B3626),
    primary = Color(0xFF00F57A),
    primaryDim = Color(0xFF005C2E),
    secondary = Color(0xFFC6FF00),
    secondaryDim = Color(0xFF4D6300),
    positive = Color(0xFF00E5FF),
    danger = Color(0xFFFF4A6E),
    textPrimary = Color(0xFFECFFF3),
    textSecondary = Color(0xFF93BEA4),
    textMuted = Color(0xFF567D66),
    stepEven = Color(0xFF15291D),
    stepOdd = Color(0xFF0E1C14)
)

private val TitaniumPalette = StudioPalette(
    preset = StudioThemePreset.TITANIUM_PRO,
    background = Color(0xFF0D1014),
    console = Color(0xFF141920),
    surface = Color(0xFF1B222C),
    surfaceElevated = Color(0xFF252E3B),
    border = Color(0xFF364252),
    borderSubtle = Color(0xFF27313E),
    primary = Color(0xFF58A6FF),
    primaryDim = Color(0xFF1C4373),
    secondary = Color(0xFFF0883E),
    secondaryDim = Color(0xFF663412),
    positive = Color(0xFF3FB950),
    danger = Color(0xFFF85149),
    textPrimary = Color(0xFFF0F6FC),
    textSecondary = Color(0xFFA0AEBD),
    textMuted = Color(0xFF6A7786),
    stepEven = Color(0xFF202833),
    stepOdd = Color(0xFF171D26)
)

private val ObsidianRedPalette = StudioPalette(
    preset = StudioThemePreset.OBSIDIAN_RED,
    background = Color(0xFF0A0607),
    console = Color(0xFF140B0D),
    surface = Color(0xFF1D1014),
    surfaceElevated = Color(0xFF29161B),
    border = Color(0xFF47232C),
    borderSubtle = Color(0xFF30181F),
    primary = Color(0xFFFF3B5C),
    primaryDim = Color(0xFF6B1423),
    secondary = Color(0xFFFFB84D),
    secondaryDim = Color(0xFF664414),
    positive = Color(0xFF2EE6A6),
    danger = Color(0xFFFF5E78),
    textPrimary = Color(0xFFFFF2F4),
    textSecondary = Color(0xFFD1A9B0),
    textMuted = Color(0xFF8C6168),
    stepEven = Color(0xFF241318),
    stepOdd = Color(0xFF190D11)
)

private val ArcticIcePalette = StudioPalette(
    preset = StudioThemePreset.ARCTIC_ICE,
    background = Color(0xFF071018),
    console = Color(0xFF0D1926),
    surface = Color(0xFF132436),
    surfaceElevated = Color(0xFF1B314A),
    border = Color(0xFF2B4B6E),
    borderSubtle = Color(0xFF1E3652),
    primary = Color(0xFF7AD7FF),
    primaryDim = Color(0xFF184A61),
    secondary = Color(0xFF64FFDA),
    secondaryDim = Color(0xFF135243),
    positive = Color(0xFF80FFB3),
    danger = Color(0xFFFF6B8B),
    textPrimary = Color(0xFFF0FAFF),
    textSecondary = Color(0xFFA0C4DA),
    textMuted = Color(0xFF6388A1),
    stepEven = Color(0xFF182C42),
    stepOdd = Color(0xFF112031)
)

private val RoyalGoldPalette = StudioPalette(
    preset = StudioThemePreset.ROYAL_GOLD,
    background = Color(0xFF090806),
    console = Color(0xFF13110C),
    surface = Color(0xFF1C1810),
    surfaceElevated = Color(0xFF282216),
    border = Color(0xFF473B22),
    borderSubtle = Color(0xFF2E2718),
    primary = Color(0xFFFFD166),
    primaryDim = Color(0xFF6B531A),
    secondary = Color(0xFF2DD4BF),
    secondaryDim = Color(0xFF10544B),
    positive = Color(0xFF4ADE80),
    danger = Color(0xFFFB7185),
    textPrimary = Color(0xFFFFFAEB),
    textSecondary = Color(0xFFD6C7A3),
    textMuted = Color(0xFF8C7E5F),
    stepEven = Color(0xFF231E14),
    stepOdd = Color(0xFF17140D)
)

private val DeepVioletPalette = StudioPalette(
    preset = StudioThemePreset.DEEP_VIOLET,
    background = Color(0xFF080712),
    console = Color(0xFF100E24),
    surface = Color(0xFF181533),
    surfaceElevated = Color(0xFF231F4A),
    border = Color(0xFF393275),
    borderSubtle = Color(0xFF25204D),
    primary = Color(0xFFA78BFA),
    primaryDim = Color(0xFF3B2E73),
    secondary = Color(0xFF38BDF8),
    secondaryDim = Color(0xFF124661),
    positive = Color(0xFF34D399),
    danger = Color(0xFFF472B6),
    textPrimary = Color(0xFFF5F3FF),
    textSecondary = Color(0xFFB8B0E6),
    textMuted = Color(0xFF746B9E),
    stepEven = Color(0xFF1E1A40),
    stepOdd = Color(0xFF14122B)
)

private val EmeraldNoirPalette = StudioPalette(
    preset = StudioThemePreset.EMERALD_NOIR,
    background = Color(0xFF060B09),
    console = Color(0xFF0C1512),
    surface = Color(0xFF12211C),
    surfaceElevated = Color(0xFF1A3029),
    border = Color(0xFF284D41),
    borderSubtle = Color(0xFF1C382F),
    primary = Color(0xFF10B981),
    primaryDim = Color(0xFF094D37),
    secondary = Color(0xFFE09F63),
    secondaryDim = Color(0xFF5C3E22),
    positive = Color(0xFF6EE7B7),
    danger = Color(0xFFFB7185),
    textPrimary = Color(0xFFECFDF5),
    textSecondary = Color(0xFF9BC7B6),
    textMuted = Color(0xFF5C8576),
    stepEven = Color(0xFF162922),
    stepOdd = Color(0xFF0F1C18)
)

private val SunsetBronzePalette = StudioPalette(
    preset = StudioThemePreset.SUNSET_BRONZE,
    background = Color(0xFF0D0807),
    console = Color(0xFF170F0D),
    surface = Color(0xFF221613),
    surfaceElevated = Color(0xFF30201B),
    border = Color(0xFF52342B),
    borderSubtle = Color(0xFF3B251E),
    primary = Color(0xFFFF7A59),
    primaryDim = Color(0xFF6E2F1F),
    secondary = Color(0xFFF2C57C),
    secondaryDim = Color(0xFF614C28),
    positive = Color(0xFF4ADE80),
    danger = Color(0xFFFF4D6D),
    textPrimary = Color(0xFFFFF5F2),
    textSecondary = Color(0xFFD6B4AA),
    textMuted = Color(0xFF916E64),
    stepEven = Color(0xFF2B1C18),
    stepOdd = Color(0xFF1E1310)
)

private val DaylightPalette = StudioPalette(
    preset = StudioThemePreset.DAYLIGHT_STUDIO,
    background = Color(0xFFF3F6FA),
    console = Color(0xFFFFFFFF),
    surface = Color(0xFFE7EDF5),
    surfaceElevated = Color(0xFFDCE5F0),
    border = Color(0xFFB4C3D6),
    borderSubtle = Color(0xFFD1DCE9),
    primary = Color(0xFF006D9E),
    primaryDim = Color(0xFFCDE9F6),
    secondary = Color(0xFFA04E00),
    secondaryDim = Color(0xFFFFE4C4),
    positive = Color(0xFF0B6E43),
    danger = Color(0xFFB81D3A),
    textPrimary = Color(0xFF101824),
    textSecondary = Color(0xFF334459),
    textMuted = Color(0xFF4F627A),
    stepEven = Color(0xFFD9E3EF),
    stepOdd = Color(0xFFE7EEF6),
    isLight = true
)

fun paletteForTheme(preset: StudioThemePreset): StudioPalette = when (preset) {
    StudioThemePreset.CYBER_AMBER -> CyberPalette
    StudioThemePreset.SYNTHWAVE -> SynthwavePalette
    StudioThemePreset.ACID_MATRIX -> AcidMatrixPalette
    StudioThemePreset.TITANIUM_PRO -> TitaniumPalette
    StudioThemePreset.OBSIDIAN_RED -> ObsidianRedPalette
    StudioThemePreset.ARCTIC_ICE -> ArcticIcePalette
    StudioThemePreset.ROYAL_GOLD -> RoyalGoldPalette
    StudioThemePreset.DEEP_VIOLET -> DeepVioletPalette
    StudioThemePreset.EMERALD_NOIR -> EmeraldNoirPalette
    StudioThemePreset.SUNSET_BRONZE -> SunsetBronzePalette
    StudioThemePreset.DAYLIGHT_STUDIO -> DaylightPalette
}

internal val ActiveStudioPalette = mutableStateOf(CyberPalette)

fun setActiveStudioPalette(preset: StudioThemePreset) {
    ActiveStudioPalette.value = paletteForTheme(preset)
}

val LocalStudioPalette = staticCompositionLocalOf { CyberPalette }

private fun StudioPalette.toColorScheme(): ColorScheme = if (isLight) {
    lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryDim,
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = secondaryDim,
        onSecondaryContainer = secondary,
        tertiary = positive,
        onTertiary = Color.White,
        background = background,
        onBackground = textPrimary,
        surface = console,
        onSurface = textPrimary,
        surfaceVariant = surface,
        onSurfaceVariant = textSecondary,
        surfaceContainerLow = console,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceElevated,
        outline = border,
        outlineVariant = borderSubtle,
        error = danger,
        onError = Color.White
    )
} else {
    darkColorScheme(
        primary = primary,
        onPrimary = background,
        primaryContainer = primaryDim,
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = background,
        secondaryContainer = secondaryDim,
        onSecondaryContainer = secondary,
        tertiary = positive,
        onTertiary = background,
        background = background,
        onBackground = textPrimary,
        surface = console,
        onSurface = textPrimary,
        surfaceVariant = surface,
        onSurfaceVariant = textSecondary,
        surfaceContainerLow = console,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceElevated,
        outline = border,
        outlineVariant = borderSubtle,
        error = danger,
        onError = background
    )
}

private val PulseForgeShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun PulseForgeTheme(
    themePreset: StudioThemePreset = StudioThemePreset.CYBER_AMBER,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themePreset)
    SideEffect {
        if (ActiveStudioPalette.value != palette) {
            ActiveStudioPalette.value = palette
        }
    }
    CompositionLocalProvider(LocalStudioPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = Typography,
            shapes = PulseForgeShapes,
            content = content
        )
    }
}
