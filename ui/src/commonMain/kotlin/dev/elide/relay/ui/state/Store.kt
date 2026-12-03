package dev.elide.relay.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import dev.elide.relay.ui.model.Event
import dev.elide.relay.ui.model.Identity
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.model.Media
import dev.elide.relay.ui.model.Message
import dev.elide.relay.ui.model.MessageReply
import dev.elide.relay.ui.model.MessagesReply
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.model.Room
import dev.elide.relay.ui.model.RoomReply
import dev.elide.relay.ui.model.RoomsReply
import dev.elide.relay.ui.model.UserReply
import dev.elide.relay.ui.model.get
import dev.elide.relay.ui.model.json
import dev.elide.relay.ui.model.merged
import dev.elide.relay.ui.model.notificationText
import dev.elide.relay.ui.model.parseEvent
import dev.elide.relay.ui.model.receiving
import dev.elide.relay.ui.model.replacing
import dev.elide.relay.ui.platform.Host
import dev.elide.relay.ui.platform.Request
import dev.elide.relay.ui.platform.Response
import dev.elide.relay.ui.platform.Sound
import dev.elide.relay.ui.platform.lines
import dev.elide.relay.ui.platform.pickImage
import dev.elide.relay.ui.platform.send

private const val NO_SERVER = "Can't reach the server."
private const val IMAGE_CACHE = 48
private val TOAST = 3.5.seconds
private val BACKOFF = listOf(1.seconds, 2.seconds, 4.seconds, 8.seconds, 15.seconds)
private val serverAddress = Regex("""(?:(https?)://)?([a-zA-Z0-9.-]+|\[[0-9a-fA-F:]+\])(?::([0-9]{1,5}))?""")

internal fun serverOrigin(address: String): String? {
  val (scheme, host, port) = serverAddress.matchEntire(address.trim().trimEnd('/'))?.destructured ?: return null
  if (port.isNotEmpty() && port.toInt() !in 1..65535) return null
  val suffix = when {
    port.isNotEmpty() -> ":$port"
    scheme == "https" -> ""
    else -> ":8787"
  }
  return "${scheme.ifEmpty { "http" }}://$host$suffix"
}

/** Must only be used from the main thread. Network, storage and notifications go through [host]. */
class RelayStore(private val host: Host, serverUrl: String) {
  var server = serverUrl.trimEnd('/')
    private set
  private val scope = MainScope()

  var identity by mutableStateOf<Identity?>(null)
    private set

  var rooms by mutableStateOf(emptyList<Room>())
    private set

  /** [rooms] is also empty before the first load, so only treat it as "no rooms" once this is Loaded. */
  var roomsState by mutableStateOf(RoomsState.Loading)
    private set

  var connection by mutableStateOf(Connection.Connecting)
    private set

  var stack by mutableStateOf<List<Screen>>(listOf(Screen.Welcome))
    private set

  private val chatState = mutableStateMapOf<Pin, Chat>()
  val chats: Map<Pin, Chat>
    get() = chatState

  var join by mutableStateOf(JoinState.Idle)
    private set

  var busy by mutableStateOf(false)
    private set

  var error by mutableStateOf<String?>(null)
    private set

  var portraitError by mutableStateOf<String?>(null)
    private set

  /** Messages that are still sending or failed to send, oldest first. */
  var outbox by mutableStateOf(emptyList<Outgoing>())
    private set

  var notice by mutableStateOf<String?>(null)
    private set

  private var foregroundState by mutableStateOf(true)
  var foreground: Boolean
    get() = foregroundState
    set(value) {
      foregroundState = value
      if (value) openPin?.let(::seen)
    }

  private val imageState = mutableStateMapOf<String, ImageBitmap>()
  val images: Map<String, ImageBitmap>
    get() = imageState

  private val imageOrder = ArrayDeque<String>()
  private val failedImages = mutableStateSetOf<String>()
  private val loadingImages = mutableSetOf<String>()

  private var streamJob: Job? = null
  private var noticeJob: Job? = null
  private var listening = false
  private var nextOutgoing = 1L

  /** The room of the chat on top of the stack, if that's what is showing. */
  private val openPin: Pin?
    get() = (stack.last() as? Screen.Chat)?.pin

  fun start() {
    val saved = host.load()?.let { runCatching { json.decodeFromString<Identity>(it) }.getOrNull() }
    if (saved == null) {
      stack = listOf(Screen.Welcome)
      return
    }

    saved.server?.let { server = it }
    identity = saved
    stack = listOf(Screen.Home)

    refresh()
    listen()
  }

