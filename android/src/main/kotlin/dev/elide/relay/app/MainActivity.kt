package dev.elide.relay.app

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread
import kotlin.math.max
import dev.elide.relay.ui.RelayApp
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.platform.ImagePicked
import dev.elide.relay.ui.state.RelayStore
import dev.elide.relay.ui.state.Screen

private const val MAX_EDGE = 1600

class MainActivity : ComponentActivity() {
  private lateinit var store: RelayStore
  private lateinit var host: AndroidHost
  private var picked: ImagePicked? = null

  private val pickPhoto =
    registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      val done = picked ?: return@registerForActivityResult
      picked = null
      if (uri == null) return@registerForActivityResult done(null)

      thread(name = "relay-photo", isDaemon = true) {
        val jpeg = runCatching { jpeg(uri) }.getOrNull()
        runOnUiThread { done(jpeg) }
      }
    }

  private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    store = Relay.store(this)
    host = Relay.host(this)

    host.picker = { done ->
      picked = done
      pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      host.askNotifications = { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    setContent {
      BackHandler { if (!store.back()) moveTaskToBack(true) }

      val darkIcons = !isSystemInDarkTheme() && store.stack.last() !is Screen.Viewer
      LaunchedEffect(darkIcons) {
        val flag = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        window.insetsController?.setSystemBarsAppearance(if (darkIcons) flag else 0, flag)
      }

      RelayApp(store, Relay.fonts)
    }

    openFrom(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    openFrom(intent)
  }

  override fun onStart() {
    super.onStart()
    store.foreground = true
  }

  override fun onStop() {
    store.foreground = false
    super.onStop()
  }

  override fun onDestroy() {
    host.picker = null
    host.askNotifications = null

    super.onDestroy()
  }

  private fun openFrom(intent: Intent?) {
    intent?.getStringExtra("pin")?.let { store.open(Pin(it)) }
  }

  private fun jpeg(uri: Uri): ByteArray {
    val source = ImageDecoder.createSource(contentResolver, uri)
    val bitmap =
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val longest = max(info.size.width, info.size.height)
        if (longest > MAX_EDGE) {
          val scale = MAX_EDGE.toDouble() / longest
          decoder.setTargetSize(
            (info.size.width * scale).toInt().coerceAtLeast(1),
            (info.size.height * scale).toInt().coerceAtLeast(1),
          )
        }

        // compress() can't read hardware bitmaps.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      }

    return ByteArrayOutputStream().use { out ->
      bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
      out.toByteArray()
    }
  }
}
