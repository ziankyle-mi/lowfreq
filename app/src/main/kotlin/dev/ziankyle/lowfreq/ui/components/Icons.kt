package dev.ziankyle.lowfreq.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Single uniform thin-stroke vector icon family (Phosphor regular/light geometry, 1.6dp stroke).
 * Zero mixed packs, zero bloated material-icons-extended dependency.
 */
object LowfreqIcons {

    private fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    private val strokeColor = SolidColor(Color.Black)

    val Home: ImageVector by lazy {
        strokeIcon("Home") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 10.5f)
                lineTo(12f, 3.5f)
                lineTo(20.5f, 10.5f)
                moveTo(5.5f, 9.5f)
                verticalLineTo(19.5f)
                arcToRelative(1f, 1f, 0f, false, false, 1f, 1f)
                horizontalLineTo(17.5f)
                arcToRelative(1f, 1f, 0f, false, false, 1f, -1f)
                verticalLineTo(9.5f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11f, 4f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, 14f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, -14f)
                moveTo(16.2f, 16.2f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    val Library: ImageVector by lazy {
        strokeIcon("Library") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 4.5f)
                verticalLineTo(19.5f)
                moveTo(10f, 4.5f)
                verticalLineTo(19.5f)
                moveTo(14.5f, 5f)
                lineTo(19.5f, 19.2f)
            }
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("Play") {
            path(
                fill = strokeColor,
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(7.5f, 5.2f)
                lineTo(19.2f, 12f)
                lineTo(7.5f, 18.8f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        strokeIcon("Pause") {
            path(fill = strokeColor) {
                moveTo(6.8f, 5.2f)
                horizontalLineTo(10.2f)
                verticalLineTo(18.8f)
                horizontalLineTo(6.8f)
                close()
                moveTo(13.8f, 5.2f)
                horizontalLineTo(17.2f)
                verticalLineTo(18.8f)
                horizontalLineTo(13.8f)
                close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        strokeIcon("SkipNext") {
            path(fill = strokeColor) {
                moveTo(5.5f, 5.8f)
                lineTo(14.8f, 12f)
                lineTo(5.5f, 18.2f)
                close()
            }
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(17.8f, 6f)
                verticalLineTo(18f)
            }
        }
    }

    val SkipPrev: ImageVector by lazy {
        strokeIcon("SkipPrev") {
            path(fill = strokeColor) {
                moveTo(18.5f, 5.8f)
                lineTo(9.2f, 12f)
                lineTo(18.5f, 18.2f)
                close()
            }
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6.2f, 6f)
                verticalLineTo(18f)
            }
        }
    }

    val HeartOutline: ImageVector by lazy {
        strokeIcon("HeartOutline") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 19.6f)
                curveTo(12f, 19.6f, 4f, 14.5f, 4f, 9.2f)
                curveTo(4f, 6.5f, 6.1f, 4.5f, 8.6f, 4.5f)
                curveTo(10.2f, 4.5f, 11.4f, 5.4f, 12f, 6.5f)
                curveTo(12.6f, 5.4f, 13.8f, 4.5f, 15.4f, 4.5f)
                curveTo(17.9f, 4.5f, 20f, 6.5f, 20f, 9.2f)
                curveTo(20f, 14.5f, 12f, 19.6f, 12f, 19.6f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        strokeIcon("HeartFilled") {
            path(fill = strokeColor) {
                moveTo(12f, 19.6f)
                curveTo(12f, 19.6f, 4f, 14.5f, 4f, 9.2f)
                curveTo(4f, 6.5f, 6.1f, 4.5f, 8.6f, 4.5f)
                curveTo(10.2f, 4.5f, 11.4f, 5.4f, 12f, 6.5f)
                curveTo(12.6f, 5.4f, 13.8f, 4.5f, 15.4f, 4.5f)
                curveTo(17.9f, 4.5f, 20f, 6.5f, 20f, 9.2f)
                curveTo(20f, 14.5f, 12f, 19.6f, 12f, 19.6f)
                close()
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4.5f)
                verticalLineTo(15.2f)
                moveTo(8f, 11.5f)
                lineTo(12f, 15.5f)
                lineTo(16f, 11.5f)
                moveTo(5f, 19.2f)
                horizontalLineTo(19f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f)
                arcToRelative(8.5f, 8.5f, 0f, true, false, 0f, 17f)
                arcToRelative(8.5f, 8.5f, 0f, true, false, 0f, -17f)
                moveTo(8.5f, 12.2f)
                lineTo(10.9f, 14.6f)
                lineTo(15.8f, 9.7f)
            }
        }
    }

