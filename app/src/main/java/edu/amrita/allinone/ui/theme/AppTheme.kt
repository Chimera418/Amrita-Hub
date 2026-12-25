package edu.amrita.allinone.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import edu.amrita.feedbackautomater.ui.theme.AmritaTheme

object MikuBrand {
    val Teal = Color(0xFF39C5C8)
    val TealGlow = Color(0xFF7AF6F2)
    val TealDeep = Color(0xFF00565B)
    val Magenta = Color(0xFFA90050)
    val MagentaDeep = Color(0xFF98033D)
    val MagentaBright = Color(0xFFFF4D9E)
    val DeepSlate = Color(0xFF0B0B10)
    val Canvas = Color(0xFFF7F7F7)
}

val LocalIsMikuTheme = staticCompositionLocalOf { true }
val LocalUiStyle = staticCompositionLocalOf { UiStyle.MATERIAL_3 }

enum class UiStyle(
    val storageKey: String,
    val label: String,
    val subtitle: String
) {
    MATERIAL_3(
        storageKey = "material3",
        label = "Material 3",
        subtitle = "Standard Material Design with drawer"
    ),
    PRECISION(
        storageKey = "precision",
        label = "Glass UI",
        subtitle = "Tactile soft-glass surfaces & floating pill bar"
    );

    companion object {
        fun fromKey(key: String?): UiStyle =
            entries.firstOrNull { it.storageKey == key } ?: MATERIAL_3
    }
}

