package dev.elide.relay.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIViewController
import dev.elide.relay.ui.RelayApp
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.state.RelayStore
import dev.elide.relay.ui.state.Screen
import dev.elide.relay.ui.theme.RelayFonts

class RelayController(serverUrl: String, services: IosServices) {
  private val store = RelayStore(IosHost(services), serverUrl).apply { start() }

  /** [onViewer] is called when the photo viewer opens or closes so that SwiftUI can hide the status bar. */
  fun makeViewController(onViewer: (Boolean) -> Unit): UIViewController = ComposeUIViewController {
    val viewing = store.stack.last() is Screen.Viewer
    LaunchedEffect(viewing) { onViewer(viewing) }

    RelayApp(store, fonts)
  }

  fun foreground(active: Boolean) {
    store.foreground = active
  }

  fun open(pin: String) = store.open(Pin(pin))
}

private val fonts by lazy {
  RelayFonts(
    heading = FontFamily(font("bricolage_text", FontWeight.SemiBold)),
    display = FontFamily(font("bricolage_display", FontWeight.SemiBold)),
    body =
      FontFamily(
        font("figtree_regular", FontWeight.Normal),
        font("figtree_semibold", FontWeight.SemiBold),
        font("figtree_bold", FontWeight.Bold),
      ),
  )
}

private fun font(name: String, weight: FontWeight): Font {
  val path = NSBundle.mainBundle.pathForResource(name, "ttf", "fonts") ?: error("fonts/$name.ttf is not in the app bundle")
  val data = NSData.dataWithContentsOfFile(path) ?: error("fonts/$name.ttf cannot be read")

  return androidx.compose.ui.text.platform.Font(name, data.toByteArray(), weight)
}
