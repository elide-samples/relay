package dev.elide.relay.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.model.Media
import dev.elide.relay.ui.model.Message
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.model.Room
import dev.elide.relay.ui.model.User
import dev.elide.relay.ui.model.UserId
import dev.elide.relay.ui.screens.ChatScreen
import dev.elide.relay.ui.screens.HomeScreen
import dev.elide.relay.ui.screens.JoinScreen
import dev.elide.relay.ui.screens.NewRoomScreen
import dev.elide.relay.ui.screens.SheetStep
import dev.elide.relay.ui.screens.ViewerScreen
import dev.elide.relay.ui.screens.WelcomeScreen
import dev.elide.relay.ui.state.Chat
import dev.elide.relay.ui.state.Connection
import dev.elide.relay.ui.state.JoinState
import dev.elide.relay.ui.state.Outgoing
import dev.elide.relay.ui.state.RoomsState
import dev.elide.relay.ui.theme.RelayTheme
import dev.elide.relay.ui.theme.ground

// To launch one of these on a device:
// adb shell am start -n dev.elide.relay.app/androidx.compose.ui.tooling.PreviewActivity --es composable dev.elide.relay.app.PreviewsKt.<Name>

private const val NOON = 1_763_460_000_000L
private const val MINUTE = 60_000L
private const val NOW = NOON + 10 * MINUTE

private val sam = User(UserId(1), "Sam", Kind.Gem)
private val joId = UserId(2)
private val weekendPin = Pin("4821")

private val photo = Media("photo", 900, 675)

private fun jo(seq: Long, minute: Int, text: String = "", media: Media? = null) =
  Message(weekendPin, seq, joId, "Jo", NOON + minute * MINUTE, text, media, userPortrait = Kind.Moon)

private fun mine(pin: Pin, seq: Long, minute: Int, text: String) = Message(pin, seq, sam.id, sam.name, NOON + minute * MINUTE, text)

private val messages =
  listOf(
    jo(1, 5, "Are we still on for Saturday?"),
    mine(weekendPin, 2, 6, "Yes! Picnic at noon."),
    mine(weekendPin, 3, 6, "I'll bring the blanket."),
    jo(4, 9, media = photo),
    jo(5, 9, "Perfect, see you there"),
  )

private val weekend =
  Room(weekendPin, "Weekend", Kind.Hill, owner = true, members = 2, lastSeq = 5, readSeq = 3, last = messages.last(), activityAt = NOW - MINUTE)

private val bookClub =
  Room(
    Pin("1907"),
    "Book club",
    Kind.Stripes,
    members = 3,
    lastSeq = 1,
    readSeq = 1,
    last = mine(Pin("1907"), 1, -110, "Chapter 3 by Friday"),
    activityAt = NOW - 2 * 3_600_000L,
  )

private val seedRooms = listOf(weekend, bookClub, Room(Pin("0350"), "Climbing", Kind.Trio, members = 4, activityAt = NOW - 3 * 86_400_000L))

private val sample: ImageBitmap by lazy {
  val bitmap = Bitmap.createBitmap(900, 675, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)

  val sky = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 675f, 0xFF94B6FE.toInt(), 0xFFF0F5FF.toInt(), Shader.TileMode.CLAMP) }
  canvas.drawRect(0f, 0f, 900f, 675f, sky)
  canvas.drawCircle(640f, 190f, 70f, Paint().apply { color = 0xFFFE997B.toInt() })
  canvas.drawOval(-200f, 420f, 1100f, 1100f, Paint().apply { color = 0xFF405B96.toInt() })

  bitmap.asImageBitmap()
}

@Composable
private fun Frame(dark: Boolean = false, content: @Composable () -> Unit) {
  RelayTheme(Relay.fonts, dark) { Box(Modifier.fillMaxSize().ground()) { content() } }
}

@Composable
private fun Rooms(
  rooms: List<Room> = seedRooms,
  connection: Connection = Connection.Online,
  notice: String? = null,
  profile: Boolean = false,
  error: String? = null,
  portraitError: String? = null,
  loaded: Boolean = true,
) =
  HomeScreen(
    rooms,
    if (loaded) RoomsState.Loaded else RoomsState.Failed,
    sam,
    connection,
    notice,
    NOW,
    busy = false,
    error = error,
    portraitError = portraitError,
    onNewRoom = {},
    onJoin = {},
    onOpen = {},
    onReconnect = {},
    onReload = {},
    onPortrait = {},
    onEdit = {},
    onRename = { _, _ -> },
    initialProfile = profile,
  )

@Composable
private fun Conversation(
  room: Room = weekend,
  chat: Chat = Chat(messages),
  outbox: List<Outgoing> = emptyList(),
  unavailable: Boolean = false,
  sheet: SheetStep = SheetStep.Closed,
  connection: Connection = Connection.Online,
  error: String? = null,
) =
  ChatScreen(
    room = room,
    me = sam.id,
    chat = chat,
    outbox = outbox,
    uploading = outbox.any { it is Outgoing.Photo && !it.failed },
    connection = connection,
    busy = false,
    error = error,
    image = { if (unavailable) null else sample },
    imageFailed = { unavailable },
    formatTime = { "12:" + ((it - NOON) / MINUTE).toString().padStart(2, '0') },
    onBack = {},
    onSend = {},
    onPhoto = {},
    onRetry = {},
    onOlder = {},
    onView = {},
    onLeaveOrDelete = {},
    onReconnect = {},
    onReload = {},
    onEdit = {},
    initialSheet = sheet,
  )

