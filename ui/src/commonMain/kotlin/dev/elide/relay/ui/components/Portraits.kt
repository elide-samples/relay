package dev.elide.relay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.theme.Brand
import dev.elide.relay.ui.theme.Brand2
import dev.elide.relay.ui.theme.OnMedia
import dev.elide.relay.ui.theme.Palette
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.Shadow
import dev.elide.relay.ui.theme.Volume
import dev.elide.relay.ui.theme.grain
import dev.elide.relay.ui.theme.surface

@Composable
fun Portrait(kind: Kind, size: Dp, modifier: Modifier = Modifier) {
  val colors = Relay.colors
  Box(modifier.size(size).clip(CircleShape)) {
    Canvas(Modifier.fillMaxSize()) { draw(kind, colors) }
    Box(Modifier.fillMaxSize().surface(CircleShape, Color.Transparent, colors.soft))
  }
}

private fun DrawScope.draw(kind: Kind, c: Palette) {
  // All coordinates are percentages of the portrait diameter.
  val d = size.width

  fun circle(color: Color, left: Float, top: Float, diameter: Float) =
    drawCircle(color, diameter / 200f * d, Offset((left + diameter / 2) / 100f * d, (top + diameter / 2) / 100f * d))
  fun box(left: Float, top: Float, width: Float, height: Float) =
    Pair(Offset(left / 100f * d, top / 100f * d), Size(width / 100f * d, height / 100f * d))
  fun shape(color: Color, left: Float, top: Float, width: Float, height: Float, tl: Float, tr: Float, br: Float, bl: Float) {
    fun r(percent: Float) = CornerRadius(percent / 100f * d)
    val rect = RoundRect(left / 100f * d, top / 100f * d, (left + width) / 100f * d, (top + height) / 100f * d, r(tl), r(tr), r(br), r(bl))
    drawPath(Path().apply { addRoundRect(rect) }, color)
  }
  fun ground(color: Color) = drawRect(color)

  when (kind) {
    Kind.Moon -> {
      ground(Brand)
      circle(OnMedia, 24f, 24f, 52f)
      circle(Brand, 40f, 14f, 48f)
    }
    Kind.Ring -> {
      ground(c.coral[200])
      circle(c.coral[600], 22f, 22f, 56f)
      circle(c.coral[200], 38f, 38f, 24f)
    }
    Kind.Gem -> {
      ground(c.ink[200])
      rotate(45f) {
        val (outer, outerSize) = box(29f, 29f, 42f, 42f)
        drawRoundRect(c.ink[500], outer, outerSize, CornerRadius(0.14f * outerSize.width))

        val (inner, innerSize) = box(40f, 40f, 20f, 20f)
        drawRoundRect(c.ink[300], inner, innerSize, CornerRadius(0.2f * innerSize.width))
      }
    }
    Kind.Bloom -> {
      ground(c.coral[100])
      listOf(35f to 15f, 55f to 35f, 35f to 55f, 15f to 35f).forEach { (x, y) -> circle(c.coral[400], x, y, 30f) }
      circle(c.ink[500], 39f, 39f, 22f)
    }
    Kind.Pair -> {
      ground(c.ink[100])
      circle(c.ink[500], 16f, 30f, 40f)
      // Draw a slightly bigger circle in the background colour first so the coral circle looks cut out of the ink one.
      val ring = 4f / 56f * 100f
      circle(c.ink[100], 44f - ring, 30f - ring, 40f + 2 * ring)
      circle(c.coral[500], 44f, 30f, 40f)
    }
    Kind.Arch -> {
      ground(c.coral[100])
      shape(c.ink[600], 22f, 42f, 56f, 30f, tl = 28f, tr = 28f, br = 0f, bl = 0f)
      circle(c.coral[500], 40f, 20f, 20f)
    }
    Kind.Leaf -> {
      ground(c.coral[200])
      shape(c.coral[600], 27f, 27f, 46f, 46f, tl = 0f, tr = 36.8f, br = 0f, bl = 36.8f)
    }
    Kind.Trio -> {
      ground(c.ink[200])
      circle(c.coral[500], 37f, 22f, 26f)
      circle(c.ink[600], 23f, 48f, 26f)
      circle(c.ink[500], 51f, 48f, 26f)
    }
    Kind.Hill -> {
      ground(c.ink[100])
      circle(c.coral[500], 58f, 22f, 18f)
      val (at, extent) = box(-5f, 56f, 110f, 90f)
      drawOval(c.ink[500], at, extent)
    }
    Kind.Door -> {
      ground(c.coral[100])
      shape(Brand, 32f, 24f, 36f, 52f, tl = 18f, tr = 18f, br = 0f, bl = 0f)
      circle(Brand2, 56f, 52f, 7f)
    }
    Kind.Stripes -> {
      ground(c.coral[200])
      listOf(31f to 52f, 45f to 40f, 59f to 46f).forEach { (top, width) ->
        shape(c.coral[600], 24f, top, width, 10f, tl = 5f, tr = 5f, br = 5f, bl = 5f)
      }
    }
    Kind.Fan -> {
      ground(c.ink[200])
      shape(c.ink[600], 24f, 24f, 44f, 44f, tl = 44f, tr = 0f, br = 0f, bl = 0f)
      circle(c.coral[500], 56f, 56f, 18f)
    }
  }
}

@Composable
fun AppIcon(size: Dp, modifier: Modifier = Modifier) {
  val colors = Relay.colors
  val shape = RoundedCornerShape(size * 0.225f)
  val s = size.value
  fun shade(y: Float, blur: Float, color: Color) = Shadow.Inset(y * s, blur * s, color)

  Box(modifier.size(size).surface(shape, Brand, colors.fill, colors.sheen)) {
    Box(Modifier.fillMaxSize().clip(shape).grain())
    Mark(size, 0.17f, 0.2f, OnMedia, listOf(shade(-0.03f, 0.05f, Color.Black.copy(alpha = 0.12f))))
    Mark(
      size,
      0.37f,
      0.36f,
      Brand2,
      listOf(
        Shadow.Drop(0f, 0f, Brand, spread = 0.035f * s),
        shade(0.02f, 0f, Color.White.copy(alpha = 0.3f)),
        shade(-0.03f, 0.05f, Color.Black.copy(alpha = 0.15f)),
      ),
    )
  }
}

@Composable
private fun Mark(icon: Dp, x: Float, y: Float, color: Color, layers: List<Shadow>) {
  Box(Modifier.absoluteOffset(icon * x, icon * y).size(icon * 0.46f).surface(CircleShape, color, Volume(layers)))
}
