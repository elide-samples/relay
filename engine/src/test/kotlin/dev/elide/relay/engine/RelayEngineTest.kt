package dev.elide.relay.engine

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

@OptIn(ExperimentalPathApi::class)
class RelayEngineTest {
  private val directory: Path = Files.createTempDirectory("relay-engine-test-")

  @AfterTest
  fun cleanUp() {
    directory.deleteRecursively()
  }

  private fun RelayEngine.ask(json: String): String =
    when (val reply = request(json.toByteArray())) {
      is Reply.Json -> reply.bytes.decodeToString()
      is Reply.Failure -> fail("${reply.status}: ${reply.message}")
      is Reply.Image -> fail("expected JSON but got ${reply.mime}")
    }

  /** The first string value of [key] in [json]. */
  private fun field(json: String, key: String): String =
    Regex(""""$key":"([^"]*)"""").find(json)?.groupValues?.get(1) ?: error("no $key in $json")

  private fun RelayEngine.register(name: String): String = field(ask("""{"op":"register","name":"$name"}"""), "token")

  private fun RelayEngine.create(token: String): String =
    field(ask("""{"op":"create","token":"$token","name":"Weekend"}"""), "pin")

  @Test
  fun `join by pin and read messages`() {
    RelayEngine.open(directory).use { engine ->
      val ana = engine.register("Ana")
      val jo = engine.register("Jo")
      val pin = engine.create(ana)

      assertTrue(engine.ask("""{"op":"join","token":"$jo","pin":"$pin"}""").contains(""""members":2"""))

      engine.ask("""{"op":"post","token":"$jo","pin":"$pin","text":"hi"}""")
      val messages = engine.ask("""{"op":"messages","token":"$ana","pin":"$pin"}""")
      assertTrue(messages.contains(""""text":"hi""""), messages)
      assertTrue(messages.contains(""""userName":"Jo""""), messages)
    }
  }

  @Test
  fun `unknown pin is NOT_FOUND`() {
    RelayEngine.open(directory).use { engine ->
      val ana = engine.register("Ana")
      val jo = engine.register("Jo")
      val pin = engine.create(ana)
      val wrong = ((pin.toInt() + 1) % 10_000).toString().padStart(4, '0')

      val refused = assertIs<Reply.Failure>(engine.request("""{"op":"join","token":"$jo","pin":"$wrong"}""".toByteArray()))
      assertEquals(Status.NOT_FOUND, refused.status)
    }
  }

  @Test
  fun `uploaded image comes back unchanged`() {
    RelayEngine.open(directory).use { engine ->
      val ana = engine.register("Ana")
      val pin = engine.create(ana)

      val posted = assertIs<Reply.Json>(engine.putMedia("""{"token":"$ana","pin":"$pin"}""".toByteArray(), png))
      val text = posted.bytes.decodeToString()
      assertTrue(listOf("width", "height").all { Regex(""""$it":1[,}]""").containsMatchIn(text) }, text)

      val media = assertIs<Reply.Image>(engine.request("""{"op":"media","token":"$ana","id":"${field(text, "id")}"}""".toByteArray()))
      assertEquals("image/png", media.mime)
      assertContentEquals(png, media.bytes)
    }
  }

  @Test
  fun `rooms survive closing and reopening the engine`() {
    val (ana, pin) = RelayEngine.open(directory).use { engine -> engine.register("Ana").let { it to engine.create(it) } }

    RelayEngine.open(directory).use { engine ->
      assertTrue(engine.ask("""{"op":"rooms","token":"$ana"}""").contains(""""pin":"$pin""""))
    }
  }

  /** A 1×1 PNG. */
  private val png =
    byteArrayOf(
      0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52, 0x00,
      0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(), 0x89.toByte(),
      0x00, 0x00, 0x00, 0x0D, 0x49, 0x44, 0x41, 0x54, 0x78, 0x9C.toByte(), 0x63, 0xF8.toByte(), 0xCF.toByte(),
      0xC0.toByte(), 0xF0.toByte(), 0x1F, 0x00, 0x05, 0x00, 0x01, 0xFF.toByte(), 0x89.toByte(), 0x99.toByte(), 0x3D,
      0x1D, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )
}
