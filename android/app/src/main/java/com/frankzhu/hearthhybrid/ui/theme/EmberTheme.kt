package com.frankzhu.hearthhybrid.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Semantic Hearth palette tokens matching `web/src/style.css` and Hearth's `theme.css`
 * for both light and dark modes.
 */
@Immutable
data class HearthPalette(
    val isDark: Boolean,
    val canvas: Color,
    val paper: Color,
    val sidebar: Color,
    val panelMuted: Color,
    val fieldSurface: Color,
    val codeBg: Color,
    val onSolid: Color,

    val text: Color,
    val secondaryText: Color,
    val muted: Color,
    val statusText: Color,
    val avatarCaption: Color,
    val timelineNumber: Color,

    val accent: Color,
    val accentFill: Color,
    val accentFillHover: Color,
    val accentLight: Color,
    val focus: Color,
    val composerFocus: Color,
    val selectionText: Color,
    val actionText: Color,
    val noticeText: Color,
    val activityDot: Color,
    val navHover: Color,
    val navActive: Color,
    val micBg: Color,

    val border: Color,
    val controlBorder: Color,
    val fieldEdge: Color,
    val fieldBorder: Color,
    val secondaryButtonBorder: Color,
    val promptHoverBorder: Color,

    val faceGlow: Color,

    val connectionDot: Color,
    val badgeDeviceBg: Color,
    val badgeDeviceFg: Color,
    val badgeDeviceBorder: Color,

    val badgeCloudBg: Color,
    val badgeCloudFg: Color,
    val badgeCloudBorder: Color,

    val badgeRedactedBg: Color,
    val badgeRedactedFg: Color,
    val badgeRedactedBorder: Color,

    val badgeOfflineBg: Color,
    val badgeOfflineFg: Color,
    val badgeOfflineBorder: Color,

    val badgePrivateBg: Color,
    val badgePrivateFg: Color,
    val badgePrivateBorder: Color,

    val warningBg: Color,
    val warningFg: Color,
    val warningBorder: Color,

    val dangerBg: Color,
    val dangerFg: Color,
    val dangerBorder: Color,
    val dangerFill: Color,
)

val LightHearthPalette = HearthPalette(
    isDark = false,
    canvas = Color(0xFFFBF9F6),
    paper = Color(0xFFFFFDFC),
    sidebar = Color(0xFFF4EFED),
    panelMuted = Color(0xFFF8F4F2),
    fieldSurface = Color(0xFFFFFFFF),
    codeBg = Color(0xFFF3EDF3),
    onSolid = Color(0xFFFFFFFF),

    text = Color(0xFF271F2C),
    secondaryText = Color(0xFF514257),
    muted = Color(0xFF6E6572),
    statusText = Color(0xFF594C60),
    avatarCaption = Color(0xFF785669),
    timelineNumber = Color(0xFF4D2B59),

    accent = Color(0xFF693E75),
    accentFill = Color(0xFF693E75),
    accentFillHover = Color(0xFF572F63),
    accentLight = Color(0xFFF2E9F3),
    focus = Color(0xFF895296),
    composerFocus = Color(0xFFAA83B3),
    selectionText = Color(0xFF563061),
    actionText = Color(0xFF63376F),
    noticeText = Color(0xFF51305B),
    activityDot = Color(0xFF90609E),
    navHover = Color(0xFFEFE6EE),
    navActive = Color(0xFFEADEEB),
    micBg = Color(0xFFF3EBF2),

    border = Color(0xFFE8E1E7),
    controlBorder = Color(0xFFDFD2DE),
    fieldEdge = Color(0xFF8B758E),
    fieldBorder = Color(0xFFDCD1DB),
    secondaryButtonBorder = Color(0xFFE6D5E9),
    promptHoverBorder = Color(0xFFAF8BB8),

    faceGlow = Color(0x88FFEAD7),

    connectionDot = Color(0xFF538060),
    badgeDeviceBg = Color(0xFFE9F1E9),
    badgeDeviceFg = Color(0xFF305C3D),
    badgeDeviceBorder = Color(0xFFC9DEC9),

    badgeCloudBg = Color(0xFFE7F0FB),
    badgeCloudFg = Color(0xFF245477),
    badgeCloudBorder = Color(0xFFD3E2EF),

    badgeRedactedBg = Color(0xFFF8EEE3),
    badgeRedactedFg = Color(0xFF865023),
    badgeRedactedBorder = Color(0xFFEBD7C0),

    badgeOfflineBg = Color(0xFFEEE8ED),
    badgeOfflineFg = Color(0xFF594C60),
    badgeOfflineBorder = Color(0xFFDCD1DB),

    badgePrivateBg = Color(0xFFF2E9F3),
    badgePrivateFg = Color(0xFF563061),
    badgePrivateBorder = Color(0xFFDFC9E1),

    warningBg = Color(0xFFFFF6E9),
    warningFg = Color(0xFF694518),
    warningBorder = Color(0xFFEEDEC9),

    dangerBg = Color(0xFFFAECEC),
    dangerFg = Color(0xFF894352),
    dangerBorder = Color(0xFFECC9CE),
    dangerFill = Color(0xFFA13749),
)

