package dev.elide.relay.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.shadow.DropShadowPainter
import androidx.compose.ui.graphics.shadow.InnerShadowPainter
import androidx.compose.ui.graphics.shadow.Shadow as BlurredShadow
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

/** Shadow spread is applied by hand because Compose gets negative spread wrong when the corners aren't all the same. */
fun Modifier.surface(shape: Shape, color: Color, volume: Volume? = null, sheen: Brush? = null): Modifier =
  drawWithCache {
    val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val layers = volume?.layers.orEmpty()
    val drops = layers.filterIsInstance<Shadow.Drop>().map { DropShadowPainter(shape, it.blurred()) to it.spread.dp.toPx() }
    val insets = layers.filterIsInstance<Shadow.Inset>().map { InnerShadowPainter(shape, it.blurred()) }

    fun DrawScope.paint(painter: Painter, spread: Float) {
      val grown = Size(size.width + 2 * spread, size.height + 2 * spread)
      if (grown.width > 0f && grown.height > 0f) translate(-spread, -spread) { with(painter) { draw(grown) } }
    }

    onDrawWithContent {
      drops.forEach { (painter, spread) -> paint(painter, spread) }
      if (color.alpha > 0f) drawPath(outline, color)
      sheen?.let { drawPath(outline, it) }
      insets.forEach { paint(it, 0f) }
      drawContent()
    }
  }

private fun Shadow.blurred() = BlurredShadow(blur.dp, color, offset = DpOffset(0.dp, y.dp))

@Composable
fun Modifier.grain(): Modifier {
  val tile = Relay.grain
  return grain(tile)
}

private fun Modifier.grain(tile: ImageBitmap): Modifier = drawWithCache {
  val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
  onDrawBehind { drawRect(brush) }
}

@Composable fun Modifier.ground(): Modifier = background(Relay.colors.bg).grain()

class Press(val source: MutableInteractionSource, state: State<Boolean>) {
  val pressed by state
}

@Composable
fun rememberPress(): Press {
  val source = remember { MutableInteractionSource() }
  return Press(source, source.collectIsPressedAsState())
}

fun Modifier.tap(press: Press, enabled: Boolean = true, onClick: () -> Unit): Modifier =
  clickable(press.source, indication = null, enabled = enabled, onClick = onClick)

@Composable
fun Modifier.screenInsets(): Modifier =
  windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

@Composable
fun Modifier.bottomInsets(min: Dp): Modifier {
  val density = LocalDensity.current
  val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
  val bar = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }

  return padding(bottom = if (keyboard > bar) keyboard + 8.dp else max(bar, min))
}