  fun refresh() {
    if (roomsState == RoomsState.Failed) roomsState = RoomsState.Loading

    scope.launch {
      val response = call("GET", "/api/rooms")
      when (response.status) {
        200 -> {
          val reply = response.decode<RoomsReply>()
          identity = identity?.copy(user = reply.user)
          updateRooms(reply.rooms)
          roomsState = RoomsState.Loaded
        }
        401 -> signOut()
        else -> if (roomsState == RoomsState.Loading) roomsState = RoomsState.Failed
      }
    }
  }

  fun register(name: String, portrait: Kind, address: String) = exclusively {
    val origin = serverOrigin(address)
      ?: return@exclusively fail(Screen.Welcome, "Enter a server address like relay.local.")
    val request = Request("POST", "$origin/api/users", contentType = "application/json", body = body {
      put("name", name.trim())
      put("portrait", portrait)
    })
    val response = host.send(request)
    if (!response.ok) return@exclusively fail(Screen.Welcome)
    val registered = try {
      response.decode<Identity>()
    } catch (_: SerializationException) {
      return@exclusively fail(Screen.Welcome, "That address didn't return a Relay account.")
    }

    server = origin
    keep(registered.copy(server = origin))
    // Nothing to load for a brand new user.
    roomsState = RoomsState.Loaded
    stack = listOf(Screen.Home)
    refresh()
    listen()
  }

  fun setPortrait(portrait: Kind) {
    val before = identity ?: return
    portraitError = null
    if (before.user.portrait == portrait) return

    keep(before.copy(user = before.user.copy(portrait = portrait)))
    scope.launch {
      val response = call("POST", "/api/profile", body { put("portrait", portrait) })

      // The user picked another portrait in the meantime. That request will deal with the result.
      val current = identity ?: return@launch
      if (current.user.portrait != portrait) return@launch

      if (response.ok) {
        keep(current.copy(user = response.decode<UserReply>().user))
      } else {
        keep(current.copy(user = current.user.copy(portrait = before.user.portrait)))
        portraitError = NO_SERVER
      }
    }
  }

  fun rename(name: String, done: () -> Unit) {
    val current = identity ?: return
    val trimmed = name.trim()
    if (trimmed == current.user.name) return done()

    exclusively {
      val response = call("POST", "/api/profile", body { put("name", trimmed) })
      if (!response.ok) return@exclusively fail(Screen.Home)

      val user = response.decode<UserReply>().user
      identity?.let { keep(it.copy(user = it.user.copy(name = user.name))) }
      done()
    }
  }

  fun reconnect() {
    if (connection != Connection.Offline || identity == null) return

    // While offline the stream job is just sleeping through its back-off, so restart it now.
    streamJob?.cancel()
    streamJob = null
    listen()
  }

  fun clearError() {
    error = null
    portraitError = null
  }

  private fun fail(screen: Screen, message: String = NO_SERVER) {
    if (stack.last() == screen) error = message
  }

  /** Runs [block] with [busy] set, unless something else is already busy. */
  private inline fun exclusively(crossinline block: suspend () -> Unit) {
    if (busy) return

    busy = true
    error = null
    scope.launch {
      try {
        block()
      } finally {
        busy = false
      }
    }
  }

  fun createRoom(name: String, picture: Kind) = exclusively {
    val response =
      call("POST", "/api/rooms", body {
        put("name", name.trim())
        put("picture", picture)
      })

    when (response.status) {
      200 -> entered(response.decode<RoomReply>().room, Screen.NewRoom)
      503 -> fail(Screen.NewRoom, "No PINs left on this server.")
      else -> fail(Screen.NewRoom)
    }
  }

  fun joinRoom(pin: String) {
    if (join == JoinState.Checking) return

    join = JoinState.Checking
    scope.launch {
      val response = call("POST", "/api/rooms/$pin/join")
      when (response.status) {
        200 -> {
          join = JoinState.Idle
          entered(response.decode<RoomReply>().room, Screen.Join)
        }
        400,
        404 -> {
          join = JoinState.Wrong
          host.play(Sound.Denied)
        }
        else -> join = JoinState.Offline
      }
    }
  }

  fun resetJoin() {
    if (join == JoinState.Wrong) join = JoinState.Idle
  }

  fun open(pin: Pin) {
    if (rooms[pin] == null) return
    if (openPin == pin) return

    // This can be called from a notification while any screen is up, so rebuild the stack as Home with the chat on top.
    stack = listOf(Screen.Home, Screen.Chat(pin))
    if (chatState[pin] == null) loadLatest(pin)
    seen(pin)
  }

  fun push(screen: Screen) {
    clearError()
    if (screen == Screen.Join) join = JoinState.Idle
    stack = stack + screen
  }

  fun view(media: Media) = push(Screen.Viewer(media))

  /** Returns false at the root so the platform can handle Back. */
  fun back(): Boolean {
    val top = stack.last()
    if (stack.size < 2 || top == Screen.Home || top == Screen.Welcome) return false

    stack = stack.dropLast(1)
    clearError()
    return true
  }