val DarkHearthPalette = HearthPalette(
    isDark = true,
    canvas = Color(0xFF211B24),
    paper = Color(0xFF2C2431),
    sidebar = Color(0xFF342A39),
    panelMuted = Color(0xFF342A39),
    fieldSurface = Color(0xFF2C2431),
    codeBg = Color(0xFF342A39),
    onSolid = Color(0xFFFFFFFF),

    text = Color(0xFFEEE7EE),
    secondaryText = Color(0xFFC0B2C2),
    muted = Color(0xFFC0B2C2),
    statusText = Color(0xFFC0B2C2),
    avatarCaption = Color(0xFFC0B2C2),
    timelineNumber = Color(0xFFF3E3F7),

    accent = Color(0xFFE0B7EC),
    accentFill = Color(0xFF865D93),
    accentFillHover = Color(0xFF895B99),
    accentLight = Color(0xFF402C49),
    focus = Color(0xFFE0B7EC),
    composerFocus = Color(0xFFE0B7EC),
    selectionText = Color(0xFFE0B7EC),
    actionText = Color(0xFFE0B7EC),
    noticeText = Color(0xFFE0B7EC),
    activityDot = Color(0xFFE0B7EC),
    navHover = Color(0xFF402C49),
    navActive = Color(0xFF402C49),
    micBg = Color(0xFF402C49),

    border = Color(0xFF493B4E),
    controlBorder = Color(0xFFA292AA),
    fieldEdge = Color(0xFFA292AA),
    fieldBorder = Color(0xFFA292AA),
    secondaryButtonBorder = Color(0xFFA292AA),
    promptHoverBorder = Color(0xFFA292AA),

    faceGlow = Color(0x00211B24),

    connectionDot = Color(0xFFA5DEBD),
    badgeDeviceBg = Color(0xFF283C33),
    badgeDeviceFg = Color(0xFFA5DEBD),
    badgeDeviceBorder = Color(0xFF406152),

    badgeCloudBg = Color(0xFF273748),
    badgeCloudFg = Color(0xFFBBDBF7),
    badgeCloudBorder = Color(0xFF486481),

    badgeRedactedBg = Color(0xFF433226),
    badgeRedactedFg = Color(0xFFF0CCAB),
    badgeRedactedBorder = Color(0xFF6F543F),

    badgeOfflineBg = Color(0xFF342A39),
    badgeOfflineFg = Color(0xFFC0B2C2),
    badgeOfflineBorder = Color(0xFF5C4E64),

    badgePrivateBg = Color(0xFF402C49),
    badgePrivateFg = Color(0xFFE0B7EC),
    badgePrivateBorder = Color(0xFF6F517D),

    warningBg = Color(0xFF433226),
    warningFg = Color(0xFFF0CCAB),
    warningBorder = Color(0xFFB49A83),

    dangerBg = Color(0xFF4B2B38),
    dangerFg = Color(0xFFF4B7C4),
    dangerBorder = Color(0xFFCC96A3),
    dangerFill = Color(0xFFA7455B),
)

