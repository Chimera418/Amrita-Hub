package edu.amrita.allinone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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

enum class AppThemeStyle(val storageKey: String, val label: String, val subtitle: String) {
    MIKU_TEAL("miku", "Miku 01 × Amrita", "Teal #39C5C8 & Magenta #A90050"),
    AMRITA_CRIMSON("crimson", "Amrita Crimson", "Classic maroon palette");

    companion object {
        fun fromKey(key: String?): AppThemeStyle =
            entries.firstOrNull { it.storageKey == key } ?: MIKU_TEAL
    }
}

private val MikuLightScheme = lightColorScheme(
    primary = Color(0xFF008B8E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF4F2),
    onPrimaryContainer = Color(0xFF002021),
    secondary = Color(0xFFA90050),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD8E6),
    onSecondaryContainer = Color(0xFF3E001A),
    tertiary = Color(0xFF39C5C8),
    onTertiary = Color(0xFF002021),
    tertiaryContainer = Color(0xFFC8FAF9),
    onTertiaryContainer = Color(0xFF002021),
    background = Color(0xFFF2FAFA),
    onBackground = Color(0xFF0E1B1D),
    surface = Color(0xFFF2FAFA),
    onSurface = Color(0xFF0E1B1D),
    surfaceVariant = Color(0xFFD3ECEB),
    onSurfaceVariant = Color(0xFF375052),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFE7F5F5),
    surfaceContainer = Color(0xFFDEF0F0),
    surfaceContainerHigh = Color(0xFFD4E9E9),
    surfaceContainerHighest = Color(0xFFC7E2E2),
    outline = Color(0xFF5D7F82),
    outlineVariant = Color(0xFFAAD2D3),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val MikuDarkScheme = darkColorScheme(
    primary = Color(0xFF39C5C8),
    onPrimary = Color(0xFF002325),
    primaryContainer = Color(0xFF004F52),
    onPrimaryContainer = Color(0xFFA2F7F5),
    secondary = Color(0xFFFF5CA8),
    onSecondary = Color(0xFF4D0024),
    secondaryContainer = Color(0xFF82003D),
    onSecondaryContainer = Color(0xFFFFD8E7),
    tertiary = Color(0xFF7AF6F2),
    onTertiary = Color(0xFF003638),
    tertiaryContainer = Color(0xFF004E52),
    onTertiaryContainer = Color(0xFFC2FDFB),
    background = Color(0xFF0B0B10),
    onBackground = Color(0xFFE6F4F5),
    surface = Color(0xFF0B0B10),
    onSurface = Color(0xFFE6F4F5),
    surfaceVariant = Color(0xFF1D2D34),
    onSurfaceVariant = Color(0xFF9EC3C6),
    surfaceContainerLowest = Color(0xFF07070B),
    surfaceContainerLow = Color(0xFF12141D),
    surfaceContainer = Color(0xFF171A25),
    surfaceContainerHigh = Color(0xFF1E2330),
    surfaceContainerHighest = Color(0xFF272D3D),
    outline = Color(0xFF3F6A6E),
    outlineVariant = Color(0xFF1F3B40),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun AmritaHubTheme(
    style: AppThemeStyle,
    content: @Composable () -> Unit
) {
    val isMiku = style == AppThemeStyle.MIKU_TEAL
    // Keep AmritaTheme outermost so Semantic.colors CompositionLocal is always provided
    AmritaTheme {
        CompositionLocalProvider(LocalIsMikuTheme provides isMiku) {
            if (isMiku) {
                val dark = isSystemInDarkTheme()
                MaterialTheme(
                    colorScheme = if (dark) MikuDarkScheme else MikuLightScheme,
                    typography = Typography(),
                    content = content
                )
            } else {
                content()
            }
        }
    }
}
