package com.frankzhu.hearthhybrid.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.frankzhu.hearthhybrid.ui.theme.EmberMascotColors

enum class EmberPose {
    IDLE,
    THINKING,
    HAPPY,
    CONCERNED,
}

private const val VIEW_W = 230f
private const val VIEW_H = 215f

/**
 * Compose Canvas/Path implementation of the Hearth Ember mascot SVG (`web/src/ember.js`),
 * rendered in the original 230x215 coordinate space using Hearth's `--ember-*` palette.
 */
@Composable
fun EmberMascot(
    modifier: Modifier = Modifier,
    pose: EmberPose = EmberPose.IDLE,
    showGlow: Boolean = true,
) {
    val bodyPath = remember {
        Path().apply {
            moveTo(77f, 161f)
            cubicTo(55f, 147f, 48f, 128f, 53f, 110f)
            relativeCubicTo(5f, -19f, 25f, -30f, 34f, -48f)
            relativeCubicTo(6f, -11f, 6f, -20f, 4f, -28f)
            relativeCubicTo(35f, 13f, 40f, 44f, 39f, 53f)
            relativeCubicTo(11f, -4f, 16f, -12f, 18f, -20f)
            relativeCubicTo(20f, 16f, 32f, 38f, 29f, 60f)
            relativeCubicTo(-3f, 29f, -29f, 46f, -62f, 46f)
            relativeCubicTo(-15f, 0f, -29f, -4f, -38f, -12f)
            close()
        }
    }

    val innerLightPath = remember {
        Path().apply {
            moveTo(84f, 146f)
            relativeCubicTo(-16f, -23f, 7f, -32f, 17f, -53f)
            relativeCubicTo(2f, 13f, 14f, 20f, 27f, 26f)
            relativeCubicTo(13f, 7f, 17f, 19f, 12f, 29f)
            relativeCubicTo(-8f, 18f, -42f, 21f, -56f, -2f)
            close()
        }
    }

    val rimPath = remember {
        Path().apply {
            moveTo(64f, 103f)
            relativeCubicTo(7f, -13f, 25f, -25f, 31f, -38f)
            moveTo(152f, 86f)
            relativeCubicTo(8f, 11f, 12f, 21f, 12f, 32f)
        }
    }

    val smilePath = remember {
        Path().apply {
            moveTo(108f, 130f)
            quadraticTo(114f, 136f, 120f, 130f)
        }
    }

    val happySmilePath = remember {
        Path().apply {
            moveTo(106f, 129f)
            quadraticTo(114f, 138f, 122f, 129f)
        }
    }

    val frownPath = remember {
        Path().apply {
            moveTo(108f, 135f)
            quadraticTo(114f, 128f, 120f, 135f)
        }
    }

    val browsPath = remember {
        Path().apply {
            moveTo(91f, 112f)
            lineTo(101f, 106f)
            moveTo(127f, 106f)
            lineTo(137f, 112f)
        }
    }

    val starsPath = remember {
        Path().apply {
            addSpark(47f, 92f)
            addSpark(179f, 69f)
            addSpark(191f, 124f)
        }
    }

    val mascotTop = remember { lerp(EmberMascotColors.Highlight, EmberMascotColors.Base, 0.48f) }
    val mascotBase = remember { lerp(EmberMascotColors.Shade, EmberMascotColors.Base, 0.82f) }
    val puffColor = remember { lerp(EmberMascotColors.Puff, EmberMascotColors.Base, 0.68f) }

    Canvas(
        modifier = modifier.aspectRatio(VIEW_W / VIEW_H),
    ) {
        val uniformScale = minOf(size.width / VIEW_W, size.height / VIEW_H)
        val offsetX = (size.width - VIEW_W * uniformScale) / 2f
        val offsetY = (size.height - VIEW_H * uniformScale) / 2f

        withTransform({
            translate(left = offsetX, top = offsetY)
            scale(scaleX = uniformScale, scaleY = uniformScale, pivot = Offset.Zero)
        }) {
            if (showGlow) {
                withTransform({
                    scale(scaleX = 111f / 85f, scaleY = 1f, pivot = Offset(114f, 126f))
                }) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                EmberMascotColors.Base.copy(alpha = 0.37f),
                                EmberMascotColors.Base.copy(alpha = 0f),
                            ),
                            center = Offset(114f, 126f),
                            radius = 85f,
                        ),
                        radius = 85f,
                        center = Offset(114f, 126f),
                    )
                }
            }

            // Ground shadow
            drawOval(
                color = EmberMascotColors.Shadow.copy(alpha = 0.12f),
                topLeft = Offset(115f - 51f, 177f - 7f),
                size = Size(102f, 14f),
            )

            // Flame body gradient matching SVG linearGradient x2=".28" y2="1"
            val bodyBrush = Brush.linearGradient(
                0.0f to mascotTop,
                0.52f to EmberMascotColors.Base,
                1.0f to mascotBase,
                start = Offset(48f, 34f),
                end = Offset(85f, 173f),
            )
            drawPath(path = bodyPath, brush = bodyBrush)

            // Inner warm highlight
            val innerBrush = Brush.linearGradient(
                colors = listOf(
                    EmberMascotColors.InnerLight.copy(alpha = 0.62f),
                    EmberMascotColors.InnerLight.copy(alpha = 0f),
                ),
                start = Offset(68f, 169f),
                end = Offset(99f, 93f),
            )
            drawPath(path = innerLightPath, brush = innerBrush)

            // Rim highlight strokes
            drawPath(
                path = rimPath,
                color = EmberMascotColors.Rim.copy(alpha = 0.53f),
                style = Stroke(
                    width = 3f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            // Warm speck
            drawCircle(
                color = EmberMascotColors.Speck.copy(alpha = 0.58f),
                radius = 2f,
                center = Offset(76f, 120f),
            )

            // Cheeks
            drawOval(
                color = EmberMascotColors.Cheek.copy(alpha = 0.33f),
                topLeft = Offset(87f - 7f, 132f - 3.4f),
                size = Size(14f, 6.8f),
            )
            drawOval(
                color = EmberMascotColors.Cheek.copy(alpha = 0.33f),
                topLeft = Offset(141f - 7f, 132f - 3.4f),
                size = Size(14f, 6.8f),
            )

            // Eyes
            val eyeDx = if (pose == EmberPose.THINKING) 3f else 0f
            val eyeDy = if (pose == EmberPose.THINKING) -5f else 0f
            drawOval(
                color = EmberMascotColors.Ink,
                topLeft = Offset(97f + eyeDx - 4.2f, 119f + eyeDy - 5.1f),
                size = Size(8.4f, 10.2f),
            )
            drawOval(
                color = EmberMascotColors.Ink,
                topLeft = Offset(131f + eyeDx - 4.2f, 119f + eyeDy - 5.1f),
                size = Size(8.4f, 10.2f),
            )

            // Expression
            val faceStroke = Stroke(
                width = 2.8f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            when (pose) {
                EmberPose.CONCERNED -> {
                    drawPath(path = browsPath, color = EmberMascotColors.Ink, style = faceStroke)
                    drawPath(path = frownPath, color = EmberMascotColors.Ink, style = faceStroke)
                }
                EmberPose.HAPPY -> {
                    drawPath(path = happySmilePath, color = EmberMascotColors.Ink, style = faceStroke)
                    drawPath(path = starsPath, color = EmberMascotColors.Star)
                }
                EmberPose.THINKING -> {
                    drawPath(path = smilePath, color = EmberMascotColors.Ink, style = faceStroke)
                    drawCircle(color = puffColor, radius = 3.5f, center = Offset(148f, 59f))
                    drawCircle(color = puffColor, radius = 5f, center = Offset(164f, 47f))
                    drawCircle(color = puffColor, radius = 7f, center = Offset(185f, 38f))
                }
                EmberPose.IDLE -> {
                    drawPath(path = smilePath, color = EmberMascotColors.Ink, style = faceStroke)
                }
            }
        }
    }
}

private fun Path.addSpark(x: Float, y: Float) {
    moveTo(x, y - 8f)
    quadraticTo(x, y, x + 8f, y)
    quadraticTo(x, y, x, y + 8f)
    quadraticTo(x, y, x - 8f, y)
    quadraticTo(x, y, x, y - 8f)
    close()
}
