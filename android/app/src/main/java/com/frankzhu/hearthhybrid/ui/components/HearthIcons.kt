package com.frankzhu.hearthhybrid.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp 24x24 1.75dp-stroke line icons ported directly from Hearth's `web/icons.js`
 * so Android tabs, cards, message actions, and composer match Hearth's visual language.
 */
object HearthIcons {

    private fun lineIcon(
        name: String,
        strokeWidth: Float = 1.75f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    val Home: ImageVector by lazy {
        lineIcon("HearthHome") {
            moveTo(3f, 10f)
            lineToRelative(9f, -7f)
            lineToRelative(9f, 7f)
            verticalLineToRelative(10f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
            horizontalLineToRelative(-6f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(7f)
            horizontalLineTo(4f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
            close()
        }
    }

    val HomeSelected: ImageVector by lazy {
        lineIcon("HearthHomeSelected", strokeWidth = 2.15f) {
            moveTo(3f, 10f)
            lineToRelative(9f, -7f)
            lineToRelative(9f, 7f)
            verticalLineToRelative(10f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
            horizontalLineToRelative(-6f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(7f)
            horizontalLineTo(4f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
            close()
        }
    }

    val Message: ImageVector by lazy {
        lineIcon("HearthMessage") {
            moveTo(21f, 11.5f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, -0.9f, 3.8f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, -7.6f, 4.7f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, -3.8f, -0.9f)
            lineTo(3f, 21f)
            lineToRelative(1.9f, -5.7f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, -0.9f, -3.8f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, 4.7f, -7.6f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, 3.8f, -0.9f)
            horizontalLineToRelative(0.5f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, 8f, 8f)
            close()
        }
    }

    val MessageSelected: ImageVector by lazy {
        lineIcon("HearthMessageSelected", strokeWidth = 2.15f) {
            moveTo(21f, 11.5f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, -0.9f, 3.8f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, -7.6f, 4.7f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, -3.8f, -0.9f)
            lineTo(3f, 21f)
            lineToRelative(1.9f, -5.7f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, -0.9f, -3.8f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, 4.7f, -7.6f)
            arcToRelative(8.4f, 8.4f, 0f, false, true, 3.8f, -0.9f)
            horizontalLineToRelative(0.5f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, 8f, 8f)
            close()
        }
    }

    val Bell: ImageVector by lazy {
        lineIcon("HearthBell") {
            moveTo(18f, 8f)
            arcToRelative(6f, 6f, 0f, false, false, -12f, 0f)
            curveToRelative(0f, 7f, -3f, 7f, -3f, 9f)
            horizontalLineToRelative(18f)
            curveToRelative(0f, -2f, -3f, -2f, -3f, -9f)
            moveTo(10f, 21f)
            arcToRelative(2f, 2f, 0f, false, false, 4f, 0f)
        }
    }

    val BellSelected: ImageVector by lazy {
        lineIcon("HearthBellSelected", strokeWidth = 2.15f) {
            moveTo(18f, 8f)
            arcToRelative(6f, 6f, 0f, false, false, -12f, 0f)
            curveToRelative(0f, 7f, -3f, 7f, -3f, 9f)
            horizontalLineToRelative(18f)
            curveToRelative(0f, -2f, -3f, -2f, -3f, -9f)
            moveTo(10f, 21f)
            arcToRelative(2f, 2f, 0f, false, false, 4f, 0f)
        }
    }

    val Book: ImageVector by lazy {
        lineIcon("HearthBook") {
            moveTo(12f, 7f)
            verticalLineToRelative(14f)
            moveTo(12f, 7f)
            curveTo(9f, 4f, 6f, 3f, 2f, 4f)
            verticalLineToRelative(15f)
            curveToRelative(4f, -1f, 7f, 0f, 10f, 2f)
            curveToRelative(3f, -2f, 6f, -3f, 10f, -2f)
            verticalLineTo(4f)
            curveToRelative(-4f, -1f, -7f, 0f, -10f, 3f)
            close()
        }
    }

    val BookSelected: ImageVector by lazy {
        lineIcon("HearthBookSelected", strokeWidth = 2.15f) {
            moveTo(12f, 7f)
            verticalLineToRelative(14f)
            moveTo(12f, 7f)
            curveTo(9f, 4f, 6f, 3f, 2f, 4f)
            verticalLineToRelative(15f)
            curveToRelative(4f, -1f, 7f, 0f, 10f, 2f)
            curveToRelative(3f, -2f, 6f, -3f, 10f, -2f)
            verticalLineTo(4f)
            curveToRelative(-4f, -1f, -7f, 0f, -10f, 3f)
            close()
        }
    }

    val Clock: ImageVector by lazy {
        lineIcon("HearthClock") {
            moveTo(22f, 12f)
            arcToRelative(10f, 10f, 0f, true, true, -20f, 0f)
            arcToRelative(10f, 10f, 0f, false, true, 20f, 0f)
            close()
            moveTo(12f, 6f)
            verticalLineToRelative(6f)
            lineToRelative(4f, 2f)
        }
    }

    val ClockSelected: ImageVector by lazy {
        lineIcon("HearthClockSelected", strokeWidth = 2.15f) {
            moveTo(22f, 12f)
            arcToRelative(10f, 10f, 0f, true, true, -20f, 0f)
            arcToRelative(10f, 10f, 0f, false, true, 20f, 0f)
            close()
            moveTo(12f, 6f)
            verticalLineToRelative(6f)
            lineToRelative(4f, 2f)
        }
    }

    val Search: ImageVector by lazy {
        lineIcon("HearthSearch") {
            moveTo(17.5f, 10.5f)
            arcToRelative(7f, 7f, 0f, true, true, -14f, 0f)
            arcToRelative(7f, 7f, 0f, false, true, 14f, 0f)
            close()
            moveTo(15.5f, 15.5f)
            lineTo(21f, 21f)
        }
    }

    val Paperclip: ImageVector by lazy {
        lineIcon("HearthPaperclip") {
            moveTo(21.4f, 11.6f)
            lineToRelative(-8.5f, 8.5f)
            arcToRelative(6f, 6f, 0f, false, true, -8.5f, -8.5f)
            lineToRelative(9.2f, -9.2f)
            arcToRelative(4f, 4f, 0f, false, true, 5.7f, 5.7f)
            lineToRelative(-9.2f, 9.2f)
            arcToRelative(2f, 2f, 0f, false, true, -2.8f, -2.8f)
            lineToRelative(8.5f, -8.5f)
        }
    }

    val Mic: ImageVector by lazy {
        lineIcon("HearthMic") {
            moveTo(9f, 6f)
            arcToRelative(3f, 3f, 0f, true, true, 6f, 0f)
            verticalLineToRelative(6f)
            arcToRelative(3f, 3f, 0f, true, true, -6f, 0f)
            close()
            moveTo(5f, 10f)
            verticalLineToRelative(2f)
            arcToRelative(7f, 7f, 0f, true, false, 14f, 0f)
            verticalLineToRelative(-2f)
            moveTo(12f, 19f)
            verticalLineToRelative(3f)
        }
    }

    val SendUp: ImageVector by lazy {
        lineIcon("HearthSendUp", strokeWidth = 2.0f) {
            moveTo(12f, 19f)
            verticalLineTo(5f)
            moveTo(5f, 12f)
            lineToRelative(7f, -7f)
            lineToRelative(7f, 7f)
        }
    }

    val Copy: ImageVector by lazy {
        lineIcon("HearthCopy") {
            moveTo(8f, 10f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
            horizontalLineToRelative(10f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
            verticalLineToRelative(10f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
            horizontalLineTo(10f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            close()
            moveTo(4f, 16f)
            horizontalLineTo(3f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
            verticalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
            horizontalLineToRelative(11f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
            verticalLineToRelative(1f)
        }
    }

    val Retry: ImageVector by lazy {
        lineIcon("HearthRetry") {
            moveTo(3f, 12f)
            arcToRelative(9f, 9f, 0f, true, true, 2f, 5.7f)
            moveTo(3f, 12f)
            verticalLineTo(5f)
            moveTo(3f, 12f)
            horizontalLineToRelative(7f)
        }
    }

    val ThumbsUp: ImageVector by lazy {
        lineIcon("HearthThumbsUp") {
            moveTo(7f, 22f)
            horizontalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            verticalLineToRelative(-7f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
            horizontalLineToRelative(3f)
            moveTo(7f, 22f)
            verticalLineTo(11f)
            lineToRelative(5f, -9f)
            arcToRelative(3f, 3f, 0f, false, true, 3f, 3f)
            lineToRelative(-1f, 5f)
            horizontalLineToRelative(5f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, 2.4f)
            lineToRelative(-1.5f, 7f)
            arcToRelative(3f, 3f, 0f, false, true, -2.9f, 2.6f)
            horizontalLineTo(7f)
            close()
        }
    }

    val ThumbsDown: ImageVector by lazy {
        lineIcon("HearthThumbsDown") {
            moveTo(7f, 2f)
            horizontalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
            verticalLineToRelative(7f)
            arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
            horizontalLineToRelative(3f)
            moveTo(7f, 2f)
            verticalLineToRelative(11f)
            lineToRelative(5f, 9f)
            arcToRelative(3f, 3f, 0f, false, false, 3f, -3f)
            lineToRelative(-1f, -5f)
            horizontalLineToRelative(5f)
            arcToRelative(2f, 2f, 0f, false, false, 2f, -2.4f)
            lineToRelative(-1.5f, -7f)
            arcToRelative(3f, 3f, 0f, false, false, -2.9f, -2.6f)
            horizontalLineTo(7f)
            close()
        }
    }

    val Moon: ImageVector by lazy {
        lineIcon("HearthMoon") {
            moveTo(20f, 15f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, -11f, -11f)
            arcToRelative(8.5f, 8.5f, 0f, true, false, 11f, 11f)
            close()
        }
    }

    val Sparkle: ImageVector by lazy {
        lineIcon("HearthSparkle") {
            moveTo(12f, 2f)
            lineToRelative(2.5f, 7.5f)
            lineTo(22f, 12f)
            lineToRelative(-7.5f, 2.5f)
            lineTo(12f, 22f)
            lineToRelative(-2.5f, -7.5f)
            lineTo(2f, 12f)
            lineToRelative(7.5f, -2.5f)
            close()
        }
    }

    val Shield: ImageVector by lazy {
        lineIcon("HearthShield") {
            moveTo(12f, 22f)
            curveToRelative(0f, 0f, 7f, -3f, 7f, -10f)
            verticalLineTo(5f)
            lineToRelative(-7f, -3f)
            lineToRelative(-7f, 3f)
            verticalLineToRelative(7f)
            curveToRelative(0f, 7f, 7f, 10f, 7f, 10f)
            close()
            moveTo(9f, 12f)
            lineToRelative(2f, 2f)
            lineToRelative(4f, -4f)
        }
    }

    val Route: ImageVector by lazy {
        lineIcon("HearthRoute") {
            moveTo(6f, 3f)
            verticalLineToRelative(12f)
            moveTo(18f, 9f)
            verticalLineToRelative(12f)
            moveTo(3f, 6f)
            lineToRelative(3f, -3f)
            lineToRelative(3f, 3f)
            moveTo(15f, 18f)
            lineToRelative(3f, 3f)
            lineToRelative(3f, -3f)
            moveTo(6f, 15f)
            arcToRelative(3f, 3f, 0f, false, false, 3f, 3f)
            horizontalLineToRelative(2f)
            moveTo(18f, 9f)
            arcToRelative(3f, 3f, 0f, false, false, -3f, -3f)
            horizontalLineToRelative(-2f)
        }
    }

    val Activity: ImageVector by lazy {
        lineIcon("HearthActivity") {
            moveTo(3f, 17f)
            lineToRelative(5f, -6f)
            lineToRelative(4f, 3f)
            lineToRelative(7f, -8f)
            moveTo(15f, 6f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(4f)
        }
    }

    val OverflowDots: ImageVector by lazy {
        ImageVector.Builder(
            name = "HearthOverflowDots",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                val r = 1.45f
                for (cx in listOf(6f, 12f, 18f)) {
                    moveTo(cx + r, 12f)
                    arcToRelative(r, r, 0f, true, true, -2f * r, 0f)
                    arcToRelative(r, r, 0f, true, true, 2f * r, 0f)
                    close()
                }
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        lineIcon("HearthCheck", strokeWidth = 2.0f) {
            moveTo(5f, 12f)
            lineToRelative(4f, 4f)
            lineTo(19f, 6f)
        }
    }

    val Menu: ImageVector by lazy {
        lineIcon("HearthMenu") {
            moveTo(4f, 6f)
            horizontalLineTo(20f)
            moveTo(4f, 12f)
            horizontalLineTo(20f)
            moveTo(4f, 18f)
            horizontalLineTo(20f)
        }
    }

    val Close: ImageVector by lazy {
        lineIcon("HearthClose") {
            moveTo(18f, 6f)
            lineTo(6f, 18f)
            moveTo(6f, 6f)
            lineToRelative(12f, 12f)
        }
    }

    val Inbox: ImageVector by lazy {
        lineIcon("HearthInbox") {
            moveTo(22f, 12f)
            horizontalLineToRelative(-6f)
            lineToRelative(-2f, 3f)
            horizontalLineToRelative(-4f)
            lineToRelative(-2f, -3f)
            horizontalLineTo(2f)
            moveTo(5f, 4f)
            horizontalLineToRelative(14f)
            lineToRelative(3f, 8f)
            verticalLineToRelative(6f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
            horizontalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            verticalLineToRelative(-6f)
            close()
        }
    }

    val InboxSelected: ImageVector by lazy {
        lineIcon("HearthInboxSelected", strokeWidth = 2.15f) {
            moveTo(22f, 12f)
            horizontalLineToRelative(-6f)
            lineToRelative(-2f, 3f)
            horizontalLineToRelative(-4f)
            lineToRelative(-2f, -3f)
            horizontalLineTo(2f)
            moveTo(5f, 4f)
            horizontalLineToRelative(14f)
            lineToRelative(3f, 8f)
            verticalLineToRelative(6f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
            horizontalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            verticalLineToRelative(-6f)
            close()
        }
    }

    val Bookmark: ImageVector by lazy {
        lineIcon("HearthBookmark") {
            moveTo(6f, 3f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(18f)
            lineToRelative(-6f, -4f)
            lineToRelative(-6f, 4f)
            close()
        }
    }

    val Files: ImageVector by lazy {
        lineIcon("HearthFiles") {
            moveTo(14.5f, 2f)
            horizontalLineTo(8f)
            arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
            verticalLineToRelative(12f)
            arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
            horizontalLineToRelative(10f)
            arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
            verticalLineTo(7.5f)
            close()
            moveTo(14f, 2f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(6f)
            moveTo(4f, 6f)
            verticalLineToRelative(14f)
            arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
            horizontalLineToRelative(12f)
        }
    }

    val Skill: ImageVector by lazy {
        lineIcon("HearthSkill") {
            moveTo(8f, 3f)
            horizontalLineToRelative(11f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
            verticalLineToRelative(16f)
            horizontalLineTo(8f)
            arcToRelative(3f, 3f, 0f, false, true, -3f, -3f)
            verticalLineTo(6f)
            arcToRelative(3f, 3f, 0f, false, true, 3f, -3f)
            close()
            moveTo(8f, 20f)
            arcToRelative(2f, 2f, 0f, false, true, 0f, -4f)
            horizontalLineToRelative(12f)
            moveTo(9f, 8f)
            horizontalLineToRelative(7f)
            moveTo(9f, 12f)
            horizontalLineToRelative(5f)
        }
    }

    val Globe: ImageVector by lazy {
        lineIcon("HearthGlobe") {
            moveTo(22f, 12f)
            arcToRelative(10f, 10f, 0f, true, true, -20f, 0f)
            arcToRelative(10f, 10f, 0f, false, true, 20f, 0f)
            close()
            moveTo(2f, 12f)
            horizontalLineToRelative(20f)
            moveTo(12f, 2f)
            arcToRelative(15.3f, 15.3f, 0f, false, true, 4f, 10f)
            arcToRelative(15.3f, 15.3f, 0f, false, true, -4f, 10f)
            arcToRelative(15.3f, 15.3f, 0f, false, true, -4f, -10f)
            arcToRelative(15.3f, 15.3f, 0f, false, true, 4f, -10f)
            close()
        }
    }

    val External: ImageVector by lazy {
        lineIcon("HearthExternal") {
            moveTo(13f, 3f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(8f)
            moveTo(21f, 3f)
            lineToRelative(-9f, 9f)
            moveTo(19f, 13f)
            verticalLineToRelative(6f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
            horizontalLineTo(5f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            verticalLineTo(7f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
            horizontalLineToRelative(6f)
        }
    }

    val Mail: ImageVector by lazy {
        lineIcon("HearthMail") {
            moveTo(4f, 5f)
            horizontalLineToRelative(16f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
            verticalLineToRelative(10f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
            horizontalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            verticalLineTo(7f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
            close()
            moveTo(22f, 7f)
            lineToRelative(-10f, 6f)
            lineTo(2f, 7f)
        }
    }

    val Play: ImageVector by lazy {
        lineIcon("HearthPlay") {
            moveTo(8f, 5f)
            verticalLineToRelative(14f)
            lineToRelative(11f, -7f)
            lineToRelative(-11f, -7f)
            close()
        }
    }

    val Repeat: ImageVector by lazy {
        lineIcon("HearthRepeat") {
            moveTo(17f, 2f)
            lineToRelative(4f, 4f)
            lineToRelative(-4f, 4f)
            moveTo(3f, 11f)
            verticalLineToRelative(-1f)
            arcToRelative(4f, 4f, 0f, false, true, 4f, -4f)
            horizontalLineToRelative(14f)
            moveTo(7f, 22f)
            lineToRelative(-4f, -4f)
            lineToRelative(4f, -4f)
            moveTo(21f, 13f)
            verticalLineToRelative(1f)
            arcToRelative(4f, 4f, 0f, false, true, -4f, 4f)
            horizontalLineTo(3f)
        }
    }

    val Sun: ImageVector by lazy {
        lineIcon("HearthSun") {
            moveTo(16f, 12f)
            arcToRelative(4f, 4f, 0f, true, true, -8f, 0f)
            arcToRelative(4f, 4f, 0f, false, true, 8f, 0f)
            close()
            moveTo(12f, 2f)
            verticalLineToRelative(2f)
            moveTo(12f, 20f)
            verticalLineToRelative(2f)
            moveTo(4.9f, 4.9f)
            lineToRelative(1.4f, 1.4f)
            moveTo(17.7f, 17.7f)
            lineToRelative(1.4f, 1.4f)
            moveTo(2f, 12f)
            horizontalLineToRelative(2f)
            moveTo(20f, 12f)
            horizontalLineToRelative(2f)
            moveTo(4.9f, 19.1f)
            lineToRelative(1.4f, -1.4f)
            moveTo(17.7f, 6.3f)
            lineToRelative(1.4f, -1.4f)
        }
    }

    val Cloud: ImageVector by lazy {
        lineIcon("HearthCloud") {
            moveTo(7f, 17f)
            horizontalLineToRelative(10f)
            arcToRelative(4f, 4f, 0f, true, false, -0.7f, -7.9f)
            arcToRelative(5.2f, 5.2f, 0f, false, false, -10f, 2f)
            arcToRelative(3f, 3f, 0f, false, false, 0.7f, 5.9f)
            close()
        }
    }

    val CloudRain: ImageVector by lazy {
        lineIcon("HearthCloudRain") {
            moveTo(7f, 15f)
            horizontalLineToRelative(10f)
            arcToRelative(4f, 4f, 0f, true, false, -0.7f, -7.9f)
            arcToRelative(5.2f, 5.2f, 0f, false, false, -10f, 2f)
            arcToRelative(3f, 3f, 0f, false, false, 0.7f, 5.9f)
            close()
            moveTo(8f, 19f)
            lineToRelative(-1f, 2f)
            moveTo(12f, 19f)
            lineToRelative(-1f, 2f)
            moveTo(16f, 19f)
            lineToRelative(-1f, 2f)
        }
    }

    val Snowflake: ImageVector by lazy {
        lineIcon("HearthSnowflake") {
            moveTo(12f, 2f)
            verticalLineToRelative(20f)
            moveTo(2f, 12f)
            horizontalLineToRelative(20f)
            moveTo(18.5f, 5.5f)
            lineToRelative(-13f, 13f)
            moveTo(5.5f, 5.5f)
            lineToRelative(13f, 13f)
        }
    }

    val Zap: ImageVector by lazy {
        lineIcon("HearthZap") {
            moveTo(13f, 2f)
            lineTo(3f, 14f)
            horizontalLineToRelative(9f)
            lineToRelative(-1f, 8f)
            lineToRelative(10f, -12f)
            horizontalLineToRelative(-9f)
            lineToRelative(1f, -8f)
            close()
        }
    }

    fun forName(name: String?): ImageVector = when (name?.trim()?.lowercase()) {
        "home" -> Home
        "message" -> Message
        "bell" -> Bell
        "book" -> Book
        "clock", "history" -> Clock
        "inbox" -> Inbox
        "mail" -> Mail
        "files" -> Files
        "bookmark" -> Bookmark
        "skill" -> Skill
        "globe" -> Globe
        "external" -> External
        "play" -> Play
        "repeat" -> Repeat
        "sun" -> Sun
        "cloud" -> Cloud
        "cloud-rain" -> CloudRain
        "snowflake" -> Snowflake
        "zap" -> Zap
        "moon" -> Moon
        "shield" -> Shield
        "route" -> Route
        "activity" -> Activity
        "search" -> Search
        else -> Sparkle
    }
}
