package dev.elide.relay.ui.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.SerializationException

class ModelTest {
  private val now = 1_800_000_000_000L

  private fun message(seq: Long, userId: Long = 2, sentAt: Long = now, pin: String = "4821", text: String = "hi") =
    Message(Pin(pin), seq, UserId(userId), if (userId == 1L) "Ana" else "Jo", sentAt, text)

  @Test
  fun `parseEvent ignores fields it does not know`() {
    val event =
      parseEvent(
        """{"type":"message","message":{"pin":"4821","seq":3,"userId":2,"userName":"Jo","sentAt":1800000000000,""" +
          """"text":"","media":{"id":"ab","width":800,"height":600,"bytes":1234}},"extra":true}"""
      )

    assertIs<Event.Posted>(event)
    assertEquals(Media("ab", 800, 600), event.message.media)
    assertEquals(3, event.message.seq)
  }

  @Test
  fun `joined and left carry the room and its new member count`() {
    val joined = parseEvent("""{"type":"joined","pin":"4821","user":{"id":2,"name":"Jo"},"members":3}""")
    val left = parseEvent("""{"type":"left","pin":"4821","user":{"id":2,"name":"Jo"},"members":2}""")

    assertEquals(Event.Joined(Pin("4821"), 3), joined)
    assertEquals(Event.Left(Pin("4821"), 2), left)
  }

  @Test
  fun `parseEvent throws on text that is not an event`() {
    assertFailsWith<SerializationException> { parseEvent("<html>502</html>") }
    assertFailsWith<SerializationException> { parseEvent("""{"type":"typing","pin":"4821"}""") }
  }

  @Test
  fun `unknown kind names decode to the default`() {
    val event = parseEvent("""{"type":"profile","user":{"id":2,"name":"Jo","portrait":"moon"}}""")
    assertIs<Event.Profile>(event)
    assertEquals(Kind.Moon, event.user.portrait)

    val room = json.decodeFromString<Room>("""{"pin":"4821","name":"Weekend","picture":"comet"}""")
    assertEquals(Kind.Leaf, room.picture)

    val message = json.decodeFromString<Message>("""{"pin":"4821","seq":1,"userId":2,"userName":"Jo","sentAt":0}""")
    assertEquals(Kind.Gem, message.userPortrait)
  }

  @Test
  fun `receiving moves the room to the front and updates unread`() {
    val rooms = listOf(Room(Pin("1111"), "Work", lastSeq = 4, readSeq = 4), Room(Pin("4821"), "Weekend", lastSeq = 2, readSeq = 2))
    val unread = rooms.receiving(message(3, sentAt = now), read = false)

    assertEquals(listOf("4821", "1111"), unread.map { it.pin.value })
    assertEquals(1, unread.first().unread)
    assertEquals(now, unread.first().activityAt)
    assertEquals(message(3), unread.first().last)

    assertEquals(0, rooms.receiving(message(3), read = true).first().unread)
    assertSame(rooms, rooms.receiving(message(1, pin = "0000"), read = false))
  }

  @Test
  fun `merging drops duplicates and sorts by seq`() {
    val merged = listOf(message(3), message(1)).merged(listOf(message(2), message(3, text = "again")))
    assertEquals(listOf(1L, 2L, 3L), merged.map { it.seq })
  }

  @Test
  fun `a new group starts on sender change or after five minutes`() {
    val first = message(1, userId = 2, sentAt = now)

    assertTrue(first startsGroupAfter null)
    assertFalse(message(2, userId = 2, sentAt = now + 4 * 60_000) startsGroupAfter first)
    assertTrue(message(2, userId = 2, sentAt = now + 6 * 60_000) startsGroupAfter first)
    assertTrue(message(2, userId = 1, sentAt = now + 1_000) startsGroupAfter first)
  }

  @Test
  fun `preview starts with the sender name or You`() {
    val photo = message(1).copy(text = "", media = Media("ab", 1, 1))
    val nothing: Message? = null

    assertEquals("Jo: hi", message(1).preview(me = UserId(1)))
    assertEquals("You: hi", message(1, userId = 1).preview(me = UserId(1)))
    assertEquals("Jo: Photo", photo.preview(me = UserId(1)))
    assertEquals("You: Photo", photo.preview(me = UserId(2)))
    assertEquals("No messages yet", nothing.preview(me = UserId(1)))
  }

  @Test
  fun `caption uses the singular for one person`() {
    assertEquals("PIN 4821 · 1 person", Room(Pin("4821"), "Weekend", members = 1).caption)
    assertEquals("PIN 4821 · 2 people", Room(Pin("4821"), "Weekend", members = 2).caption)
  }

  @Test
  fun `timeAgo formats minutes hours and days and treats the future as now`() {
    assertEquals("now", timeAgo(59_999.milliseconds))
    assertEquals("4 min", timeAgo(4.minutes))
    assertEquals("2 h", timeAgo(2.hours))
    assertEquals("3 d", timeAgo(3.days))
    assertEquals("now", timeAgo(-4.seconds))
  }
}
