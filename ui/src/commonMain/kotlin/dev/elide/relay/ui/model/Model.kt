package dev.elide.relay.ui.model

import kotlin.jvm.JvmInline
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A room's four-digit code. Travels as a plain JSON string. */
@Serializable
@JvmInline
value class Pin(val value: String) {
  override fun toString(): String = value
}

@Serializable @JvmInline value class UserId(val value: Long)

@Serializable
enum class Kind {
  @SerialName("moon") Moon,
  @SerialName("ring") Ring,
  @SerialName("gem") Gem,
  @SerialName("bloom") Bloom,
  @SerialName("pair") Pair,
  @SerialName("arch") Arch,
  @SerialName("leaf") Leaf,
  @SerialName("trio") Trio,
  @SerialName("hill") Hill,
  @SerialName("door") Door,
  @SerialName("stripes") Stripes,
  @SerialName("fan") Fan;

  companion object {
    val portraits = listOf(Moon, Ring, Gem, Bloom, Pair, Arch)
    val pictures = listOf(Leaf, Trio, Hill, Door, Stripes, Fan)
  }
}

@Serializable data class User(val id: UserId, val name: String, val portrait: Kind = Kind.Gem)

@Serializable data class Media(val id: String, val width: Int, val height: Int)

/** Who sent something and when, which is all that grouping chat bubbles depends on. */
interface Sent {
  val userId: UserId
  val sentAt: Long
}

@Serializable
data class Message(
  val pin: Pin,
  val seq: Long,
  override val userId: UserId,
  val userName: String,
  override val sentAt: Long,
  val text: String = "",
  val media: Media? = null,
  val userPortrait: Kind = Kind.Gem,
) : Sent

/** [owner] and [readSeq] are relative to the signed-in user. */
@Serializable
data class Room(
  val pin: Pin,
  val name: String,
  val picture: Kind = Kind.Leaf,
  val owner: Boolean = false,
  val members: Int = 1,
  val lastSeq: Long = 0,
  val readSeq: Long = 0,
  val last: Message? = null,
  val activityAt: Long = 0,
) {
  val unread: Int
    get() = (lastSeq - readSeq).coerceAtLeast(0).toInt()

  val caption: String
    get() = "PIN $pin · ${if (members == 1) "1 person" else "$members people"}"
}

@Serializable data class Identity(val token: String, val user: User, val server: String? = null)

/** The JSON `type` field picks the subclass. */
@Serializable
sealed interface Event {
  @Serializable @SerialName("message") data class Posted(val message: Message) : Event

  @Serializable
  sealed interface Membership : Event {
    val pin: Pin
    val members: Int
  }

  @Serializable @SerialName("joined") data class Joined(override val pin: Pin, override val members: Int) : Membership

  @Serializable @SerialName("left") data class Left(override val pin: Pin, override val members: Int) : Membership

  @Serializable @SerialName("deleted") data class Deleted(val pin: Pin) : Event

  @Serializable @SerialName("profile") data class Profile(val user: User) : Event
}

@Serializable data class RoomsReply(val user: User, val rooms: List<Room>)

@Serializable data class UserReply(val user: User)

@Serializable data class RoomReply(val room: Room)

@Serializable data class MessageReply(val message: Message)

@Serializable data class MessagesReply(val messages: List<Message>, val more: Boolean = false)

@Serializable data class ErrorReply(val error: String)

// coerceInputValues makes unknown picture and portrait names decode to the property's default.
internal val json = Json {
  ignoreUnknownKeys = true
  coerceInputValues = true
}

/**
 * Decodes the JSON that follows an SSE `data: ` prefix and throws on anything that isn't a known event. The @Throws is
 * there so Swift gets an error it can catch.
 */
@Throws(IllegalArgumentException::class)
fun parseEvent(text: String): Event = json.decodeFromString<Event>(text)

operator fun List<Room>.get(pin: Pin): Room? = firstOrNull { it.pin == pin }

/** Copy of the list with [transform] applied to the elements that [match]. */
internal inline fun <T> List<T>.replacing(match: (T) -> Boolean, transform: (T) -> T): List<T> =
  map { if (match(it)) transform(it) else it }

/** Puts the message's room first and updates its preview and unread count. Messages for rooms not in the list are ignored. */
fun List<Room>.receiving(message: Message, read: Boolean): List<Room> {
  val room = this[message.pin] ?: return this

  val updated =
    room.copy(
      last = message,
      lastSeq = maxOf(room.lastSeq, message.seq),
      activityAt = maxOf(room.activityAt, message.sentAt),
      readSeq = if (read) maxOf(room.readSeq, message.seq) else room.readSeq,
    )

  return listOf(updated) + filter { it.pin != message.pin }
}

/** Combines both lists, keeps one message per `seq` and sorts them oldest first. */
fun List<Message>.merged(other: List<Message>): List<Message> =
  (this + other).associateBy { it.seq }.values.sortedBy { it.seq }

private val GROUP_GAP = 5.minutes

infix fun Sent.startsGroupAfter(previous: Sent?): Boolean =
  previous == null || previous.userId != userId || (sentAt - previous.sentAt).milliseconds > GROUP_GAP

fun Message?.preview(me: UserId): String {
  if (this == null) return "No messages yet"

  val who = if (userId == me) "You" else userName
  return if (media != null) "$who: Photo" else "$who: $text"
}

internal val Message.notificationText: String
  get() = if (media != null) "$userName sent a photo" else "$userName: $text"
