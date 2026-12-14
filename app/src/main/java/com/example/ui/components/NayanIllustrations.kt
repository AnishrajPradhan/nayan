package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NayanColors

object NayanMediaAssets {
    const val VISION_MEDICINE_BOTTLE_URL =
        "https://lh3.googleusercontent.com/aida/ALJJyrCF9ErX1qXhsGLkQbjC-CfFoHfY4gCKgzFSVo__wsJokzaRwJ1T34Htip8jUkmlOym2Z7QH7nTVzpG5tRI9PHn79BkNWGRuN0rutjeXwBFYLWJQGsqoNxuyv-pHgq2qKMuaQlKs44V6hbQ4e1oeSgjRhMse_mJyfL4ZmSnlPbgDBbsVETXs1FZb3BIqWy1KkM-3rG1vvgZ6uenaOOwYryMEDUIw1HdugXoqOq1I_BSYf63q3BnmRr3bF_sX00nGClE"

    const val FACE_TRACKING_PREVIEW_URL =
        "https://lh3.googleusercontent.com/aida/ALJJyrDdjcWS5fT8eLYwxLVeZ_gBeNmLKwNaBTGLp9D4MXLgQKBLOzn_t2UZIyI3m3O6pTy0j1ltPUkaqNRODQYDaT6f70ABSptp65GXWrYFRJhFj2gcMfjDeCqZy9COgFQcdi9MUAg1vpdTAYYHinzO9zQSoGoNwAAfPWn99u7aaZa3eXrZjauZ_amTu4E-r-6onS2uniDHRs-0Fg95NR9SxSR6xzSdd-WcbYVVOlbABZ9wUkHvGL8sIYqNLSQXY-lIRQ"

    const val MEMORY_PILL_ORGANIZER_URL =
        "https://lh3.googleusercontent.com/aida/ALJJyrB3OMeTwBrzW2YvOR70vuPflGq-FowbyMXGGM2pTwApblZJexq53sNN8uAdp9Ang5liIqKMf9EzHGhUnWc22rIEyRsdKUHU7_fHyEzHRxVMNHq-PYEgJIjLmcAJ9ATCa1-pa2wEWgUssb77aXY2DbbLzLRT7QJOysTB79jm5oF7zuKkvR2MhrdSciz-azyx-cpKHBxcb5T3zwiQyNvSgUk_zh1TA2cyCngigcZXitbQ8plB7udD0knPP2HFaQjmQQ"
}

/**
 * Custom editorial line-art eye matching Stitch Home Vision card SVG (72x72 viewBox).
 */
@Composable
fun LineArtEyeIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    strokeColor: Color = NayanColors.Primary
) {
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 72f
        val sy = this.size.height / 72f
        val strokeWidth = 1.5f * ((sx + sy) / 2f)

        val eyePath = Path().apply {
            moveTo(10f * sx, 36f * sy)
            cubicTo(16f * sx, 24f * sy, 26f * sx, 18f * sy, 36f * sx, 18f * sy)
            cubicTo(46f * sx, 18f * sy, 56f * sx, 24f * sy, 62f * sx, 36f * sy)
            cubicTo(56f * sx, 48f * sy, 46f * sx, 54f * sy, 36f * sx, 54f * sy)
            cubicTo(26f * sx, 54f * sy, 16f * sx, 48f * sy, 10f * sx, 36f * sy)
            close()
        }
        drawPath(
            path = eyePath,
            color = strokeColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = strokeColor,
            radius = 9f * sx,
            center = Offset(36f * sx, 36f * sy),
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            color = strokeColor,
            radius = 3f * sx,
            center = Offset(36f * sx, 36f * sy)
        )
    }
}

/**
 * Custom editorial line-art face matching Stitch Home Face Control card SVG (72x72 viewBox).
 */
