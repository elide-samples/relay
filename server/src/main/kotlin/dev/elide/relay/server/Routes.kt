package dev.elide.relay.server

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.respondResource
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.writeStringUtf8
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import dev.elide.relay.engine.RelayEngine
import dev.elide.relay.engine.Reply
import dev.elide.relay.engine.Status

private const val MAX_JSON_BYTES = 16L * 1024
private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
private val PING = 20.seconds

private val json = Json { ignoreUnknownKeys = true }

/** What the engine answers a request with. [reply] goes back to the caller and [event] to every user id in [notify]. */
@Serializable
private class Envelope(val reply: JsonElement, val event: JsonElement? = null, val notify: List<Long> = emptyList())

@Serializable private class WhoAmI(val user: Id)

@Serializable private class Id(val id: Long)

@Serializable private class StoreStats(val rooms: JsonElement, val messages: JsonElement, val mediaBytes: JsonElement)

internal fun Application.relay(engine: RelayEngine, hub: Hub, machineKey: String, machineRoom: JsonObject) {
  val mcpRequests = AtomicLong()
  routing {
    relayMcp(engine, hub, mcpRequests, machineKey)
    get("/api/machine-room") {
      call.response.header(HttpHeaders.CacheControl, "no-store")
      if (call.hasMachineKey(machineKey)) call.respondText(machineRoom.toString(), ContentType.Application.Json)
      else {
        call.response.header(HttpHeaders.WWWAuthenticate, "Bearer realm=\"Relay\"")
        call.error(HttpStatusCode.Unauthorized, "A valid machine key is required")
      }
    }
    with(Api(engine, hub)) {
      post("/api/users") { call.jsonCommand("register", "name", "portrait") }
      post("/api/profile") { call.jsonCommand("profile", "name", "portrait") }

      get("/api/rooms") { call.command("rooms") }
      post("/api/rooms") { call.jsonCommand("create", "name", "picture") }

      route("/api/rooms/{pin}") {
        post("/join") { call.command("join") { put("pin", call.pin) } }
        post("/leave") { call.command("leave") { put("pin", call.pin) } }
        delete { call.command("delete") { put("pin", call.pin) } }

        get("/messages") {
          call.command("messages") {
            put("pin", call.pin)
            call.request.queryParameters["before"]?.toLongOrNull()?.let { put("before", it) }
            call.request.queryParameters["limit"]?.toLongOrNull()?.let { put("limit", it) }
          }
        }
        post("/messages") { call.jsonCommand("post", "text", pin = call.pin) }
        post("/read") { call.jsonCommand("read", "seq", pin = call.pin) }
        post("/media") { call.upload() }
      }

      get("/api/media/{id}") { call.command("media") { put("id", call.parameters["id"].orEmpty()) } }

      get("/api/events") {
        val me = call.query<WhoAmI>("whoami") ?: return@get
        call.streamEvents(hub, me.user.id)
      }

      get("/api/stats") {
        val store = call.query<StoreStats>("stats") ?: return@get
        val body = buildJsonObject {
          put("online", hub.online)
          put("mcpRequests", mcpRequests.get())
          put("rooms", store.rooms)
          put("messages", store.messages)
          put("mediaBytes", store.mediaBytes)
        }

        call.response.header(HttpHeaders.CacheControl, "no-cache")
        call.respondText(body.toString(), ContentType.Application.Json)
      }
    }
    get("/api/health") { call.respondText("""{"status":"ok"}""", ContentType.Application.Json) }

    staticResources("/", "site")
    get("/dashboard") {
      call.response.header(HttpHeaders.CacheControl, "no-store")
      call.response.header("Referrer-Policy", "no-referrer")
      call.response.header("X-Frame-Options", "DENY")
      call.respondResource("dashboard.html")
    }
  }
}

private suspend fun ApplicationCall.streamEvents(hub: Hub, userId: Long) {
  val channel = hub.open(userId)
  try {
    response.header(HttpHeaders.CacheControl, "no-cache")
    respondBytesWriter(ContentType.Text.EventStream) {
      writeStringUtf8(": connected\n\n")
      flush()

      while (true) {
        val next = withTimeoutOrNull(PING) { channel.receiveCatching() }
        when {
          next == null -> writeStringUtf8(": ping\n\n")
          next.isClosed -> break
          else -> writeStringUtf8("data: ${next.getOrThrow()}\n\n")
        }
        flush()
      }
    }
  } finally {
    hub.close(userId, channel)
  }
}

