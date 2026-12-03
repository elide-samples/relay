package dev.elide.relay.ui.state

import androidx.compose.ui.graphics.ImageBitmap
import dev.elide.relay.ui.model.Media
import dev.elide.relay.ui.model.Message
import dev.elide.relay.ui.model.Pin

sealed interface Screen {
  data object Welcome : Screen

  data object Home : Screen

  data object NewRoom : Screen

  data object Join : Screen

  data class Chat(val pin: Pin) : Screen

  data class Viewer(val media: Media) : Screen
}

enum class Connection {
  Connecting,
  Online,
  Offline,
}

enum class RoomsState {
  Loading,
  Loaded,
  Failed,
}

enum class JoinState {
  Idle,
  Checking,
  Wrong,
  Offline,
}

/** [messages] is oldest first. [more] is true while the server has older pages. [failed] means the newest page didn't load. */
data class Chat(
  val messages: List<Message> = emptyList(),
  val more: Boolean = false,
  val loading: Boolean = false,
  val failed: Boolean = false,
)

/** A message that is still sending or failed to send. */
sealed interface Outgoing {
  val id: Long
  val pin: Pin
  val sentAt: Long
  val failed: Boolean

  data class Text(
    override val id: Long,
    override val pin: Pin,
    override val sentAt: Long,
    val text: String,
    override val failed: Boolean = false,
  ) : Outgoing

  /** [preview] is null when the picked JPEG couldn't be decoded. */
  data class Photo(
    override val id: Long,
    override val pin: Pin,
    override val sentAt: Long,
    val jpeg: ByteArray,
    val preview: ImageBitmap?,
    override val failed: Boolean = false,
  ) : Outgoing
}

fun Outgoing.withFailed(failed: Boolean): Outgoing =
  when (this) {
    is Outgoing.Text -> copy(failed = failed)
    is Outgoing.Photo -> copy(failed = failed)
  }
