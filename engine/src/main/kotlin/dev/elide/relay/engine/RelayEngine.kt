package dev.elide.relay.engine

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean
import dev.elide.relay.engine.generated.RelayNativeConstants
import dev.elide.relay.engine.generated.RelayNativeFFM

class RelayEngineException(message: String) : RuntimeException(message)

enum class Status(internal val code: Int) {
  OK(RelayNativeConstants.Status.OK),
  INVALID(RelayNativeConstants.Status.INVALID),
  UNAUTHORIZED(RelayNativeConstants.Status.UNAUTHORIZED),
  FORBIDDEN(RelayNativeConstants.Status.FORBIDDEN),
  NOT_FOUND(RelayNativeConstants.Status.NOT_FOUND),
  FULL(RelayNativeConstants.Status.FULL),
  TOO_LARGE(RelayNativeConstants.Status.TOO_LARGE),
  FAILED(RelayNativeConstants.Status.FAILED);

  internal companion object {
    fun of(code: Int): Status = entries.firstOrNull { it.code == code } ?: FAILED
  }
}

sealed interface Reply {
  class Json(val bytes: ByteArray) : Reply

  class Image(val mime: String, val bytes: ByteArray) : Reply

  /** [status] is never [Status.OK]. */
  class Failure(val status: Status, val message: String) : Reply
}

private val imageMimes =
  mapOf(
    RelayNativeConstants.Content.JPEG to "image/jpeg",
    RelayNativeConstants.Content.PNG to "image/png",
    RelayNativeConstants.Content.GIF to "image/gif",
    RelayNativeConstants.Content.WEBP to "image/webp",
  )

/** Safe to use from several threads. Don't close it while requests are still running. */
class RelayEngine private constructor(private val store: MemorySegment) : AutoCloseable {
  private val closed = AtomicBoolean(false)

  fun request(json: ByteArray, nowMs: Long = System.currentTimeMillis()): Reply =
    confined { answer(binding.request(store, copy(json), nowMs)) }

  fun putMedia(meta: ByteArray, image: ByteArray, nowMs: Long = System.currentTimeMillis()): Reply =
    confined { answer(binding.putMedia(store, copy(meta), copy(image), nowMs)) }

  override fun close() {
    if (closed.compareAndSet(false, true)) binding.close(store)
  }

  private fun answer(reply: MemorySegment): Reply {
    if (reply.address() == 0L) throw RelayEngineException("the engine returned no reply")

    try {
      // Copy the bytes out now, the native buffer is freed by release() below.
      val bytes = binding.replyData(reply).reinterpret(binding.replyLength(reply)).toArray(ValueLayout.JAVA_BYTE)
      val status = Status.of(binding.replyStatus(reply))
      if (status != Status.OK) return Reply.Failure(status, bytes.decodeToString())

      val mime = imageMimes[binding.replyContent(reply)]
      return if (mime == null) Reply.Json(bytes) else Reply.Image(mime, bytes)
    } finally {
      binding.release(reply)
    }
  }

  companion object {
    private const val LIBRARY = "relay_engine"
    private val binding by lazy { RelayNativeFFM.LibraryBinding(extract(), Arena.global()) }

    /** Opens the store in [directory], creating it when missing. */
    fun open(directory: Path): RelayEngine = confined {
      val store = binding.open(copy(directory.toString().toByteArray()))
      if (store.address() == 0L) throw RelayEngineException("could not open the store in $directory")
      RelayEngine(store)
    }

    /** Runs [block] with an arena whose allocations are freed when it returns. */
    private inline fun <T> confined(block: Arena.() -> T): T = Arena.ofConfined().use(block)

    private fun Arena.copy(bytes: ByteArray): MemorySegment {
      if (bytes.isEmpty()) return MemorySegment.NULL

      val segment = allocate(bytes.size.toLong())
      MemorySegment.copy(bytes, 0, segment, ValueLayout.JAVA_BYTE, 0L, bytes.size)
      return segment
    }

    private fun extract(): Path {
      val file = System.mapLibraryName(LIBRARY)
      val resource =
        RelayEngine::class.java.getResourceAsStream("/native/$file")
          ?: throw RelayEngineException("native/$file is not on the classpath (has the engine been built with `elide build`?)")

      val target = Files.createTempFile("relay-", "-$file")
      resource.use { Files.copy(it, target, StandardCopyOption.REPLACE_EXISTING) }
      target.toFile().deleteOnExit()
      return target
    }
  }
}
