package dev.elide.relay.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.platform.Cancel
import dev.elide.relay.ui.platform.Host
import dev.elide.relay.ui.platform.Request
import dev.elide.relay.ui.platform.Response
import dev.elide.relay.ui.platform.Sound
import dev.elide.relay.ui.platform.wav

internal class IosHost(private val services: IosServices) : Host {
  private var nextStream = 1

  init {
    Sound.entries.forEach { services.loadSound(it.key, it.wav().toNSData()) }
  }

  override fun send(request: Request, done: (Response) -> Unit) {
    services.send(request.method, request.url, request.token, request.contentType, request.body?.toNSData(), HttpDone(done))
  }

  override fun stream(url: String, token: String, onLine: (String) -> Unit, onEnd: () -> Unit): Cancel {
    val id = nextStream++
    val sink = StreamSink(onLine, onEnd)
    services.openStream(id, url, token, sink)

    return Cancel {
      sink.cancel()
      services.closeStream(id)
    }
  }

  override fun pickImage(done: (ByteArray?) -> Unit) = services.pickImage(ImageDone(done))

  override fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

  override fun play(sound: Sound) = services.play(sound.key)

  override fun notify(pin: Pin, title: String, text: String) = services.notify(pin.value, title, text)

  override fun clearNotifications(pin: Pin) = services.clearNotifications(pin.value)

  override fun listen(active: Boolean) = services.listen(active)

  override fun formatTime(epochMs: Long): String = services.formatTime(epochMs)

  override fun load(): String? = services.load()

  override fun save(text: String?) = services.save(text)
}
