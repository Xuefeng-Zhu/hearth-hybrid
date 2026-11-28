package com.frankzhu.hearthhybrid.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wifi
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
import com.frankzhu.hearthhybrid.ui.theme.EmberColors

@Composable
fun RouteBadgePill(
    badge: String,
    actualSide: ActualSide?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val (bg, fg, icon) = resolveBadgeStyle(badge, actualSide)
    Surface(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = badge,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun PrivateNoteBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = EmberColors.BadgePrivateBg,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = EmberColors.BadgePrivateFg,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = "Private · On device",
                color = EmberColors.BadgePrivateFg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun NetworkStatusChip(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg = if (isOnline) EmberColors.BadgeDeviceBg else EmberColors.BadgeOfflineBg
    val fg = if (isOnline) EmberColors.BadgeDeviceFg else EmberColors.BadgeOfflineFg
    val icon = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff
    val label = if (isOnline) "Online" else "Offline"

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, EmberColors.Border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/**
 * Gemini Nano on-device status chip with an inline Download button when status is DOWNLOADABLE.
 */
@Composable
fun OnDeviceStatusChip(
    status: OnDeviceStatus,
    downloadProgressLabel: String?,
    onDownloadClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, label) = when (status) {
        OnDeviceStatus.AVAILABLE -> Triple(
            EmberColors.BadgeDeviceBg,
            EmberColors.BadgeDeviceFg,
            "Nano: Ready",
        )
        OnDeviceStatus.DOWNLOADABLE -> Triple(
            EmberColors.BadgeRedactedBg,
            EmberColors.BadgeRedactedFg,
            "Nano: Downloadable",
        )
        OnDeviceStatus.DOWNLOADING -> Triple(
            EmberColors.BadgeCloudBg,
            EmberColors.BadgeCloudFg,
            downloadProgressLabel ?: "Nano: Downloading…",
        )
        OnDeviceStatus.UNAVAILABLE -> Triple(
            EmberColors.BadgeOfflineBg,
            EmberColors.BadgeOfflineFg,
            "Nano: Unavailable",
        )
        OnDeviceStatus.UNKNOWN -> Triple(
            EmberColors.SurfaceWarm,
            EmberColors.TextMuted,
            "Nano: Checking…",
        )
    }

    Surface(
        modifier = modifier.clickable(onClick = onRefreshClick),
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, EmberColors.Border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (status == OnDeviceStatus.DOWNLOADING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = fg,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Smartphone,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }

            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelMedium,
            )

            if (status == OnDeviceStatus.DOWNLOADABLE) {
                Spacer(modifier = Modifier.width(2.dp))
                Button(
                    onClick = onDownloadClick,
                    modifier = Modifier.height(26.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmberColors.Ember,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Download",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private fun resolveBadgeStyle(
    badge: String,
    actualSide: ActualSide?,
): Triple<Color, Color, ImageVector> = when {
    actualSide == ActualSide.OFFLINE_FALLBACK || badge == Router.BADGE_OFFLINE_FALLBACK ->
        Triple(EmberColors.BadgeOfflineBg, EmberColors.BadgeOfflineFg, Icons.Rounded.WifiOff)

    actualSide == ActualSide.REDACTED_CLOUD || badge == Router.BADGE_REDACTED_CLOUD ->
        Triple(EmberColors.BadgeRedactedBg, EmberColors.BadgeRedactedFg, Icons.Rounded.Shield)

    actualSide == ActualSide.CLOUD || badge == Router.BADGE_CLOUD ->
        Triple(EmberColors.BadgeCloudBg, EmberColors.BadgeCloudFg, Icons.Rounded.Cloud)

    else ->
        Triple(EmberColors.BadgeDeviceBg, EmberColors.BadgeDeviceFg, Icons.Rounded.Smartphone)
}
