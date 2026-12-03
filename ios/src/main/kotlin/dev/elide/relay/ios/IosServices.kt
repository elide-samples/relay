package dev.elide.relay.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy
import dev.elide.relay.ui.platform.Response

/** Implemented in Swift. Kotlin calls these on the main thread and the callbacks have to come back on it too. */
interface IosServices {
  /** Report status 0 if the request never received an HTTP response. */
  fun send(method: String, url: String, token: String?, contentType: String?, body: NSData?, done: HttpDone)

  /** Call `sink.line` for each line in order, then `sink.end()` once when the stream is over. */
  fun openStream(id: Int, url: String, token: String, sink: StreamSink)

  fun closeStream(id: Int)

  /** Return a JPEG with a longest edge of at most 1600 pixels, or null on cancellation. */
  fun pickImage(done: ImageDone)

  fun loadSound(name: String, wav: NSData)

  fun play(name: String)

  fun notify(pin: String, title: String, text: String)

  fun clearNotifications(pin: String)

  /** Called with true while the user has at least one room. */
  fun listen(active: Boolean)

  fun formatTime(epochMs: Long): String

  fun load(): String?

  fun save(text: String?)
}

class HttpDone internal constructor(private val block: (Response) -> Unit) {
  fun complete(status: Int, body: NSData?) {
    block(Response(status, body?.toByteArray() ?: ByteArray(0)))
  }
}

/** Ignores callbacks that arrive after cancellation. */
class StreamSink internal constructor(private val onLine: (String) -> Unit, private val onEnd: () -> Unit) {
  private var open = true

  fun line(text: String) {
    if (open) onLine(text)
  }

  fun end() {
    if (!open) return

    open = false
    onEnd()
  }

  internal fun cancel() {
    open = false
  }
}

class ImageDone internal constructor(private val block: (ByteArray?) -> Unit) {
  fun complete(jpeg: NSData?) {
    block(jpeg?.toByteArray())
  }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
  if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
  val bytes = ByteArray(length.toInt())
  if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
  return bytes
}