  fun send(text: String) {
    val pin = openPin ?: return
    deliver(Outgoing.Text(nextOutgoing++, pin, now(), text))
  }

  fun sendImage() {
    val pin = openPin ?: return
    if (uploading(pin)) return

    scope.launch {
      val jpeg = host.pickImage() ?: return@launch
      val preview = withContext(Dispatchers.Default) { host.decodeImage(jpeg) }
      deliver(Outgoing.Photo(nextOutgoing++, pin, now(), jpeg, preview))
    }
  }

  fun retry(id: Long) {
    val item = outbox.firstOrNull { it.id == id && it.failed } ?: return
    if (item is Outgoing.Photo && uploading(item.pin)) return

    deliver(item.withFailed(false))
  }

  fun uploading(pin: Pin): Boolean = outbox.any { it is Outgoing.Photo && it.pin == pin && !it.failed }

  private fun deliver(item: Outgoing) {
    outbox = if (outbox.any { it.id == item.id }) outbox.replacing({ it.id == item.id }) { item } else outbox + item

    scope.launch {
      val response =
        when (item) {
          is Outgoing.Photo -> call("POST", "/api/rooms/${item.pin}/media", item.jpeg, "image/jpeg")
          is Outgoing.Text -> call("POST", "/api/rooms/${item.pin}/messages", body { put("text", item.text) })
        }

      outbox =
        if (posted(response)) outbox.filter { it.id != item.id }
        else outbox.replacing({ it.id == item.id }) { item.withFailed(true) }
    }
  }

  fun loadOlder(pin: Pin) {
    val chat = chatState[pin] ?: return
    if (chat.loading || !chat.more) return
    val before = chat.messages.firstOrNull()?.seq ?: return

    chatState[pin] = chat.copy(loading = true)
    scope.launch {
      val response = call("GET", "/api/rooms/$pin/messages?before=$before")
      val current = chatState[pin] ?: return@launch

      if (response.ok) {
        val page = response.decode<MessagesReply>()
        chatState[pin] = Chat(current.messages.merged(page.messages), page.more, loading = false)
      } else {
        chatState[pin] = current.copy(loading = false)
      }
    }
  }

  fun leaveOrDelete(pin: Pin) {
    val room = rooms[pin] ?: return

    exclusively {
      val response =
        if (room.owner) call("DELETE", "/api/rooms/$pin") else call("POST", "/api/rooms/$pin/leave")
      if (!response.ok) return@exclusively fail(Screen.Chat(pin))

      removed(pin)
      show(if (room.owner) "“${room.name}” was deleted." else "You left “${room.name}”.")
    }
  }

  /** Returns the decoded photo once it has loaded and null until then. The first call for a photo starts the download. */
  fun image(media: Media): ImageBitmap? {
    imageState[media.id]?.let { return it }
    if (media.id in failedImages || !loadingImages.add(media.id)) return null

    scope.launch {
      val response = call("GET", "/api/media/${media.id}")
      val bitmap = if (response.ok) withContext(Dispatchers.Default) { host.decodeImage(response.body) } else null

      loadingImages.remove(media.id)
      if (bitmap == null) {
        failedImages.add(media.id)
        return@launch
      }

      imageState[media.id] = bitmap
      imageOrder.addLast(media.id)
      while (imageOrder.size > IMAGE_CACHE) imageState.remove(imageOrder.removeFirst())
    }

    return null
  }

  fun imageFailed(media: Media): Boolean = media.id in failedImages

  fun formatTime(epochMs: Long): String = host.formatTime(epochMs)

  private fun entered(room: Room, from: Screen) {
    updateRooms(listOf(room) + rooms.filter { it.pin != room.pin })
    host.play(Sound.Joined)
    stack = stack.dropLastWhile { it == from } + Screen.Chat(room.pin)
    if (chatState[room.pin] == null) loadLatest(room.pin)
  }

  private fun posted(response: Response): Boolean {
    if (!response.ok) return false

    val message = response.decode<MessageReply>().message
    mergeMessage(message)
    updateRooms(rooms.receiving(message, read = true))
    host.play(Sound.Sent)
    return true
  }

  private fun mergeMessage(message: Message) {
    val chat = chatState[message.pin] ?: return
    chatState[message.pin] = chat.copy(messages = chat.messages.merged(listOf(message)))
  }

  private fun seen(pin: Pin) {
    host.clearNotifications(pin)

    val room = rooms[pin] ?: return
    if (room.unread > 0) markRead(pin, room.lastSeq)
  }

  private fun markRead(pin: Pin, seq: Long) {
    updateRooms(rooms.replacing({ it.pin == pin }) { it.copy(readSeq = maxOf(it.readSeq, seq)) })
    scope.launch { call("POST", "/api/rooms/$pin/read", body { put("seq", seq) }) }
  }

