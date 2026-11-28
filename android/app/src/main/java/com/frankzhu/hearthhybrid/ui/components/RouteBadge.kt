package com.frankzhu.hearthhybrid.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frankzhu.hearthhybrid.ai.OnDeviceStatus
import com.frankzhu.hearthhybrid.core.ActualSide
import com.frankzhu.hearthhybrid.core.Router
import com.frankzhu.hearthhybrid.ui.theme.HearthPalette
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

private data class BadgeStyle(
    val bg: Color,
    val fg: Color,
    val border: Color,
    val icon: ImageVector,
)

@Composable
fun RouteBadgePill(
    badge: String,
    actualSide: ActualSide?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val style = resolveBadgeStyle(badge, actualSide, HearthTheme.colors)
    Surface(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        color = style.bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, style.border),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 9.dp,
                vertical = if (compact) 2.dp else 3.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
        ) {
            Icon(
                imageVector = style.icon,
                contentDescription = null,
                tint = style.fg,
                modifier = Modifier.size(if (compact) 11.dp else 12.dp),
            )
            Text(
                text = badge,
                color = style.fg,
                style = MaterialTheme.typography.labelSmall,
                fontSize = if (compact) 10.5.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun PrivateNoteBadge(modifier: Modifier = Modifier) {
    val colors = HearthTheme.colors
    Surface(
        modifier = modifier,
        color = colors.badgePrivateBg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.badgePrivateBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.badgePrivateFg,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = "Private · On device",
                color = colors.badgePrivateFg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun NetworkStatusChip(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = HearthTheme.colors
    val bg = if (isOnline) colors.badgeDeviceBg else colors.dangerBg
    val fg = if (isOnline) colors.badgeDeviceFg else colors.dangerFg
    val border = if (isOnline) colors.badgeDeviceBorder else colors.dangerBorder
    val label = if (isOnline) "Online" else "Offline"

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color = fg, shape = CircleShape),
            )
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Gemini Nano on-device status chip styled like Hearth's web `.status-chip`,
 * with an inline plum Download button when status is DOWNLOADABLE.
 */
@Composable
fun OnDeviceStatusChip(
    status: OnDeviceStatus,
    downloadProgressLabel: String?,
    onDownloadClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HearthTheme.colors
    val (bg, fg, border) = when (status) {
        OnDeviceStatus.AVAILABLE -> Triple(
            colors.badgeDeviceBg,
            colors.badgeDeviceFg,
            colors.badgeDeviceBorder,
        )
        OnDeviceStatus.DOWNLOADABLE -> Triple(
            colors.badgeRedactedBg,
            colors.badgeRedactedFg,
            colors.badgeRedactedBorder,
        )
        OnDeviceStatus.DOWNLOADING -> Triple(
            colors.badgeCloudBg,
            colors.badgeCloudFg,
            colors.badgeCloudBorder,
        )
        OnDeviceStatus.UNAVAILABLE -> Triple(
            colors.badgeRedactedBg,
            colors.badgeRedactedFg,
            colors.badgeRedactedBorder,
        )
        OnDeviceStatus.UNKNOWN -> Triple(
            colors.paper,
            colors.statusText,
            colors.border,
        )
    }
    val label = when (status) {
        OnDeviceStatus.AVAILABLE -> "Nano ready"
        OnDeviceStatus.DOWNLOADABLE -> "Nano"
        OnDeviceStatus.DOWNLOADING -> downloadProgressLabel ?: "Nano…"
        OnDeviceStatus.UNAVAILABLE -> "Nano off"
        OnDeviceStatus.UNKNOWN -> "Nano…"
    }

    Surface(
        modifier = modifier.clickable(onClick = onRefreshClick),
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (status == OnDeviceStatus.DOWNLOADING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.6.dp,
                    color = fg,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(color = fg, shape = CircleShape),
                )
            }

            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )

            if (status == OnDeviceStatus.DOWNLOADABLE) {
                Spacer(modifier = Modifier.width(2.dp))
                Button(
                    onClick = onDownloadClick,
                    modifier = Modifier.height(20.dp),
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentFill,
                        contentColor = colors.onSolid,
                    ),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "Get",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private fun resolveBadgeStyle(
    badge: String,
    actualSide: ActualSide?,
    colors: HearthPalette,
): BadgeStyle = when {
    actualSide == ActualSide.OFFLINE_FALLBACK || badge == Router.BADGE_OFFLINE_FALLBACK ->
        BadgeStyle(
            bg = colors.badgeOfflineBg,
            fg = colors.badgeOfflineFg,
            border = colors.badgeOfflineBorder,
            icon = Icons.Rounded.WifiOff,
        )

    actualSide == ActualSide.REDACTED_CLOUD || badge == Router.BADGE_REDACTED_CLOUD ->
        BadgeStyle(
            bg = colors.badgeRedactedBg,
            fg = colors.badgeRedactedFg,
            border = colors.badgeRedactedBorder,
            icon = Icons.Rounded.Shield,
        )

    actualSide == ActualSide.CLOUD || badge == Router.BADGE_CLOUD ->
        BadgeStyle(
            bg = colors.badgeCloudBg,
            fg = colors.badgeCloudFg,
            border = colors.badgeCloudBorder,
            icon = Icons.Rounded.Cloud,
        )

    else ->
        BadgeStyle(
            bg = colors.badgeDeviceBg,
            fg = colors.badgeDeviceFg,
            border = colors.badgeDeviceBorder,
            icon = Icons.Rounded.Smartphone,
        )
}
