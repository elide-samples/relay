package dev.elide.relay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A circle as SVG path data, for icons that use `<circle>`. */
private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

/** Lucide SVG paths in their original 24-unit coordinate space. */
enum class Icon(vararg paths: String) {
  ChevronLeft("m15 18-6-6 6-6"),
  Ellipsis(circle(12f, 12f, 1f), circle(19f, 12f, 1f), circle(5f, 12f, 1f)),
  Image("M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4z", circle(9f, 9f, 2f), "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21"),
  ArrowUp("m5 12 7-7 7 7", "M12 19V5"),
  X("M18 6 6 18", "m6 6 12 12"),
  Trash("M3 6h18", "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6", "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"),
  LogOut("M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "m16 17 5-5-5-5", "M21 12H9"),
  Delete(
    "M10 5a2 2 0 0 0-1.344.519l-6.328 5.74a1 1 0 0 0 0 1.481l6.328 5.741A2 2 0 0 0 10 19h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2z",
    "m12 9 6 6",
    "m18 9-6 6",
  ),
  Plus("M5 12h14", "M12 5v14"),
  LogIn("m10 17 5-5-5-5", "M15 12H3", "M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"),
  RotateCw("M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8", "M21 3v5h-5"),
  WifiOff(
    "M12 20h.01",
    "M8.5 16.429a5 5 0 0 1 7 0",
    "M5 12.859a10 10 0 0 1 5.17-2.69",
    "M19 12.859a10 10 0 0 0-2.007-1.523",
    "M2 8.82a15 15 0 0 1 4.177-2.643",
    "M22 8.82a15 15 0 0 0-11.288-3.764",
    "m2 2 20 20",
  ),
  CircleAlert(circle(12f, 12f, 10f), "M12 8v4", "M12 16h.01"),
  ImageOff(
    "M2 2l20 20",
    "M10.41 10.41a2 2 0 1 1-2.83-2.83",
    "M13.5 13.5 6 21",
    "M18 12l3 3",
    "M3.59 3.59A1.99 1.99 0 0 0 3 5v14a2 2 0 0 0 2 2h14c.55 0 1.052-.22 1.41-.59",
    "M21 15V5a2 2 0 0 0-2-2H9",
  ),
  MessagesSquare("M14 9a2 2 0 0 1-2 2H6l-4 4V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2z", "M18 9h2a2 2 0 0 1 2 2v11l-4-4h-6a2 2 0 0 1-2-2v-1");

  internal val path: Path by lazy { Path().apply { paths.forEach { addPath(PathParser().parsePathString(it).toPath()) } } }
}

private const val GRID = 24f
private const val STROKE = 2.75f

@Composable
fun IconGlyph(icon: Icon, tint: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
  Canvas(modifier.size(size)) {
    scale(this.size.width / GRID, pivot = Offset.Zero) {
      drawPath(icon.path, tint, style = Stroke(STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
  }
}