/** Bring it into scope with `with` to call its functions on an [ApplicationCall]. */
private class Api(private val engine: RelayEngine, private val hub: Hub) {
  suspend fun ApplicationCall.command(op: String, build: JsonObjectBuilder.() -> Unit = {}) {
    deliver(ask(op, build))
  }

  /** Runs [op] and decodes its reply, or responds with the engine's error and returns null. */
  suspend inline fun <reified T> ApplicationCall.query(op: String): T? =
    when (val reply = ask(op) {}) {
      is Reply.Json -> json.decodeFromJsonElement<T>(publish(reply, hub))
      is Reply.Failure -> {
        engineError(reply)
        null
      }
      is Reply.Image -> error("$op answered with an image")
    }

  suspend fun ApplicationCall.deliver(reply: Reply) {
    when (reply) {
      is Reply.Failure -> engineError(reply)
      is Reply.Json -> respondText(publish(reply, hub).toString(), ContentType.Application.Json)
      is Reply.Image -> {
        response.header(HttpHeaders.CacheControl, "private, max-age=31536000, immutable")
        respondBytes(reply.bytes, ContentType.parse(reply.mime))
      }
    }
  }

  suspend fun ApplicationCall.jsonCommand(op: String, vararg fields: String, pin: String? = null) {
    val length = request.header(HttpHeaders.ContentLength)?.toLongOrNull()
    if (length == null || length > MAX_JSON_BYTES) {
      return error(HttpStatusCode.PayloadTooLarge, "the request is too large")
    }

    val body = runCatching { Json.parseToJsonElement(receiveText()).jsonObject }.getOrNull()
    if (body == null) return error(HttpStatusCode.BadRequest, "the request is not valid JSON")

    command(op) {
      if (pin != null) put("pin", pin)
      for (field in fields) body[field]?.let { put(field, it) }
    }
  }

  suspend fun ApplicationCall.upload() {
    val length = request.header(HttpHeaders.ContentLength)?.toLongOrNull()
    if (length == null || length > MAX_IMAGE_BYTES) {
      return error(HttpStatusCode.PayloadTooLarge, "the image is larger than 8 MiB")
    }

    val image = receive<ByteArray>()
    val meta = buildJsonObject {
      token(this@upload)
      put("pin", pin)
    }.toString().toByteArray()

    deliver(withContext(Dispatchers.IO) { engine.putMedia(meta, image) })
  }

  suspend fun ApplicationCall.ask(op: String, build: JsonObjectBuilder.() -> Unit): Reply {
    val request = buildJsonObject {
      token(this@ask)
      put("op", op)
      build()
    }.toString().toByteArray()

    return withContext(Dispatchers.IO) { engine.request(request) }
  }
}

/** Publish exactly the engine's committed event, whether the sender used REST or MCP. */
internal fun publish(reply: Reply.Json, hub: Hub): JsonElement {
  val envelope = json.decodeFromString<Envelope>(reply.bytes.decodeToString())
  val event = envelope.event
  if (event != null && event != JsonNull) hub.send(envelope.notify, event.toString())
  return envelope.reply
}

private val ApplicationCall.pin: String
  get() = parameters["pin"].orEmpty()

private fun JsonObjectBuilder.token(call: ApplicationCall) {
  val authorization = call.request.header(HttpHeaders.Authorization) ?: return
  if (authorization.startsWith("Bearer ")) put("token", authorization.removePrefix("Bearer ").trim())
}

private suspend fun ApplicationCall.engineError(reply: Reply.Failure) {
  val status =
    when (reply.status) {
      Status.OK -> HttpStatusCode.OK
      Status.INVALID -> HttpStatusCode.BadRequest
      Status.UNAUTHORIZED -> HttpStatusCode.Unauthorized
      Status.FORBIDDEN -> HttpStatusCode.Forbidden
      Status.NOT_FOUND -> HttpStatusCode.NotFound
      Status.TOO_LARGE -> HttpStatusCode.PayloadTooLarge
      Status.FULL -> HttpStatusCode.ServiceUnavailable
      Status.FAILED -> HttpStatusCode.InternalServerError
    }

  error(status, reply.message)
}

private suspend fun ApplicationCall.error(status: HttpStatusCode, reason: String) {
  respondText(buildJsonObject { put("error", reason) }.toString(), ContentType.Application.Json, status)
}