enum class ThemeMode(
    val storageKey: String,
    val label: String,
    val shortLabel: String
) {
    SYSTEM("system", "System", "SYS"),
    DARK("dark", "Dark", "DARK"),
    LIGHT("light", "Light", "LIGHT");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

enum class AppThemeStyle(
    val storageKey: String,
    val label: String,
    val subtitle: String,
    val primaryPreview: Color,
    val accentPreview: Color
) {
    MIKU_TEAL(
        storageKey = "miku",
        label = "Miku Teal",
        subtitle = "Crisp teal on neutral surfaces",
        primaryPreview = Color(0xFF39C5C8),
        accentPreview = Color(0xFFB5507D)
    ),
    AMRITA_CRIMSON(
        storageKey = "crimson",
        label = "Amrita Crimson",
        subtitle = "Classic maroon palette",
        primaryPreview = Color(0xFFBF0C4F),
        accentPreview = Color(0xFFFFB0C7)
    ),
    DYNAMIC_YOU(
        storageKey = "dynamic",
        label = "Material You",
        subtitle = "Matches phone wallpaper",
        primaryPreview = Color(0xFF6750A4),
        accentPreview = Color(0xFF625B71)
    ),
    CYBER_VIOLET(
        storageKey = "violet",
        label = "Neon Violet",
        subtitle = "Electric purple & orchid",
        primaryPreview = Color(0xFF8B5CF6),
        accentPreview = Color(0xFFE879F9)
    ),
    EMERALD_MINT(
        storageKey = "emerald",
        label = "Emerald Mint",
        subtitle = "Crisp emerald & jade",
        primaryPreview = Color(0xFF10B981),
        accentPreview = Color(0xFF34D399)
    ),
    OCEAN_COBALT(
        storageKey = "cobalt",
        label = "Ocean Cobalt",
        subtitle = "Deep cobalt & sky cyan",
        primaryPreview = Color(0xFF2563EB),
        accentPreview = Color(0xFF38BDF8)
    );

    companion object {
        fun fromKey(key: String?): AppThemeStyle =
            entries.firstOrNull { it.storageKey == key } ?: MIKU_TEAL
    }
}

private val MikuLightScheme = lightColorScheme(
    primary = Color(0xFF007D82),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F3F3),
    onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF8F345C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6DFE9),
    onSecondaryContainer = Color(0xFF360B1E),
    tertiary = Color(0xFF3E6373),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCEBF2),
    onTertiaryContainer = Color(0xFF0F2631),
    background = Color(0xFFFAFAFB),
    onBackground = Color(0xFF16181B),
    surface = Color(0xFFFAFAFB),
    onSurface = Color(0xFF16181B),
    surfaceVariant = Color(0xFFE7EBEE),
    onSurfaceVariant = Color(0xFF4B525A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F6F7),
    surfaceContainer = Color(0xFFEEF1F3),
    surfaceContainerHigh = Color(0xFFE7EBEE),
    surfaceContainerHighest = Color(0xFFE0E5E9),
    outline = Color(0xFF79828A),
    outlineVariant = Color(0xFFD2D8DE),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val MikuDarkScheme = darkColorScheme(
    primary = Color(0xFF39C5C8),
    onPrimary = Color(0xFF002527),
    primaryContainer = Color(0xFF123F42),
    onPrimaryContainer = Color(0xFFC2F2F2),
    secondary = Color(0xFFD98CB0),
    onSecondary = Color(0xFF3D1126),
    secondaryContainer = Color(0xFF532138),
    onSecondaryContainer = Color(0xFFF7DBE7),
    tertiary = Color(0xFF8EC5D6),
    onTertiary = Color(0xFF0E2C36),
    tertiaryContainer = Color(0xFF21424E),
    onTertiaryContainer = Color(0xFFD6EEF5),
    background = Color(0xFF111316),
    onBackground = Color(0xFFE7EAEE),
    surface = Color(0xFF111316),
    onSurface = Color(0xFFE7EAEE),
    surfaceVariant = Color(0xFF242830),
    onSurfaceVariant = Color(0xFFA2ABB5),
    surfaceContainerLowest = Color(0xFF0C0D10),
    surfaceContainerLow = Color(0xFF171A1F),
    surfaceContainer = Color(0xFF1C2026),
    surfaceContainerHigh = Color(0xFF232830),
    surfaceContainerHighest = Color(0xFF2B313B),
    outline = Color(0xFF5B6470),
    outlineVariant = Color(0xFF2C323B),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val VioletLightScheme = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFFA21CAF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFAE8FF),
    onSecondaryContainer = Color(0xFF4A044E),
    background = Color(0xFFFAF8FF),
    onBackground = Color(0xFF1B1528),
    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1B1528),
    surfaceVariant = Color(0xFFE9E2F6),
    onSurfaceVariant = Color(0xFF4C4261),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3EEFC),
    surfaceContainer = Color(0xFFECE5F9),
    surfaceContainerHigh = Color(0xFFE4DBF5),
    surfaceContainerHighest = Color(0xFFDDD1F1),
    outline = Color(0xFF7B6F93),
    outlineVariant = Color(0xFFCFC3E4),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val VioletDarkScheme = darkColorScheme(
    primary = Color(0xFFC4B5FD),
    onPrimary = Color(0xFF2E1065),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFF0ABFC),
    onSecondary = Color(0xFF4A044E),
    secondaryContainer = Color(0xFF701A75),
    onSecondaryContainer = Color(0xFFFAE8FF),
    background = Color(0xFF100E17),
    onBackground = Color(0xFFECE6F8),
    surface = Color(0xFF100E17),
    onSurface = Color(0xFFECE6F8),
    surfaceVariant = Color(0xFF282238),
    onSurfaceVariant = Color(0xFFC5BBD9),
    surfaceContainerLowest = Color(0xFF0A0810),
    surfaceContainerLow = Color(0xFF171422),
    surfaceContainer = Color(0xFF1E1A2C),
    surfaceContainerHigh = Color(0xFF262136),
    surfaceContainerHighest = Color(0xFF302A44),
    outline = Color(0xFF786B94),
    outlineVariant = Color(0xFF3C3354),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val EmeraldLightScheme = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    background = Color(0xFFF4FBF8),
    onBackground = Color(0xFF0D1F19),
    surface = Color(0xFFF4FBF8),
    onSurface = Color(0xFF0D1F19),
    surfaceVariant = Color(0xFFD8EFE6),
    onSurfaceVariant = Color(0xFF365248),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEAF7F1),
    surfaceContainer = Color(0xFFE1F2EB),
    surfaceContainerHigh = Color(0xFFD7ECE3),
    surfaceContainerHighest = Color(0xFFCCE6DB),
    outline = Color(0xFF5D7F72),
    outlineVariant = Color(0xFFB3D5C7),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val EmeraldDarkScheme = darkColorScheme(
    primary = Color(0xFF6EE7B7),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = Color(0xFFCCFBF1),
    background = Color(0xFF0B1210),
    onBackground = Color(0xFFE3F3EC),
    surface = Color(0xFF0B1210),
    onSurface = Color(0xFFE3F3EC),
    surfaceVariant = Color(0xFF1C2D27),
    onSurfaceVariant = Color(0xFFA9C8BC),
    surfaceContainerLowest = Color(0xFF070C0A),
    surfaceContainerLow = Color(0xFF111B18),
    surfaceContainer = Color(0xFF16221E),
    surfaceContainerHigh = Color(0xFF1D2C27),
    surfaceContainerHighest = Color(0xFF253731),
    outline = Color(0xFF4E7568),
    outlineVariant = Color(0xFF244037),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val CobaltLightScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF172554),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF6F9FF),
    onBackground = Color(0xFF10182B),
    surface = Color(0xFFF6F9FF),
    onSurface = Color(0xFF10182B),
    surfaceVariant = Color(0xFFDCE6F7),
    onSurfaceVariant = Color(0xFF3E4C68),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF3FC),
    surfaceContainer = Color(0xFFE5EEFA),
    surfaceContainerHigh = Color(0xFFDCE7F7),
    surfaceContainerHighest = Color(0xFFD2E0F4),
    outline = Color(0xFF627598),
    outlineVariant = Color(0xFFBACAE5),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val CobaltDarkScheme = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF172554),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF0C4A6E),
    secondaryContainer = Color(0xFF075985),
    onSecondaryContainer = Color(0xFFE0F2FE),
    background = Color(0xFF0A0F1A),
    onBackground = Color(0xFFE4ECFA),
    surface = Color(0xFF0A0F1A),
    onSurface = Color(0xFFE4ECFA),
    surfaceVariant = Color(0xFF1C273D),
    onSurfaceVariant = Color(0xFFAEC0DE),
    surfaceContainerLowest = Color(0xFF060911),
    surfaceContainerLow = Color(0xFF111827),
    surfaceContainer = Color(0xFF162033),
    surfaceContainerHigh = Color(0xFF1E2B42),
    surfaceContainerHighest = Color(0xFF273652),
    outline = Color(0xFF526992),
    outlineVariant = Color(0xFF243451),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private fun ColorScheme.toAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0D),
    surfaceContainer = Color(0xFF111116),
    surfaceContainerHigh = Color(0xFF18181F),
    surfaceContainerHighest = Color(0xFF21212A),
    outlineVariant = Color(0xFF282833)
)

