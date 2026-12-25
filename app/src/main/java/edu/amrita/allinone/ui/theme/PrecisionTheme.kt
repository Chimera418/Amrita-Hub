package edu.amrita.allinone.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Precision (Non-Material 3) design tokens derived from Stitch's Nothing OS / Swiss-tech UI kit.
 * Dynamically adapts its primary accent to any of the app's 6 AppThemeStyle palettes,
 * supports Dark / Light / System modes, and respects AMOLED pure-black mode.
 */
@Immutable
data class PrecisionColors(
    val isDark: Boolean,
    val surface: Color,
    val onSurface: Color,
    val surfaceContainer: Color,
    val surfaceRecessed: Color,
    val surfaceElevated: Color,
    val onSurfaceMuted: Color,
    val onSurfaceTertiary: Color,
    val outline: Color,
    val outlineStrong: Color,
    val dotColor: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryTint: Color,
    val secondary: Color,
    val onSecondary: Color,
    val safe: Color,
    val warning: Color,
    val error: Color
)

object PrecisionRadii {
    val Track = RoundedCornerShape(2.dp)
    val Control = RoundedCornerShape(4.dp)
    val Card = RoundedCornerShape(8.dp)
    val Panel = RoundedCornerShape(10.dp)
}

object PrecisionType {
    val DotHero = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    )
    val DotLg = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    )
    val DotTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.9.sp
    )
    val HeadlineMd = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp
    )
    val BodyMd = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val BodySm = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    val MonoLg = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum"
    )
    val MonoMd = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    )
    val MonoSm = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
    val MonoXs = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum"
    )
    val LabelXs = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.6.sp
    )
}

fun buildPrecisionColors(
    style: AppThemeStyle,
    dark: Boolean,
    amoledBlack: Boolean,
    dynamicPrimary: Color
): PrecisionColors {
    val accent = when (style) {
        AppThemeStyle.MIKU_TEAL -> if (dark) Color(0xFF39C5C8) else Color(0xFF007D82)
        AppThemeStyle.AMRITA_CRIMSON -> Color(0xFFD71921)
        AppThemeStyle.DYNAMIC_YOU -> dynamicPrimary
        AppThemeStyle.CYBER_VIOLET -> if (dark) Color(0xFF8B5CF6) else Color(0xFF6D28D9)
        AppThemeStyle.EMERALD_MINT -> if (dark) Color(0xFF10B981) else Color(0xFF047857)
        AppThemeStyle.OCEAN_COBALT -> if (dark) Color(0xFF3B82F6) else Color(0xFF1D4ED8)
    }
    val onAccent = if (accent.luminance() > 0.45f) Color(0xFF050505) else Color.White

    return if (dark) {
        PrecisionColors(
            isDark = true,
            surface = if (amoledBlack) Color.Black else Color(0xFF050505),
            onSurface = Color(0xFFFAFAFA),
            surfaceContainer = if (amoledBlack) Color(0xFF0B0B0D) else Color(0xFF111113),
            surfaceRecessed = if (amoledBlack) Color(0xFF050507) else Color(0xFF0A0A0C),
            surfaceElevated = Color(0xFF1A1A1E),
            onSurfaceMuted = Color(0xFFA1A1AA),
            onSurfaceTertiary = Color(0xFF71717A),
            outline = Color(0xFF262629),
            outlineStrong = Color(0xFF3F3F46),
            dotColor = Color(0xFF262629),
            primary = accent,
            onPrimary = onAccent,
            primaryTint = accent.copy(alpha = 0.14f),
            secondary = Color(0xFFFFFFFF),
            onSecondary = Color(0xFF050505),
            safe = Color(0xFF22C55E),
            warning = Color(0xFFF59E0B),
            error = Color(0xFFD71921)
        )
    } else {
        PrecisionColors(
            isDark = false,
            surface = Color(0xFFF4F4F2),
            onSurface = Color(0xFF0A0A0C),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceRecessed = Color(0xFFEAEAE6),
            surfaceElevated = Color(0xFFE4E4E0),
            onSurfaceMuted = Color(0xFF52525B),
            onSurfaceTertiary = Color(0xFF71717A),
            outline = Color(0xFFD4D4D0),
            outlineStrong = Color(0xFFA1A1AA),
            dotColor = Color(0xFFD4D4D0),
            primary = accent,
            onPrimary = onAccent,
            primaryTint = accent.copy(alpha = 0.12f),
            secondary = Color(0xFF0A0A0C),
            onSecondary = Color(0xFFFFFFFF),
            safe = Color(0xFF166534),
            warning = Color(0xFFB45309),
            error = Color(0xFFD71921)
        )
    }
}

