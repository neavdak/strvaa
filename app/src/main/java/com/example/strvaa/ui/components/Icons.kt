package com.example.strvaa.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object StrvaaIcons {

    val Route: ImageVector by lazy {
        strokeIcon("Route") {
            circle(6f, 18f, 2.5f)
            circle(18f, 6f, 2.5f)
            moveTo(8.5f, 18f)
            horizontalLineTo(14f)
            arcToRelative(3f, 3f, 0f, false, false, 0f, -6f)
            horizontalLineTo(10f)
            arcToRelative(3f, 3f, 0f, false, true, 0f, -6f)
            horizontalLineTo(15.5f)
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            moveTo(4f, 6f); horizontalLineTo(20f)
            moveTo(4f, 12f); horizontalLineTo(20f)
            moveTo(4f, 18f); horizontalLineTo(14f)
        }
    }

    val Stats: ImageVector by lazy {
        strokeIcon("Stats") {
            moveTo(5f, 20f); verticalLineTo(13f)
            moveTo(12f, 20f); verticalLineTo(6f)
            moveTo(19f, 20f); verticalLineTo(10f)
        }
    }

    val Play: ImageVector by lazy {
        fillIcon("Play") {
            moveTo(8f, 5.5f); lineTo(19f, 12f); lineTo(8f, 18.5f); close()
        }
    }

    val Pause: ImageVector by lazy {
        fillIcon("Pause") {
            moveTo(6.5f, 5f); horizontalLineTo(10.5f); verticalLineTo(19f); horizontalLineTo(6.5f); close()
            moveTo(13.5f, 5f); horizontalLineTo(17.5f); verticalLineTo(19f); horizontalLineTo(13.5f); close()
        }
    }

    val Stop: ImageVector by lazy {
        fillIcon("Stop") {
            moveTo(6.5f, 6.5f); horizontalLineTo(17.5f); verticalLineTo(17.5f); horizontalLineTo(6.5f); close()
        }
    }

    val Run: ImageVector by lazy {
        strokeIcon("Run") {
            circle(14.5f, 4.5f, 1.8f)
            moveTo(12f, 9f); lineTo(10.5f, 14f); lineTo(6f, 18.5f)
            moveTo(10.5f, 14f); lineTo(14.5f, 15.5f); lineTo(15.5f, 20f)
            moveTo(7.5f, 11.5f); lineTo(10.5f, 9f); lineTo(14.5f, 9.5f); lineTo(17.5f, 12f)
        }
    }

    val Walk: ImageVector by lazy {
        strokeIcon("Walk") {
            circle(12.5f, 4.5f, 1.8f)
            moveTo(12f, 8.5f); lineTo(11.5f, 14f); lineTo(9f, 20f)
            moveTo(11.5f, 14f); lineTo(14.5f, 16.5f); lineTo(15.5f, 20f)
            moveTo(8.5f, 12.5f); lineTo(11.5f, 9.5f); lineTo(14.5f, 11.5f); lineTo(16.5f, 13.5f)
        }
    }

    val Recenter: ImageVector by lazy {
        strokeIcon("Recenter") {
            circle(12f, 12f, 4.5f)
            moveTo(12f, 3f); verticalLineTo(5.5f)
            moveTo(12f, 18.5f); verticalLineTo(21f)
            moveTo(3f, 12f); horizontalLineTo(5.5f)
            moveTo(18.5f, 12f); horizontalLineTo(21f)
        }
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack") {
            moveTo(19f, 12f); horizontalLineTo(5f)
            moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
        }
    }

    val Share: ImageVector by lazy {
        strokeIcon("Share") {
            circle(18f, 5.5f, 2.2f)
            circle(6f, 12f, 2.2f)
            circle(18f, 18.5f, 2.2f)
            moveTo(8f, 11f); lineTo(16f, 6.5f)
            moveTo(8f, 13f); lineTo(16f, 17.5f)
        }
    }

    val Delete: ImageVector by lazy {
        strokeIcon("Delete") {
            moveTo(4.5f, 6.5f); horizontalLineTo(19.5f)
            moveTo(9.5f, 4f); horizontalLineTo(14.5f)
            moveTo(7f, 6.5f); lineTo(8f, 19.5f); horizontalLineTo(16f); lineTo(17f, 6.5f)
            moveTo(10.5f, 10.5f); verticalLineTo(16f)
            moveTo(13.5f, 10.5f); verticalLineTo(16f)
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            moveTo(4f, 20f); lineTo(5.5f, 15.5f); lineTo(16.5f, 4.5f); lineTo(19.5f, 7.5f); lineTo(8.5f, 18.5f); close()
        }
    }

    val Palette: ImageVector by lazy {
        strokeIcon("Palette") {
            moveTo(12f, 3f)
            arcToRelative(9f, 9f, 0f, true, false, 0f, 18f)
            horizontalLineTo(13.5f)
            arcToRelative(2.2f, 2.2f, 0f, false, false, 0f, -4.4f)
            horizontalLineTo(13f)
            arcToRelative(2f, 2f, 0f, false, true, 0f, -4f)
            horizontalLineTo(15.5f)
            arcToRelative(4.5f, 4.5f, 0f, false, false, 4.5f, -4.5f)
            curveTo(20f, 5.2f, 16.4f, 3f, 12f, 3f)
            close()
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            moveTo(4f, 7f); horizontalLineTo(20f)
            moveTo(4f, 12f); horizontalLineTo(20f)
            moveTo(4f, 17f); horizontalLineTo(20f)
            circle(9f, 7f, 1.8f)
            circle(15f, 12f, 1.8f)
            circle(10f, 17f, 1.8f)
        }
    }

    val Compass: ImageVector by lazy {
        strokeIcon("Compass") {
            circle(12f, 12f, 9f)
            moveTo(15.5f, 8.5f); lineTo(13.5f, 13.5f); lineTo(8.5f, 15.5f); lineTo(10.5f, 10.5f); close()
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            moveTo(9.5f, 6.5f); lineTo(15f, 12f); lineTo(9.5f, 17.5f)
        }
    }

    val Sparkle: ImageVector by lazy {
        fillIcon("Sparkle") {
            moveTo(12f, 2.5f); lineTo(14.2f, 9.8f); lineTo(21.5f, 12f); lineTo(14.2f, 14.2f)
            lineTo(12f, 21.5f); lineTo(9.8f, 14.2f); lineTo(2.5f, 12f); lineTo(9.8f, 9.8f); close()
        }
    }

    val Pin: ImageVector by lazy {
        strokeIcon("Pin") {
            moveTo(12f, 21f)
            curveTo(12f, 21f, 6f, 15.2f, 6f, 10f)
            arcToRelative(6f, 6f, 0f, true, true, 12f, 0f)
            curveTo(18f, 15.2f, 12f, 21f, 12f, 21f)
            close()
            circle(12f, 10f, 2f)
        }
    }

    val MapLayer: ImageVector by lazy {
        strokeIcon("MapLayer") {
            moveTo(3f, 6.5f); lineTo(9f, 4f); lineTo(15f, 6.5f); lineTo(21f, 4f); verticalLineTo(17.5f)
            lineTo(15f, 20f); lineTo(9f, 17.5f); lineTo(3f, 20f); close()
            moveTo(9f, 4f); verticalLineTo(17.5f)
            moveTo(15f, 6.5f); verticalLineTo(20f)
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            moveTo(6f, 11f); horizontalLineTo(18f); verticalLineTo(20f); horizontalLineTo(6f); close()
            moveTo(8.5f, 11f); verticalLineTo(8f)
            arcToRelative(3.5f, 3.5f, 0f, false, true, 7f, 0f)
            verticalLineTo(11f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            circle(11f, 11f, 6.5f)
            moveTo(16f, 16f); lineTo(20.5f, 20.5f)
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("Upload") {
            moveTo(12f, 16f); verticalLineTo(4f)
            moveTo(7.5f, 8.5f); lineTo(12f, 4f); lineTo(16.5f, 8.5f)
            moveTo(4f, 16.5f); verticalLineTo(19f); horizontalLineTo(20f); verticalLineTo(16.5f)
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            moveTo(12f, 4f); verticalLineTo(15.5f)
            moveTo(7.5f, 11f); lineTo(12f, 15.5f); lineTo(16.5f, 11f)
            moveTo(4f, 16.5f); verticalLineTo(19f); horizontalLineTo(20f); verticalLineTo(16.5f)
        }
    }

    val Trophy: ImageVector by lazy {
        strokeIcon("Trophy") {
            moveTo(7f, 4f); horizontalLineTo(17f); verticalLineTo(9.5f)
            arcToRelative(5f, 5f, 0f, false, true, -10f, 0f); close()
            moveTo(12f, 14.5f); verticalLineTo(19f)
            moveTo(8.5f, 19.5f); horizontalLineTo(15.5f)
            moveTo(7f, 6f); horizontalLineTo(4.5f); arcToRelative(2.5f, 2.5f, 0f, false, false, 2.5f, 4f)
            moveTo(17f, 6f); horizontalLineTo(19.5f); arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, 4f)
        }
    }

    val Flame: ImageVector by lazy {
        strokeIcon("Flame") {
            moveTo(12f, 2.5f)
            curveTo(12f, 2.5f, 18f, 7.5f, 18f, 13.2f)
            arcToRelative(6f, 6f, 0f, true, true, -12f, 0f)
            curveTo(6f, 10.4f, 7.6f, 7.9f, 9f, 6.5f)
            curveTo(9f, 8.6f, 10.3f, 9.6f, 10.3f, 9.6f)
            curveTo(10.3f, 7.3f, 12f, 2.5f, 12f, 2.5f)
            close()
        }
    }

    val Layers: ImageVector by lazy {
        strokeIcon("Layers") {
            moveTo(12f, 3.5f); lineTo(20.5f, 8f); lineTo(12f, 12.5f); lineTo(3.5f, 8f); close()
            moveTo(3.5f, 12.5f); lineTo(12f, 17f); lineTo(20.5f, 12.5f)
            moveTo(3.5f, 16.5f); lineTo(12f, 21f); lineTo(20.5f, 16.5f)
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            circle(12f, 12f, 3f)
            circle(12f, 12f, 7.8f)
            moveTo(12f, 2.5f); verticalLineTo(4.5f)
            moveTo(12f, 19.5f); verticalLineTo(21.5f)
            moveTo(2.5f, 12f); horizontalLineTo(4.5f)
            moveTo(19.5f, 12f); horizontalLineTo(21.5f)
        }
    }

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft") {
            moveTo(14.5f, 6.5f); lineTo(9f, 12f); lineTo(14.5f, 17.5f)
        }
    }

    val Target: ImageVector by lazy {
        strokeIcon("Target", strokeWidth = 1.8f) {
            circle(12f, 12f, 8.5f)
            circle(12f, 12f, 4.5f)
            circle(12f, 12f, 1.2f)
        }
    }

    val Footsteps: ImageVector by lazy {
        strokeIcon("Footsteps", strokeWidth = 1.9f) {
            // Left footprint
            moveTo(7.5f, 11.5f)
            curveTo(5.8f, 11.5f, 5f, 9.6f, 5.2f, 7.4f)
            curveTo(5.4f, 5.2f, 6.8f, 3.8f, 8.2f, 4f)
            curveTo(9.6f, 4.2f, 10.3f, 6f, 10f, 8.2f)
            curveTo(9.7f, 10.2f, 8.9f, 11.5f, 7.5f, 11.5f)
            close()
            circle(7.4f, 14.3f, 1.3f)
            // Right footprint (offset lower)
            moveTo(16.2f, 16.5f)
            curveTo(14.5f, 16.5f, 13.7f, 14.6f, 14f, 12.4f)
            curveTo(14.2f, 10.2f, 15.6f, 8.8f, 17f, 9f)
            curveTo(18.4f, 9.2f, 19f, 11f, 18.7f, 13.2f)
            curveTo(18.4f, 15.2f, 17.6f, 16.5f, 16.2f, 16.5f)
            close()
            circle(16.2f, 19.3f, 1.3f)
        }
    }

    val ZoomIn: ImageVector by lazy {
        strokeIcon("ZoomIn", strokeWidth = 1.9f) {
            circle(11f, 11f, 6.5f)
            moveTo(16f, 16f); lineTo(20.5f, 20.5f)
            moveTo(8.5f, 11f); horizontalLineTo(13.5f)
            moveTo(11f, 8.5f); verticalLineTo(13.5f)
        }
    }

    val ZoomOut: ImageVector by lazy {
        strokeIcon("ZoomOut", strokeWidth = 1.9f) {
            circle(11f, 11f, 6.5f)
            moveTo(16f, 16f); lineTo(20.5f, 20.5f)
            moveTo(8.5f, 11f); horizontalLineTo(13.5f)
        }
    }

    val MoreVert: ImageVector by lazy {
        fillIcon("MoreVert") {
            circle(12f, 5.5f, 1.5f)
            circle(12f, 12f, 1.5f)
            circle(12f, 18.5f, 1.5f)
        }
    }

    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 2f,
        builder: PathBuilder.() -> Unit,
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
            pathBuilder = builder,
        )
    }.build()

    private fun fillIcon(
        name: String,
        builder: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathBuilder = builder,
        )
    }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcToRelative(r, r, 0f, true, true, r * 2f, 0f)
        arcToRelative(r, r, 0f, true, true, -r * 2f, 0f)
        close()
    }
}
