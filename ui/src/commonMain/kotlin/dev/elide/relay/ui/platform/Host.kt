package dev.elide.relay.ui.platform

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import dev.elide.relay.ui.model.Pin

/** Receives the picked JPEG, or null if the user cancelled. */
typealias ImagePicked = (ByteArray?) -> Unit

/**
 * Platform services, implemented by the Android and iOS apps. The store calls these on the main thread and expects
 * callbacks on the main thread as well.
 */
interface Host {
  /** [done] gets [Response.Unreachable] if the server couldn't be reached. */
  fun send(request: Request, done: (Response) -> Unit)

  /** Opens the event stream. [onLine] is called for every line and [onEnd] once, when the stream closes or fails. */
  fun stream(url: String, token: String, onLine: (String) -> Unit, onEnd: () -> Unit): Cancel

  /** Shows the photo picker. [done] gets a JPEG no larger than 1600 px on its longest side. */
  fun pickImage(done: ImagePicked)

  /** Can be called off the main thread. */
  fun decodeImage(bytes: ByteArray): ImageBitmap?

  fun play(sound: Sound)

  fun notify(pin: Pin, title: String, text: String)

  fun clearNotifications(pin: Pin)

  /** Called with true while the user has at least one room. The app should then keep receiving messages in the background. */
  fun listen(active: Boolean)

  /** Time of day for today's timestamps, short date and time for older ones. Uses the user's locale. */
  fun formatTime(epochMs: Long): String

  fun load(): String?

  fun save(text: String?)
}

internal suspend fun Host.send(request: Request): Response =
  suspendCancellableCoroutine { continuation -> send(request) { continuation.resume(it) } }

internal suspend fun Host.pickImage(): ByteArray? =
  suspendCancellableCoroutine { continuation -> pickImage { continuation.resume(it) } }

/** The lines of the event stream. Completes when the stream closes or fails, and closes it when the collector is cancelled. */
internal fun Host.lines(url: String, token: String): Flow<String> =
  callbackFlow {
      val cancel = stream(url, token, onLine = { trySend(it) }, onEnd = { close() })
      awaitClose { cancel.cancel() }
    }
    // Unlimited, because trySend drops lines once a bounded buffer is full.
    .buffer(Channel.UNLIMITED)

class Request(
  val method: String,
  val url: String,
  val token: String? = null,
  val contentType: String? = null,
  val body: ByteArray? = null,
)

class Response(val status: Int, val body: ByteArray) {
  val ok: Boolean
    get() = status == 200

  val reached: Boolean
    get() = status != 0

  companion object {
    val Unreachable = Response(0, ByteArray(0))
  }
}

fun interface Cancel {
  fun cancel()
}

enum class Sound {
  Sent,
  Received,
  Joined,
  Denied;

  /** Name the platforms file the rendered sound under. */
  val key: String
    get() = name.lowercase()
}