val LocalPrecisionColors = staticCompositionLocalOf {
    buildPrecisionColors(
        style = AppThemeStyle.MIKU_TEAL,
        dark = true,
        amoledBlack = false,
        dynamicPrimary = Color(0xFF39C5C8)
    )
}

object PrecisionTheme {
    val colors: PrecisionColors
        @Composable get() = LocalPrecisionColors.current
}

/**
 * Draws the subtle 8dp Nothing OS dot-matrix background grid inside telemetry hero cards.
 */
fun Modifier.dotMatrixBackground(dotColor: Color, stepDp: Dp = 8.dp): Modifier = drawBehind {
    val stepPx = stepDp.toPx()
    val radiusPx = 0.85.dp.toPx()
    if (stepPx <= 0f) return@drawBehind
    var y = stepPx * 0.5f
    while (y < size.height) {
        var x = stepPx * 0.5f
        while (x < size.width) {
            drawCircle(color = dotColor, radius = radiusPx, center = Offset(x, y))
            x += stepPx
        }
        y += stepPx
    }
}

/**
 * Crisp 1dp dotted horizontal divider matching Stitch's `divide-dotted divide-outline-strong`.
 */
@Composable
fun PrecisionDottedDivider(
    modifier: Modifier = Modifier,
    color: Color = PrecisionTheme.colors.outlineStrong
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color = color,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f)
                )
            }
    )
}

/**
 * Crisp 1dp solid hairline divider.
 */
@Composable
fun PrecisionHairline(
    modifier: Modifier = Modifier,
    color: Color = PrecisionTheme.colors.outline
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color)
    )
}

/**
 * Compact bordered status badge (e.g., `BUNK 3`, `ATTEND 2`, `SAFE +13`, `75-89%`).
 */
@Composable
fun PrecisionTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = PrecisionTheme.colors.surface,
    contentColor: Color = PrecisionTheme.colors.onSurface,
    borderColor: Color? = PrecisionTheme.colors.outlineStrong,
    dotColor: Color? = null
) {
    val shape = PrecisionRadii.Control
    Row(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .then(
                if (borderColor != null) Modifier.border(BorderStroke(1.dp, borderColor), shape)
                else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = text,
            style = PrecisionType.MonoXs,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Flat square bordered icon button for the Precision top bar (32dp x 32dp).
 */
@Composable
fun PrecisionIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    showDot: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val p = PrecisionTheme.colors
    val shape = PrecisionRadii.Control
    val bg = if (active) p.secondary else p.surface
    val border = if (active) p.secondary else p.outline
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(p.primary)
            )
        }
    }
}

/**
 * Custom Precision toggle switch matching Stitch's flat rectangular switch.
 */
@Composable
fun PrecisionSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    val shape = PrecisionRadii.Control
    Box(
        modifier = modifier
            .width(40.dp)
            .height(22.dp)
            .clip(shape)
            .background(p.surface)
            .border(1.dp, if (checked) p.primary else p.outlineStrong, shape)
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(PrecisionRadii.Track)
                .background(if (checked) p.primary else p.outlineStrong)
        )
    }
}