    val Shuffle: ImageVector by lazy {
        strokeIcon("Shuffle") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 7.5f)
                horizontalLineTo(7f)
                lineTo(15.5f, 16.5f)
                horizontalLineTo(20f)
                moveTo(17.5f, 14f)
                lineTo(20.2f, 16.5f)
                lineTo(17.5f, 19f)
                moveTo(3.5f, 16.5f)
                horizontalLineTo(7f)
                lineTo(9.8f, 13.5f)
                moveTo(13.2f, 10f)
                lineTo(15.5f, 7.5f)
                horizontalLineTo(20f)
                moveTo(17.5f, 5f)
                lineTo(20.2f, 7.5f)
                lineTo(17.5f, 10f)
            }
        }
    }

    val Repeat: ImageVector by lazy {
        strokeIcon("Repeat") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(17.5f, 5f)
                lineTo(20f, 7.5f)
                lineTo(17.5f, 10f)
                moveTo(4f, 11.5f)
                verticalLineTo(9.5f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineTo(19.5f)
                moveTo(6.5f, 19f)
                lineTo(4f, 16.5f)
                lineTo(6.5f, 14f)
                moveTo(20f, 12.5f)
                verticalLineTo(14.5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(4.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15f, 5.5f)
                lineTo(8.5f, 12f)
                lineTo(15f, 18.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 5f)
                verticalLineTo(19f)
                moveTo(5f, 12f)
                horizontalLineTo(19f)
            }
        }
    }

    val More: ImageVector by lazy {
        strokeIcon("More") {
            path(fill = strokeColor) {
                moveTo(6f, 12f)
                arcToRelative(1.3f, 1.3f, 0f, true, false, 0.01f, 0f)
                moveTo(12f, 12f)
                arcToRelative(1.3f, 1.3f, 0f, true, false, 0.01f, 0f)
                moveTo(18f, 12f)
                arcToRelative(1.3f, 1.3f, 0f, true, false, 0.01f, 0f)
            }
        }
    }

    val Queue: ImageVector by lazy {
        strokeIcon("Queue") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(4.5f, 12f)
                horizontalLineTo(19.5f)
                moveTo(4.5f, 17f)
                horizontalLineTo(13.5f)
            }
        }
    }

    val Lyrics: ImageVector by lazy {
        strokeIcon("Lyrics") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5f, 6.5f)
                horizontalLineTo(17f)
                moveTo(5f, 11.5f)
                horizontalLineTo(19f)
                moveTo(5f, 16.5f)
                horizontalLineTo(12.5f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        strokeIcon("Sun") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Clean central disc
                moveTo(12f, 8.2f)
                arcToRelative(3.8f, 3.8f, 0f, true, false, 0f, 7.6f)
                arcToRelative(3.8f, 3.8f, 0f, true, false, 0f, -7.6f)
                // 8 crisp architectural rays
                moveTo(12f, 3.2f)
                verticalLineTo(5.1f)
                moveTo(12f, 18.9f)
                verticalLineTo(20.8f)
                moveTo(3.2f, 12f)
                horizontalLineTo(5.1f)
                moveTo(18.9f, 12f)
                horizontalLineTo(20.8f)
                moveTo(5.8f, 5.8f)
                lineTo(7.15f, 7.15f)
                moveTo(16.85f, 16.85f)
                lineTo(18.2f, 18.2f)
                moveTo(18.2f, 5.8f)
                lineTo(16.85f, 7.15f)
                moveTo(7.15f, 16.85f)
                lineTo(5.8f, 18.2f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("Moon") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.6f, 14.3f)
                arcToRelative(7.6f, 7.6f, 0f, true, true, -9.9f, -9.9f)
                arcToRelative(6.1f, 6.1f, 0f, false, false, 9.9f, 9.9f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9.5f, 4.5f)
                horizontalLineTo(14.5f)
                moveTo(7f, 7f)
                lineTo(7.8f, 19f)
                arcToRelative(1.2f, 1.2f, 0f, false, false, 1.2f, 1.1f)
                horizontalLineTo(15f)
                arcToRelative(1.2f, 1.2f, 0f, false, false, 1.2f, -1.1f)
                lineTo(17f, 7f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        strokeIcon("ArrowUp") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 18f)
                verticalLineTo(6f)
                moveTo(7.5f, 10.5f)
                lineTo(12f, 6f)
                lineTo(16.5f, 10.5f)
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        strokeIcon("ArrowDown") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 6f)
                verticalLineTo(18f)
                moveTo(7.5f, 13.5f)
                lineTo(12f, 18f)
                lineTo(16.5f, 13.5f)
            }
        }
    }

    val PlaylistAdd: ImageVector by lazy {
        strokeIcon("PlaylistAdd") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4.5f, 7f)
                horizontalLineTo(15.5f)
                moveTo(4.5f, 12f)
                horizontalLineTo(12.5f)
                moveTo(4.5f, 17f)
                horizontalLineTo(10.5f)
                moveTo(17f, 12.5f)
                verticalLineTo(18.5f)
                moveTo(14f, 15.5f)
                horizontalLineTo(20f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top track + left detent
                moveTo(4f, 6.5f)
                horizontalLineTo(7.2f)
                moveTo(11.8f, 6.5f)
                horizontalLineTo(20f)
                moveTo(9.5f, 4.3f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f)
                // Middle track + right detent
                moveTo(4f, 12f)
                horizontalLineTo(12.2f)
                moveTo(16.8f, 12f)
                horizontalLineTo(20f)
                moveTo(14.5f, 9.8f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f)
                // Bottom track + center-left detent
                moveTo(4f, 17.5f)
                horizontalLineTo(8.7f)
                moveTo(13.3f, 17.5f)
                horizontalLineTo(20f)
                moveTo(11f, 15.3f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(
                stroke = strokeColor,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }
    }
}