@Composable
fun AmritaHubTheme(
    style: AppThemeStyle,
    amoledBlack: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    uiStyle: UiStyle = UiStyle.MATERIAL_3,
    content: @Composable () -> Unit
) {
    val isMiku = style == AppThemeStyle.MIKU_TEAL
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current

    // Keep AmritaTheme outermost so Semantic.colors CompositionLocal is always provided
    AmritaTheme(darkTheme = dark) {
        val baseScheme = when (style) {
            AppThemeStyle.MIKU_TEAL -> if (dark) MikuDarkScheme else MikuLightScheme
            AppThemeStyle.AMRITA_CRIMSON -> MaterialTheme.colorScheme
            AppThemeStyle.DYNAMIC_YOU -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    MaterialTheme.colorScheme
                }
            }
            AppThemeStyle.CYBER_VIOLET -> if (dark) VioletDarkScheme else VioletLightScheme
            AppThemeStyle.EMERALD_MINT -> if (dark) EmeraldDarkScheme else EmeraldLightScheme
            AppThemeStyle.OCEAN_COBALT -> if (dark) CobaltDarkScheme else CobaltLightScheme
        }

        val finalScheme = if (dark && amoledBlack) baseScheme.toAmoledBlack() else baseScheme
        val precisionColors = buildPrecisionColors(
            style = style,
            dark = dark,
            amoledBlack = amoledBlack,
            dynamicPrimary = finalScheme.primary
        )

        CompositionLocalProvider(
            LocalIsMikuTheme provides isMiku,
            LocalUiStyle provides uiStyle,
            LocalPrecisionColors provides precisionColors
        ) {
            MaterialTheme(
                colorScheme = finalScheme,
                typography = Typography(),
                content = content
            )
        }
    }
}
