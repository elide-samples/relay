package dev.elide.relay.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.elide.relay.ui.components.CircleButton
import dev.elide.relay.ui.components.CircleStyle
import dev.elide.relay.ui.components.Icon
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.screenInsets
import dev.elide.relay.ui.theme.surface

@Composable
fun ViewerScreen(bitmap: ImageBitmap?, onClose: () -> Unit) {
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  Box(Modifier.fillMaxSize().surface(RoundedCornerShape(0.dp), Relay.colors.media)) {
    if (bitmap != null) {
      Image(
        bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = Washed,
        modifier =
          Modifier.fillMaxSize()
            .pointerInput(Unit) {
              detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 4f)

                // Limit panning to however much the zoomed photo overflows the screen.
                val limitX = size.width * (scale - 1) / 2
                val limitY = size.height * (scale - 1) / 2
                offset =
                  Offset((offset.x + pan.x).coerceIn(-limitX, limitX), (offset.y + pan.y).coerceIn(-limitY, limitY))
              }
            }
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
              translationX = offset.x
              translationY = offset.y
            },
      )
    }

    Box(Modifier.align(Alignment.TopStart).screenInsets().padding(horizontal = 16.dp, vertical = 4.dp)) {
      CircleButton(Icon.X, onClose, style = CircleStyle.Media)
    }
  }
}
