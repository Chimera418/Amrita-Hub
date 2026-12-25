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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Glass UI (Non-Material 3) design tokens — Tactile Soft-Glass (iOS 18 / Arc restraint).
 * Curated neutral frosted surfaces subtly tinted by the user's chosen AppThemeStyle,
 * supporting Dark / Light / System modes and AMOLED pure-black mode.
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
    val error: Color,
    val glassHighlight: Color,
    val floatingBarBg: Color
)

object PrecisionRadii {
    val Track = RoundedCornerShape(999.dp)
    val Control = RoundedCornerShape(999.dp)
    val Inner = RoundedCornerShape(14.dp)
    val Card = RoundedCornerShape(20.dp)
    val Panel = RoundedCornerShape(24.dp)
}

object PrecisionType {
    val DotHero = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    )
    val DotLg = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    )
    val DotTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    )
    val HeadlineMd = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    )
    val BodyMd = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val BodySm = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val MonoLg = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    )
    val MonoMd = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    )
    val MonoSm = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    )
    val MonoXs = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
    val LabelXs = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
}

fun buildPrecisionColors(
    style: AppThemeStyle,
    dark: Boolean,
    amoledBlack: Boolean,
    dynamicPrimary: Color
): PrecisionColors {
    val accent = when (style) {
        AppThemeStyle.MIKU_TEAL -> if (dark) Color(0xFF45D0D3) else Color(0xFF007D82)
        AppThemeStyle.AMRITA_CRIMSON -> if (dark) Color(0xFFE53E6B) else Color(0xFFBF0C4F)
        AppThemeStyle.DYNAMIC_YOU -> dynamicPrimary
        AppThemeStyle.CYBER_VIOLET -> if (dark) Color(0xFFA78BFA) else Color(0xFF6D28D9)
        AppThemeStyle.EMERALD_MINT -> if (dark) Color(0xFF34D399) else Color(0xFF047857)
        AppThemeStyle.OCEAN_COBALT -> if (dark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    }
    val onAccent = if (accent.luminance() > 0.45f) Color(0xFF090B10) else Color.White

    return if (dark) {
        PrecisionColors(
            isDark = true,
            surface = if (amoledBlack) Color.Black else Color(0xFF0B0E14),
            onSurface = Color(0xFFF3F5F9),
            surfaceContainer = if (amoledBlack) Color(0xFF10131A) else Color(0xFF141923),
            surfaceRecessed = if (amoledBlack) Color(0xFF090B0F) else Color(0xFF0E121A),
            surfaceElevated = Color(0xFF1C2331),
            onSurfaceMuted = Color(0xFF9BA3B4),
            onSurfaceTertiary = Color(0xFF6B7280),
            outline = Color.White.copy(alpha = 0.09f),
            outlineStrong = Color.White.copy(alpha = 0.16f),
            dotColor = accent.copy(alpha = 0.08f),
            primary = accent,
            onPrimary = onAccent,
            primaryTint = accent.copy(alpha = 0.15f),
            secondary = Color(0xFFF3F5F9),
            onSecondary = Color(0xFF0B0E14),
            safe = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            error = Color(0xFFF87171),
            glassHighlight = Color.White.copy(alpha = 0.11f),
            floatingBarBg = if (amoledBlack) Color(0xEE121620) else Color(0xEE171D29)
        )
    } else {
        PrecisionColors(
            isDark = false,
            surface = Color(0xFFF2F5FA),
            onSurface = Color(0xFF0F172A),
            surfaceContainer = Color(0xF5FFFFFF),
            surfaceRecessed = Color(0xFFE7ECF4),
            surfaceElevated = Color(0xFFFFFFFF),
            onSurfaceMuted = Color(0xFF475569),
            onSurfaceTertiary = Color(0xFF64748B),
            outline = Color(0xFF0F172A).copy(alpha = 0.08f),
            outlineStrong = Color(0xFF0F172A).copy(alpha = 0.15f),
            dotColor = accent.copy(alpha = 0.06f),
            primary = accent,
            onPrimary = onAccent,
            primaryTint = accent.copy(alpha = 0.12f),
            secondary = Color(0xFF0F172A),
            onSecondary = Color.White,
            safe = Color(0xFF15803D),
            warning = Color(0xFFB45309),
            error = Color(0xFFDC2626),
            glassHighlight = Color.White.copy(alpha = 0.85f),
            floatingBarBg = Color(0xF5FFFFFF)
        )
    }
}

val LocalPrecisionColors = staticCompositionLocalOf {
    buildPrecisionColors(
        style = AppThemeStyle.MIKU_TEAL,
        dark = true,
        amoledBlack = false,
        dynamicPrimary = Color(0xFF45D0D3)
    )
}

object PrecisionTheme {
    val colors: PrecisionColors
        @Composable get() = LocalPrecisionColors.current
}

/**
 * Tactile soft-glass surface: translucent frosted fill + subtle top-edge specular light catch + hairline border.
 */
fun Modifier.glassSurface(
    colors: PrecisionColors,
    shape: Shape = PrecisionRadii.Card,
    backgroundColor: Color = colors.surfaceContainer,
    borderColor: Color = colors.outline
): Modifier = this
    .clip(shape)
    .background(backgroundColor)
    .drawBehind {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors.glassHighlight,
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.28f
            )
        )
    }
    .border(1.dp, borderColor, shape)

/**
 * Subtle ambient top-sheen inside hero cards (replaces the old Nothing OS dot-matrix grid).
 */
fun Modifier.dotMatrixBackground(dotColor: Color, stepDp: Dp = 8.dp): Modifier = drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(dotColor, Color.Transparent),
            startY = 0f,
            endY = size.height * 0.65f
        )
    )
}

/**
 * Soft hairline divider between list rows (replaces the old dotted divider).
 */
@Composable
fun PrecisionDottedDivider(
    modifier: Modifier = Modifier,
    color: Color = PrecisionTheme.colors.outline
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(0.75.dp)
            .background(color)
    )
}

/**
 * Subtle full-bleed hairline divider.
 */
@Composable
fun PrecisionHairline(
    modifier: Modifier = Modifier,
    color: Color = PrecisionTheme.colors.outline
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.75.dp)
            .background(color)
    )
}

/**
 * Soft pill status badge (e.g., `Bunk 3`, `Attend 2`, `Safe`).
 */
@Composable
fun PrecisionTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = PrecisionTheme.colors.surfaceRecessed,
    contentColor: Color = PrecisionTheme.colors.onSurface,
    borderColor: Color? = PrecisionTheme.colors.outline,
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
            .padding(horizontal = 10.dp, vertical = 4.dp),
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
 * Circular soft-glass icon button for the top bar (38dp x 38dp).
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
    val bg = if (active) p.primaryTint else p.surfaceContainer
    val border = if (active) p.primary.copy(alpha = 0.5f) else p.outline
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(p.primary)
            )
        }
    }
}

/**
 * Smooth iOS-inspired pill toggle switch (46dp x 26dp).
 */
@Composable
fun PrecisionSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    val trackColor = if (checked) p.primary else p.surfaceRecessed
    val trackBorder = if (checked) p.primary else p.outlineStrong
    val thumbColor = if (checked) p.onPrimary else p.onSurfaceMuted
    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, trackBorder, CircleShape)
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}