/**
 * Static Ember mascot tokens from Hearth's `theme.css` (`--ember-*`).
 */
object EmberMascotColors {
    val Base = Color(0xFFF57F4D)
    val Ink = Color(0xFF452B40)
    val Highlight = Color(0xFFFFFADF)
    val Shade = Color(0xFF6B2A57)
    val Rim = Color(0xFFFFF6E4)
    val Wire = Color(0xFF624059)
    val Shadow = Color(0xFF533148)
    val Cheek = Color(0xFFBE4D78)
    val HandFill = Color(0xFFFFF2C9)
    val HandStroke = Color(0xFFFFF2E5)
    val Puff = Color(0xFF85597C)
    val Star = Color(0xFFED9C40)
    val InnerLight = Color(0xFFFFF3D0)
    val Speck = Color(0xFFFFF7D6)
}

private val LocalHearthPalette = staticCompositionLocalOf { LightHearthPalette }

object HearthTheme {
    val colors: HearthPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalHearthPalette.current
}

private val HearthLightColorScheme = lightColorScheme(
    primary = LightHearthPalette.accentFill,
    onPrimary = LightHearthPalette.onSolid,
    primaryContainer = LightHearthPalette.accentLight,
    onPrimaryContainer = LightHearthPalette.selectionText,
    secondary = LightHearthPalette.accent,
    onSecondary = LightHearthPalette.onSolid,
    secondaryContainer = LightHearthPalette.navActive,
    onSecondaryContainer = LightHearthPalette.selectionText,
    tertiary = LightHearthPalette.focus,
    onTertiary = LightHearthPalette.onSolid,
    background = LightHearthPalette.canvas,
    onBackground = LightHearthPalette.text,
    surface = LightHearthPalette.paper,
    onSurface = LightHearthPalette.text,
    surfaceVariant = LightHearthPalette.panelMuted,
    onSurfaceVariant = LightHearthPalette.muted,
    outline = LightHearthPalette.border,
    outlineVariant = LightHearthPalette.controlBorder,
    error = LightHearthPalette.dangerFill,
    onError = LightHearthPalette.onSolid,
    errorContainer = LightHearthPalette.dangerBg,
    onErrorContainer = LightHearthPalette.dangerFg,
)

private val HearthDarkColorScheme = darkColorScheme(
    primary = DarkHearthPalette.accentFill,
    onPrimary = DarkHearthPalette.onSolid,
    primaryContainer = DarkHearthPalette.accentLight,
    onPrimaryContainer = DarkHearthPalette.accent,
    secondary = DarkHearthPalette.accent,
    onSecondary = DarkHearthPalette.canvas,
    secondaryContainer = DarkHearthPalette.navActive,
    onSecondaryContainer = DarkHearthPalette.accent,
    tertiary = DarkHearthPalette.focus,
    onTertiary = DarkHearthPalette.canvas,
    background = DarkHearthPalette.canvas,
    onBackground = DarkHearthPalette.text,
    surface = DarkHearthPalette.paper,
    onSurface = DarkHearthPalette.text,
    surfaceVariant = DarkHearthPalette.panelMuted,
    onSurfaceVariant = DarkHearthPalette.muted,
    outline = DarkHearthPalette.border,
    outlineVariant = DarkHearthPalette.controlBorder,
    error = DarkHearthPalette.dangerFill,
    onError = DarkHearthPalette.onSolid,
    errorContainer = DarkHearthPalette.dangerBg,
    onErrorContainer = DarkHearthPalette.dangerFg,
)

private val HearthTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun EmberTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkHearthPalette else LightHearthPalette
    val colorScheme = if (darkTheme) HearthDarkColorScheme else HearthLightColorScheme

    CompositionLocalProvider(LocalHearthPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HearthTypography,
            content = content,
        )
    }
}
