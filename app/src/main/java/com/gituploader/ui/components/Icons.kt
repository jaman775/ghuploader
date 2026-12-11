package com.gituploader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gituploader.ui.theme.Gh

/** Hand-drawn 24x24 path icons so no icon library has to be bundled. */
object GhIcons {
    private fun stroke(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ).build()

    private fun fill(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path),
            fill = SolidColor(Color.Black)
        ).build()

    val Back by lazy { stroke("Back", "M15,5L8,12L15,19") }
    val Chevron by lazy { stroke("Chevron", "M9,5L16,12L9,19") }
    val ChevronDown by lazy { stroke("ChevronDown", "M6,9L12,15L18,9") }
    val Refresh by lazy { stroke("Refresh", "M20,12A8,8 0 1,1 17.66,6.34 M20,4V9H15") }
    val Search by lazy { stroke("Search", "M11,4A7,7 0 1,0 11,18A7,7 0 1,0 11,4Z M16,16L21,21") }
    val Lock by lazy { stroke("Lock", "M6,11H18V20H6Z M8,11V8A4,4 0 0,1 16,8V11") }
    val Globe by lazy {
        stroke("Globe", "M12,3A9,9 0 1,0 12,21A9,9 0 1,0 12,3Z M3,12H21 M12,3C16,7 16,17 12,21 M12,3C8,7 8,17 12,21")
    }
    val Trash by lazy { stroke("Trash", "M4,7H20 M9,7V4H15V7 M6,7L7,20H17L18,7") }
    val Check by lazy { stroke("Check", "M5,12L10,17L19,7") }
    val Close by lazy { stroke("Close", "M6,6L18,18 M18,6L6,18") }
    val Dash by lazy { stroke("Dash", "M6,12H18") }
    val Warning by lazy { stroke("Warning", "M12,3L22,20H2Z M12,10V14 M12,17V17.5") }
    val Plus by lazy { stroke("Plus", "M12,5V19 M5,12H19") }
    val Branch by lazy {
        stroke(
            "Branch",
            "M6,4A2,2 0 1,0 6,8A2,2 0 1,0 6,4Z M6,16A2,2 0 1,0 6,20A2,2 0 1,0 6,16Z " +
                "M18,6A2,2 0 1,0 18,10A2,2 0 1,0 18,6Z M6,8V16 M18,10C18,14 12,14 8,15"
        )
    }
    val Eye by lazy {
        stroke(
            "Eye",
            "M2,12C4.5,7.5 8,6 12,6C16,6 19.5,7.5 22,12C19.5,16.5 16,18 12,18C8,18 4.5,16.5 2,12Z " +
                "M12,9A3,3 0 1,0 12,15A3,3 0 1,0 12,9Z"
        )
    }
    val EyeOff by lazy {
        stroke(
            "EyeOff",
            "M2,12C4.5,7.5 8,6 12,6C16,6 19.5,7.5 22,12C19.5,16.5 16,18 12,18C8,18 4.5,16.5 2,12Z " +
                "M12,9A3,3 0 1,0 12,15A3,3 0 1,0 12,9Z M4,4L20,20"
        )
    }
    val Upload by lazy { fill("Upload", "M9,16H15V10H19L12,3L5,10H9ZM5,18H19V20H5Z") }
    val Download by lazy { fill("Download", "M5,20H19V18H5ZM19,9H15V3H9V9H5L12,16Z") }
    val Folder by lazy { stroke("Folder", "M3,6H10L12,8H21V19H3Z") }
    val Zip by lazy { stroke("Zip", "M5,3H15L19,7V21H5Z M11,6V8 M11,10V12 M11,14V16") }
}

@Composable
fun GhIcon(icon: ImageVector, tint: Color = Gh.TextSecondary, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, modifier = modifier.size(size), tint = tint)
}

/** The Git Uploader mark: near-black rounded square, green disc, white upload arrow. */
@Composable
fun GitLogo(dp: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(dp)) {
        val s = this.size.minDimension
        drawRoundRect(Color(0xFF010409), cornerRadius = CornerRadius(s * 0.22f))
        drawCircle(Gh.Green, radius = s * 0.30f)
        val arrow = Path().apply {
            moveTo(s * 0.50f, s * 0.30f)
            lineTo(s * 0.65f, s * 0.48f)
            lineTo(s * 0.55f, s * 0.48f)
            lineTo(s * 0.55f, s * 0.68f)
            lineTo(s * 0.45f, s * 0.68f)
            lineTo(s * 0.45f, s * 0.48f)
            lineTo(s * 0.35f, s * 0.48f)
            close()
        }
        drawPath(arrow, Color.White)
    }
}