@Composable
fun LineArtFaceIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    strokeColor: Color = NayanColors.Primary
) {
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 72f
        val sy = this.size.height / 72f
        val strokeWidth = 1.5f * ((sx + sy) / 2f)

        drawOval(
            color = strokeColor,
            topLeft = Offset(16f * sx, 11f * sy),
            size = Size(40f * sx, 50f * sy),
            style = Stroke(width = strokeWidth)
        )
        val leftBrow = Path().apply {
            moveTo(25f * sx, 28f * sy)
            cubicTo(27f * sx, 26f * sy, 30f * sx, 26f * sy, 32f * sx, 28f * sy)
        }
        val rightBrow = Path().apply {
            moveTo(40f * sx, 28f * sy)
            cubicTo(42f * sx, 26f * sy, 45f * sx, 26f * sy, 47f * sx, 28f * sy)
        }
        drawPath(leftBrow, color = strokeColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
        drawPath(rightBrow, color = strokeColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))

        drawCircle(color = strokeColor, radius = 2f * sx, center = Offset(28.5f * sx, 34f * sy))
        drawCircle(color = strokeColor, radius = 2f * sx, center = Offset(43.5f * sx, 34f * sy))

        val smile = Path().apply {
            moveTo(29f * sx, 46f * sy)
            cubicTo(32f * sx, 50f * sy, 40f * sx, 50f * sy, 43f * sx, 46f * sy)
        }
        drawPath(smile, color = strokeColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }
}

/**
 * Custom editorial line-art clock matching Stitch Home Memory card SVG (72x72 viewBox).
 */
@Composable
fun LineArtClockIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    strokeColor: Color = NayanColors.Primary
) {
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 72f
        val sy = this.size.height / 72f
        val strokeWidth = 1.5f * ((sx + sy) / 2f)

        drawCircle(
            color = strokeColor,
            radius = 22f * sx,
            center = Offset(36f * sx, 36f * sy),
            style = Stroke(width = strokeWidth)
        )
        val hands = Path().apply {
            moveTo(36f * sx, 22f * sy)
            lineTo(36f * sx, 36f * sy)
            lineTo(45f * sx, 42f * sy)
        }
        drawPath(
            path = hands,
            color = strokeColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(color = strokeColor, radius = 2.5f * sx, center = Offset(36f * sx, 36f * sy))
    }
}

/**
 * Interactive Face Gesture Diagram matching Stitch 8._Face_Control___Gesture_Setup.html (96x96 viewBox).
 * Supports animated brow raise, mouth open, and head tilt preview when "Try it" is active.
 */
@Composable
fun FaceGestureDiagram(
    browLiftProgress: Float,
    mouthOpenProgress: Float,
    headTurnOffset: Float,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 96f
        val sy = this.size.height / 96f
        val baseStroke = 1.5f * ((sx + sy) / 2f)
        val accentStroke = 2.0f * ((sx + sy) / 2f)
        val dx = headTurnOffset * 8f * sx

        // Face oval
        drawOval(
            color = NayanColors.Primary,
            topLeft = Offset(18f * sx + dx * 0.4f, 10f * sy),
            size = Size(60f * sx, 76f * sy),
            style = Stroke(width = baseStroke)
        )

        // Orange eyebrows (raise when previewing)
        val lift = browLiftProgress * 5f * sy
        val leftBrow = Path().apply {
            moveTo(31f * sx + dx, 35f * sy - lift)
            quadraticTo(36f * sx + dx, 31f * sy - lift * 1.4f, 41f * sx + dx, 35f * sy - lift)
        }
        val rightBrow = Path().apply {
            moveTo(55f * sx + dx, 35f * sy - lift)
            quadraticTo(60f * sx + dx, 31f * sy - lift * 1.4f, 65f * sx + dx, 35f * sy - lift)
        }
        drawPath(leftBrow, color = NayanColors.AccentOrange, style = Stroke(width = accentStroke, cap = StrokeCap.Round))
        drawPath(rightBrow, color = NayanColors.AccentOrange, style = Stroke(width = accentStroke, cap = StrokeCap.Round))

        // Eyes
        drawCircle(color = NayanColors.Primary, radius = 2.5f * sx, center = Offset(36f * sx + dx, 43f * sy))
        drawCircle(color = NayanColors.Primary, radius = 2.5f * sx, center = Offset(60f * sx + dx, 43f * sy))

        // Mouth (opens to orange oval when previewing mouth gesture)
        if (mouthOpenProgress > 0.15f) {
            drawOval(
                color = NayanColors.AccentOrange,
                topLeft = Offset(41f * sx + dx, (60f - mouthOpenProgress * 2f) * sy),
                size = Size(14f * sx, (4f + mouthOpenProgress * 8f) * sy),
                style = Stroke(width = accentStroke)
            )
        } else {
            val mouth = Path().apply {
                moveTo(39f * sx + dx, 63f * sy)
                quadraticTo(48f * sx + dx, 69f * sy, 57f * sx + dx, 63f * sy)
            }
            drawPath(mouth, color = NayanColors.Primary, style = Stroke(width = baseStroke, cap = StrokeCap.Round))
        }
    }
}

