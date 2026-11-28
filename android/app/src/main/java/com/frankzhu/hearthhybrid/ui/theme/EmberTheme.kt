package com.frankzhu.hearthhybrid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Warm "Ember" color palette matching `web/src/style.css` and `ios/HearthHybrid/Theme/EmberTheme.swift`.
 */
object EmberColors {
    val Background = Color(0xFFFAF6F0)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceWarm = Color(0xFFF5EDE2)
    val CardTint = Color(0xFFFFFDFB)
    val Border = Color(0xFFE6DACB)
    val Text = Color(0xFF271D16)
    val TextMuted = Color(0xFF6F5D50)

    val Ember = Color(0xFFC85A28)
    val EmberDark = Color(0xFFA6461B)
    val EmberSoft = Color(0xFFFCECE3)
    val EmberBorder = Color(0xFFF0CBB5)

    val BadgeDeviceBg = Color(0xFFE6F4EA)
    val BadgeDeviceFg = Color(0xFF1D6A37)
    val BadgeCloudBg = Color(0xFFE7F0FB)
    val BadgeCloudFg = Color(0xFF1C5BA0)
    val BadgeRedactedBg = Color(0xFFFDF0DD)
    val BadgeRedactedFg = Color(0xFF9C4A12)
    val BadgeOfflineBg = Color(0xFFEFEAE4)
    val BadgeOfflineFg = Color(0xFF594B42)
    val BadgePrivateBg = Color(0xFFF2E8F8)
    val BadgePrivateFg = Color(0xFF6B3191)

    val ErrorBg = Color(0xFFFDF0EE)
    val ErrorBorder = Color(0xFFF0C2BC)
    val ErrorFg = Color(0xFFA62B21)
}

private val EmberColorScheme = lightColorScheme(
    primary = EmberColors.Ember,
    onPrimary = Color.White,
    primaryContainer = EmberColors.EmberSoft,
    onPrimaryContainer = EmberColors.EmberDark,
    secondary = EmberColors.TextMuted,
    onSecondary = Color.White,
    secondaryContainer = EmberColors.SurfaceWarm,
    onSecondaryContainer = EmberColors.Text,
    background = EmberColors.Background,
    onBackground = EmberColors.Text,
    surface = EmberColors.Surface,
    onSurface = EmberColors.Text,
    surfaceVariant = EmberColors.SurfaceWarm,
    onSurfaceVariant = EmberColors.TextMuted,
    outline = EmberColors.Border,
    error = EmberColors.ErrorFg,
    errorContainer = EmberColors.ErrorBg,
    onErrorContainer = EmberColors.ErrorFg,
)

private val EmberTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = EmberColors.Text,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = EmberColors.Text,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = EmberColors.Text,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = EmberColors.Text,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun EmberTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EmberColorScheme,
        typography = EmberTypography,
        content = content,
    )
}