@Composable
private fun NewRoom(error: String? = null, connection: Connection = Connection.Online, name: String = "") =
  NewRoomScreen(false, error, connection, onBack = {}, onEdit = {}, onCreate = { _, _ -> }, onReconnect = {}, initialName = name)

@Composable
private fun Join(state: JoinState, connection: Connection = Connection.Online) = JoinScreen(state, connection, {}, {}, {}, {})

private fun sending(failed: Boolean, text: String = "", photo: Boolean = false): Outgoing =
  if (photo) Outgoing.Photo(1, weekendPin, NOON + 11 * MINUTE, ByteArray(1), sample, failed)
  else Outgoing.Text(1, weekendPin, NOON + 11 * MINUTE, text, failed)

@Preview(widthDp = 390, heightDp = 844) @Composable private fun WelcomePreview() = Frame { WelcomeScreen(false, null, {}, "http://10.0.2.2:8787", { _, _, _ -> }) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun WelcomeServerErrorPreview() = Frame { WelcomeScreen(false, "Can't reach the server.", {}, "http://10.0.2.2:8787", { _, _, _ -> }, initialName = "Sam") }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun RoomsPreview() = Frame { Rooms() }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RoomsDeletedConnectingPreview() = Frame { Rooms(seedRooms.drop(1), Connection.Connecting, "“Weekend” was deleted.") }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RoomsEmptyOfflinePreview() = Frame { Rooms(emptyList(), Connection.Offline) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RoomsNotLoadedPreview() = Frame { Rooms(emptyList(), Connection.Offline, loaded = false) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun ProfilePreview() = Frame { Rooms(profile = true) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ProfileOfflinePreview() = Frame { Rooms(connection = Connection.Offline, profile = true, error = "Can't reach the server.") }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ProfilePortraitNotSavedPreview() = Frame {
  Rooms(connection = Connection.Offline, profile = true, portraitError = "Can't reach the server.")
}

@Preview(widthDp = 390, heightDp = 844) @Composable private fun NewRoomPreview() = Frame { NewRoom() }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun NewRoomNoPinsPreview() = Frame { NewRoom("No PINs left on this server.", name = "Road trip") }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun NewRoomOfflinePreview() = Frame { NewRoom("Can't reach the server.", Connection.Offline, "Road trip") }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun JoinPreview() = Frame { Join(JoinState.Idle) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun JoinNoRoomPreview() = Frame { Join(JoinState.Wrong) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun JoinServerErrorPreview() = Frame { Join(JoinState.Offline, Connection.Offline) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun ChatPreview() = Frame { Conversation() }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ChatNewRoomPreview() = Frame { Conversation(Room(Pin("5562"), "Road trip", Kind.Door, owner = true), Chat()) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ChatNotSentPreview() = Frame { Conversation(outbox = listOf(sending(failed = true, text = "Running 5 min late"))) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ChatPhotoUploadingPreview() = Frame { Conversation(outbox = listOf(sending(failed = false, photo = true))) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ChatPhotoNotSentPreview() = Frame { Conversation(outbox = listOf(sending(failed = true, photo = true))) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun ChatPhotoUnavailablePreview() = Frame { Conversation(unavailable = true) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ChatOfflinePreview() = Frame {
  Conversation(outbox = listOf(sending(failed = true, text = "Running 5 min late")), connection = Connection.Offline)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ChatNotLoadedPreview() = Frame { Conversation(chat = Chat(failed = true), connection = Connection.Offline) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun RoomMenuOwnerPreview() = Frame { Conversation(sheet = SheetStep.Open) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RoomMenuMemberPreview() = Frame { Conversation(bookClub, Chat(listOf(bookClub.last!!)), sheet = SheetStep.Open) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RoomMenuNotLeftPreview() = Frame {
  Conversation(bookClub, Chat(listOf(bookClub.last!!)), sheet = SheetStep.Open, error = "Can't reach the server.")
}

@Preview(widthDp = 390, heightDp = 844) @Composable private fun DeleteConfirmPreview() = Frame { Conversation(sheet = SheetStep.Confirm) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun PhotoViewerPreview() = Frame { ViewerScreen(sample) {} }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun DarkWelcomePreview() = Frame(dark = true) { WelcomeScreen(false, null, {}, "http://10.0.2.2:8787", { _, _, _ -> }) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun DarkRoomsPreview() = Frame(dark = true) { Rooms() }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun DarkJoinNoRoomPreview() = Frame(dark = true) { Join(JoinState.Wrong) }

@Preview(widthDp = 390, heightDp = 844) @Composable private fun DarkChatPreview() = Frame(dark = true) { Conversation() }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun DarkRoomMenuPreview() = Frame(dark = true) { Conversation(sheet = SheetStep.Open) }