/**
 * 7-dot orange face landmark overlay matching Stitch 6._Face_Control___Live.html (112x120 viewBox).
 * When live normalized landmarks from ML Kit Face Detection are provided, maps them accurately
 * over the FILL_CENTER front camera feed without aspect-ratio distortion.
 */
@Composable
fun FaceTrackingLandmarkOverlay(
    liveLandmarks: List<com.example.face.NormalizedFacePoint> = emptyList(),
    imageAspectRatio: Float = 0.75f,
    pulseOffset: Float = 0f,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp
) {
    if (liveLandmarks.isNotEmpty()) {
        Canvas(modifier = modifier) {
            val viewW = this.size.width
            val viewH = this.size.height
            if (viewW <= 0f || viewH <= 0f) return@Canvas

            val viewAspect = viewW / viewH
            val safeImgAspect = imageAspectRatio.coerceIn(0.3f, 3.0f)

            val scaledW: Float
            val scaledH: Float
            val offsetX: Float
            val offsetY: Float
            if (viewAspect > safeImgAspect) {
                scaledW = viewW
                scaledH = viewW / safeImgAspect
                offsetX = 0f
                offsetY = (viewH - scaledH) / 2f
            } else {
                scaledH = viewH
                scaledW = viewH * safeImgAspect
                offsetX = (viewW - scaledW) / 2f
                offsetY = 0f
            }

            liveLandmarks.forEach { pt ->
                val cx = offsetX + pt.x * scaledW
                val cy = offsetY + pt.y * scaledH
                if (cx in -12f..(viewW + 12f) && cy in -12f..(viewH + 12f)) {
                    val radiusPx = (if (pt.emphasized) 4.2.dp else 3.3.dp).toPx()
                    drawCircle(color = NayanColors.AccentOrange, radius = radiusPx, center = Offset(cx, cy))
                    drawCircle(
                        color = NayanColors.OnPrimary,
                        radius = radiusPx,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }
            }
        }
    } else {
        Canvas(modifier = modifier.size(size)) {
            val sx = this.size.width / 112f
            val sy = this.size.height / 120f
            val jitterY = pulseOffset * 1.5f * sy

            val points = listOf(
                Triple(34f, 44f, 3f),
                Triple(44f, 44f, 2.5f),
                Triple(68f, 44f, 2.5f),
                Triple(78f, 44f, 3f),
                Triple(44f, 84f, 2.5f),
                Triple(56f, 87f, 3f),
                Triple(68f, 84f, 2.5f)
            )

            points.forEach { (cx, cy, r) ->
                val center = Offset(cx * sx, cy * sy + jitterY)
                drawCircle(color = NayanColors.AccentOrange, radius = r * sx, center = center)
                drawCircle(
                    color = NayanColors.OnPrimary,
                    radius = r * sx,
                    center = center,
                    style = Stroke(width = 1f * sx)
                )
            }
        }
    }
}
