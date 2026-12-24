package com.example.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap")
}

data class ThemeColorPreset(
    val name: String,
    val argb: Long,
    val secondaryArgb: Long = argb
)

val themeColorPresets = listOf(
    ThemeColorPreset("Emerald", 0xFF059669, 0xFF34D399),
    ThemeColorPreset("Amethyst", 0xFF7C3AED, 0xFFC084FC),
    ThemeColorPreset("Sunset", 0xFFEA580C, 0xFFFB7185),
    ThemeColorPreset("Ocean", 0xFF0284C7, 0xFF38BDF8),
    ThemeColorPreset("Teal", 0xFF0A7E78, 0xFF2DD4BF),
    ThemeColorPreset("Indigo", 0xFF4F46E5, 0xFF818CF8),
    ThemeColorPreset("Rose", 0xFFE11D48, 0xFFFB7185),
    ThemeColorPreset("Amber", 0xFFD97706, 0xFFFBBF24)
)

enum class UiStyle(
    val key: String,
    val label: String,
    val subtitle: String
) {
    LIQUID_GLASS("liquid_glass", "Liquid Glass", "Kaca reflektif & kilau tepi"),
    AURORA_GRADIENT("aurora_gradient", "Aurora Gradient", "Gradasi aurora hidup & berkilau"),
    MINIMALISM("minimalism", "Minimalism", "Bersih, flat & bebas gradasi"),
    GLASSMORPHISM("glassmorphism", "Glassmorphism", "Frosted veil & tepi kaca putih"),
    CLAYMORPHISM("claymorphism", "Claymorphism", "Kartu lembut 3D pastel timbul");

    companion object {
        fun fromKey(key: String?): UiStyle =
            entries.firstOrNull { it.key == key } ?: LIQUID_GLASS
    }
}

data class LiquidGlassConfig(
    val isDark: Boolean = false,
    val intensity: Float = 0.72f,
    val smoothAnimations: Boolean = true,
    val useCustomAurora: Boolean = false,
    val liteMode: Boolean = false,
    val uiStyle: UiStyle = UiStyle.LIQUID_GLASS
)

val LocalLiquidGlassConfig = staticCompositionLocalOf { LiquidGlassConfig() }