  fun loadLatest(pin: Pin) {
    chatState[pin] = (chatState[pin] ?: Chat()).copy(loading = true, failed = false)

    scope.launch {
      val response = call("GET", "/api/rooms/$pin/messages")
      val current = chatState[pin] ?: return@launch

      if (response.ok) {
        val page = response.decode<MessagesReply>()
        // If the new page doesn't connect to the messages we already have there would be a gap, so only the page is kept.
        val contiguous = current.messages.isNotEmpty() &&
          (page.messages.isEmpty() || page.messages.first().seq <= current.messages.last().seq + 1)

        chatState[pin] =
          if (contiguous) Chat(current.messages.merged(page.messages), current.more)
          else Chat(page.messages, page.more)
      } else {
        chatState[pin] = current.copy(loading = false, failed = true)
      }
    }
  }

  private fun removed(pin: Pin) {
    updateRooms(rooms.filter { it.pin != pin })
    chatState.remove(pin)
    outbox = outbox.filter { it.pin != pin }

    host.clearNotifications(pin)
    if (Screen.Chat(pin) in stack) stack = listOf(Screen.Home)
  }

  private fun keep(value: Identity) {
    identity = value
    host.save(json.encodeToString(value))
  }

  private fun updateRooms(value: List<Room>) {
    rooms = value

    if (value.isNotEmpty() != listening) {
      listening = value.isNotEmpty()
      host.listen(listening)
    }
  }

  private fun signOut() {
    streamJob?.cancel()
    streamJob = null

    identity = null
    host.save(null)

    updateRooms(emptyList())
    roomsState = RoomsState.Loading
    chatState.clear()
    outbox = emptyList()
    stack = listOf(Screen.Welcome)
  }

  private fun listen() {
    if (streamJob?.isActive == true) return

    streamJob =
      scope.launch {
        var attempt = 0
        while (isActive) {
          val token = identity?.token ?: break
          connection = Connection.Connecting

          host.lines("$server/api/events", token).collectIndexed { index, line ->
            if (index == 0) {
              attempt = 0
              connection = Connection.Online
              refresh()
              failedImages.clear()
              openPin?.let(::loadLatest)
            }

            if (line.startsWith("data: ")) runCatching { parseEvent(line.removePrefix("data: ")) }.onSuccess(::handle)
          }

          connection = Connection.Offline
          delay(BACKOFF[attempt.coerceAtMost(BACKOFF.lastIndex)])
          attempt++
        }
      }
  }

  private fun handle(event: Event) {
    when (event) {
      is Event.Posted -> {
        val message = event.message
        val room = rooms[message.pin] ?: return refresh()

        val read = foreground && openPin == message.pin
        updateRooms(rooms.receiving(message, read))
        mergeMessage(message)

        if (read) {
          markRead(message.pin, message.seq)
          host.play(Sound.Received)
        } else {
          host.notify(message.pin, room.name, message.notificationText)
        }
      }
      is Event.Membership -> updateRooms(rooms.replacing({ it.pin == event.pin }) { it.copy(members = event.members) })
      is Event.Deleted -> {
        val room = rooms[event.pin] ?: return
        val open = Screen.Chat(event.pin) in stack

        removed(event.pin)
        if (open) show("“${room.name}” was deleted.")
      }
      is Event.Profile -> {
        val user = event.user
        fun Message.updated() = if (userId == user.id) copy(userName = user.name, userPortrait = user.portrait) else this

        chatState.keys.toList().forEach { pin ->
          val chat = chatState[pin] ?: return@forEach
          if (chat.messages.none { it.userId == user.id }) return@forEach
          chatState[pin] = chat.copy(messages = chat.messages.map { it.updated() })
        }

        if (rooms.any { it.last?.userId == user.id }) updateRooms(rooms.map { it.copy(last = it.last?.updated()) })
      }
    }
  }

  private fun show(text: String) {
    notice = text
    noticeJob?.cancel()
    noticeJob =
      scope.launch {
        delay(TOAST)
        notice = null
      }
  }

  private suspend fun call(
    method: String,
    path: String,
    body: ByteArray? = null,
    contentType: String? = if (body == null) null else "application/json",
  ): Response {
    val response = host.send(Request(method, server + path, identity?.token, contentType, body))

    // Any response means the server is reachable again, so reconnect the stream right away.
    if (response.reached) reconnect()
    return response
  }
}

private fun now(): Long = Clock.System.now().toEpochMilliseconds()

private inline fun <reified T> Response.decode(): T = json.decodeFromString<T>(body.decodeToString())

private fun body(build: JsonObjectBuilder.() -> Unit): ByteArray = buildJsonObject(build).toString().encodeToByteArray()

private fun JsonObjectBuilder.put(key: String, kind: Kind) = put(key, json.encodeToJsonElement(kind))