private fun hsvColor(hue: Float, saturation: Float, value: Float): Color {
    val wrappedHue = ((hue % 360f) + 360f) % 360f
    return Color(
        AndroidColor.HSVToColor(
            floatArrayOf(wrappedHue, saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
        )
    )
}

private fun accessibleOnColor(bg: Color): Color {
    return if (bg.luminance() > 0.42f) Color(0xFF0F172A) else Color.White
}

private fun buildCustomColorScheme(seedArgb: Long, darkTheme: Boolean) = run {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(Color(seedArgb).toArgb(), hsv)
    val h = hsv[0]
    val s = hsv[1].coerceIn(0.28f, 0.92f)

    if (darkTheme) {
        val primary = hsvColor(h, (s * 0.65f).coerceIn(0.22f, 0.68f), 0.92f)
        val primaryContainer = hsvColor(h, (s * 0.85f).coerceIn(0.30f, 0.82f), 0.36f)
        val secondary = hsvColor(h + 26f, (s * 0.52f).coerceIn(0.18f, 0.56f), 0.90f)
        val secondaryContainer = hsvColor(h + 26f, (s * 0.72f).coerceIn(0.24f, 0.68f), 0.32f)
        val tertiary = hsvColor(h + 62f, (s * 0.48f).coerceIn(0.18f, 0.55f), 0.90f)
        val tertiaryContainer = hsvColor(h + 62f, (s * 0.68f).coerceIn(0.24f, 0.66f), 0.34f)
        val bg = hsvColor(h, (s * 0.28f).coerceIn(0.06f, 0.22f), 0.09f)
        val surface = hsvColor(h, (s * 0.24f).coerceIn(0.06f, 0.20f), 0.14f)

        darkColorScheme(
            primary = primary,
            onPrimary = accessibleOnColor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = hsvColor(h, (s * 0.25f).coerceIn(0.05f, 0.25f), 0.96f),
            secondary = secondary,
            onSecondary = accessibleOnColor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = hsvColor(h + 26f, 0.16f, 0.95f),
            tertiary = tertiary,
            onTertiary = accessibleOnColor(tertiary),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = hsvColor(h + 62f, 0.16f, 0.95f),
            background = bg,
            onBackground = PearlOnSurfaceDark,
            surface = surface,
            onSurface = PearlOnSurfaceDark,
            surfaceVariant = surface,
            onSurfaceVariant = PearlVariantDark,
            surfaceContainerLowest = hsvColor(h, (s * 0.28f).coerceIn(0.06f, 0.20f), 0.07f),
            surfaceContainerLow = hsvColor(h, (s * 0.25f).coerceIn(0.06f, 0.20f), 0.11f),
            surfaceContainer = surface,
            surfaceContainerHigh = hsvColor(h, (s * 0.22f).coerceIn(0.06f, 0.18f), 0.18f),
            surfaceContainerHighest = hsvColor(h, (s * 0.20f).coerceIn(0.06f, 0.18f), 0.23f),
            outline = hsvColor(h, (s * 0.20f).coerceIn(0.06f, 0.18f), 0.36f),
            outlineVariant = hsvColor(h, (s * 0.18f).coerceIn(0.05f, 0.16f), 0.26f)
        )
    } else {
        val rawPrimary = hsvColor(h, s.coerceIn(0.48f, 0.92f), hsv[2].coerceIn(0.44f, 0.72f))
        val primary = if (rawPrimary.luminance() > 0.25f) {
            hsvColor(h, (s * 1.05f).coerceIn(0.55f, 0.95f), (hsv[2] * 0.70f).coerceIn(0.32f, 0.56f))
        } else {
            rawPrimary
        }
        val primaryContainer = hsvColor(h, (s * 0.24f).coerceIn(0.08f, 0.24f), 0.96f)
        val secondary = hsvColor(h + 26f, (s * 0.82f).coerceIn(0.35f, 0.80f), 0.62f)
        val secondaryContainer = hsvColor(h + 26f, 0.18f, 0.95f)
        val tertiary = hsvColor(h + 62f, (s * 0.72f).coerceIn(0.32f, 0.74f), 0.60f)
        val tertiaryContainer = hsvColor(h + 62f, 0.16f, 0.95f)
        val bg = hsvColor(h, (s * 0.08f).coerceIn(0.02f, 0.07f), 0.97f)
        val surface = hsvColor(h, (s * 0.05f).coerceIn(0.01f, 0.04f), 0.99f)

        lightColorScheme(
            primary = primary,
            onPrimary = accessibleOnColor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = hsvColor(h, (s * 0.90f).coerceIn(0.45f, 0.90f), 0.22f),
            secondary = secondary,
            onSecondary = accessibleOnColor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = hsvColor(h + 26f, 0.80f, 0.24f),
            tertiary = tertiary,
            onTertiary = accessibleOnColor(tertiary),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = hsvColor(h + 62f, 0.76f, 0.24f),
            background = bg,
            onBackground = InkOnSurfaceLight,
            surface = surface,
            onSurface = InkOnSurfaceLight,
            surfaceVariant = surface,
            onSurfaceVariant = InkVariantLight,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsvColor(h, (s * 0.05f).coerceIn(0.01f, 0.04f), 0.97f),
            surfaceContainer = hsvColor(h, (s * 0.07f).coerceIn(0.02f, 0.06f), 0.94f),
            surfaceContainerHigh = hsvColor(h, (s * 0.08f).coerceIn(0.02f, 0.07f), 0.91f),
            surfaceContainerHighest = hsvColor(h, (s * 0.09f).coerceIn(0.02f, 0.08f), 0.88f),
            outline = hsvColor(h, (s * 0.14f).coerceIn(0.04f, 0.12f), 0.72f),
            outlineVariant = hsvColor(h, (s * 0.12f).coerceIn(0.03f, 0.10f), 0.84f)
        )
    }
}

private val HarmoniDarkColorScheme = darkColorScheme(
    primary = MintTealPrimaryDark,
    onPrimary = OnMintTealDark,
    primaryContainer = MintTealContainerDark,
    onPrimaryContainer = OnMintTealContainerDark,
    secondary = SkyCyanSecondaryDark,
    onSecondary = OnSkyCyanDark,
    secondaryContainer = SkyCyanContainerDark,
    onSecondaryContainer = OnSkyCyanContainerDark,
    tertiary = IrisTertiaryDark,
    onTertiary = OnIrisDark,
    tertiaryContainer = IrisContainerDark,
    onTertiaryContainer = OnIrisContainerDark,
    background = ObsidianBackgroundDark,
    onBackground = PearlOnSurfaceDark,
    surface = ObsidianSurfaceDark,
    onSurface = PearlOnSurfaceDark,
    surfaceVariant = ObsidianSurfaceDark,
    onSurfaceVariant = PearlVariantDark,
    surfaceContainerLowest = Color(0xFF050911),
    surfaceContainerLow = Color(0xFF0B1322),
    surfaceContainer = ObsidianSurfaceDark,
    surfaceContainerHigh = Color(0xFF172236),
    surfaceContainerHighest = Color(0xFF223047),
    outline = Color(0xFF475569),
    outlineVariant = OutlineObsidianDark
)

private val HarmoniLightColorScheme = lightColorScheme(
    primary = OceanTealPrimaryLight,
    onPrimary = OnOceanTealLight,
    primaryContainer = OceanTealContainerLight,
    onPrimaryContainer = OnOceanTealContainerLight,
    secondary = SkyCyanSecondaryLight,
    onSecondary = OnSkyCyanLight,
    secondaryContainer = SkyCyanContainerLight,
    onSecondaryContainer = OnSkyCyanContainerLight,
    tertiary = IrisTertiaryLight,
    onTertiary = OnIrisLight,
    tertiaryContainer = IrisContainerLight,
    onTertiaryContainer = OnIrisContainerLight,
    background = MistBackgroundLight,
    onBackground = InkOnSurfaceLight,
    surface = MistSurfaceLight,
    onSurface = InkOnSurfaceLight,
    surfaceVariant = MistSurfaceLight,
    onSurfaceVariant = InkVariantLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F8FB),
    surfaceContainer = Color(0xFFE8F0F6),
    surfaceContainerHigh = Color(0xFFDDE8F0),
    surfaceContainerHighest = Color(0xFFD2E0EA),
    outline = Color(0xFF94A3B8),
    outlineVariant = OutlineMistLight
)

val HarmoniShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun HarmoniTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    useCustomThemeColor: Boolean = false,
    customThemeColor: Long = 0xFF0A7E78,
    glassIntensity: Float = 0.72f,
    smoothAnimations: Boolean = true,
    liteMode: Boolean = false,
    uiStyle: UiStyle = UiStyle.LIQUID_GLASS,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        useCustomThemeColor -> buildCustomColorScheme(customThemeColor, darkTheme)
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> HarmoniDarkColorScheme
        else -> HarmoniLightColorScheme
    }

    val glassConfig = LiquidGlassConfig(
        isDark = darkTheme,
        intensity = if (liteMode) 0f else glassIntensity.coerceIn(0.25f, 1.0f),
        smoothAnimations = if (liteMode) false else smoothAnimations,
        useCustomAurora = useCustomThemeColor,
        liteMode = liteMode,
        uiStyle = uiStyle
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalLiquidGlassConfig provides glassConfig) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HarmoniTypography,
            shapes = HarmoniShapes,
            content = content
        )
    }
}
