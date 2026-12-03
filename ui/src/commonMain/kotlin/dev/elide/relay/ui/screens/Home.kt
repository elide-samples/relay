package dev.elide.relay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.time.Duration.Companion.milliseconds
import dev.elide.relay.ui.components.AppIcon
import dev.elide.relay.ui.components.Badge
import dev.elide.relay.ui.components.BottomSheet
import dev.elide.relay.ui.components.Button
import dev.elide.relay.ui.components.ButtonStyle
import dev.elide.relay.ui.components.ErrorLine
import dev.elide.relay.ui.components.FieldLabel
import dev.elide.relay.ui.components.Icon
import dev.elide.relay.ui.components.IconGlyph
import dev.elide.relay.ui.components.KindPicker
import dev.elide.relay.ui.components.Listing
import dev.elide.relay.ui.components.LoadFailed
import dev.elide.relay.ui.components.Loading
import dev.elide.relay.ui.components.OfflineChip
import dev.elide.relay.ui.components.Pill
import dev.elide.relay.ui.components.Portrait
import dev.elide.relay.ui.components.StatusChip
import dev.elide.relay.ui.components.TextInput
import dev.elide.relay.ui.components.Toast
import dev.elide.relay.ui.components.rememberLast
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.model.Room
import dev.elide.relay.ui.model.User
import dev.elide.relay.ui.model.UserId
import dev.elide.relay.ui.model.preview
import dev.elide.relay.ui.model.timeAgo
import dev.elide.relay.ui.state.Connection
import dev.elide.relay.ui.state.RoomsState
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.bottomInsets
import dev.elide.relay.ui.theme.ground
import dev.elide.relay.ui.theme.rememberPress
import dev.elide.relay.ui.theme.screenInsets
import dev.elide.relay.ui.theme.surface
import dev.elide.relay.ui.theme.tap

@Composable
fun HomeScreen(
  rooms: List<Room>,
  roomsState: RoomsState,
  me: User,
  connection: Connection,
  notice: String?,
  now: Long,
  busy: Boolean,
  error: String?,
  portraitError: String?,
  onNewRoom: () -> Unit,
  onJoin: () -> Unit,
  onOpen: (Pin) -> Unit,
  onReconnect: () -> Unit,
  onReload: () -> Unit,
  onPortrait: (Kind) -> Unit,
  onEdit: () -> Unit,
  onRename: (name: String, done: () -> Unit) -> Unit,
  initialProfile: Boolean = false,
) {
  val c = Relay.colors
  var profile by rememberSaveable { mutableStateOf(initialProfile) }
  val close = {
    profile = false
    onEdit()
  }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().screenInsets()) {
      Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(34.dp)
        Spacer(Modifier.size(10.dp))
        BasicText("Relay", Modifier.weight(1f), style = Relay.type.heading(19))
        StatusChip(connection, onReconnect)
        Spacer(Modifier.size(10.dp))

        val press = rememberPress()
        Portrait(
          me.portrait,
          38.dp,
          Modifier.surface(CircleShape, Color.Transparent).tap(press) {
            onEdit()
            profile = true
          },
        )
      }

      BasicText("Rooms", Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 12.dp), style = Relay.type.heading(40))
      val dockClearance = 120.dp
      val listing =
        when {
          rooms.isNotEmpty() -> Listing.Items
          roomsState == RoomsState.Loaded -> Listing.Empty
          roomsState == RoomsState.Failed -> Listing.Failed
          else -> Listing.Loading
        }

      AnimatedContent(
        listing,
        Modifier.fillMaxWidth().weight(1f),
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
      ) { shown ->
        when (shown) {
          Listing.Loading -> Loading(Modifier.padding(bottom = dockClearance))
          Listing.Failed ->
            LoadFailed(
              "Couldn't load your rooms.",
              onReload,
              Modifier.padding(start = 28.dp, end = 28.dp, top = 40.dp, bottom = dockClearance),
              Arrangement.Top,
            )
          Listing.Empty -> EmptyRooms()
          Listing.Items ->
            LazyColumn(
              Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(2.dp),
              contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = dockClearance),
            ) {
              // The key is the plain string because Android can only save and restore basic types.
              items(rooms, key = { it.pin.value }) { room -> RoomRow(room, me.id, now, Modifier.animateItem()) { onOpen(room.pin) } }
            }
        }
      }
    }

    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
      AnimatedVisibility(
        visible = notice != null,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
      ) {
        // Keep the text around while the toast animates out.
        Toast(rememberLast(notice).orEmpty(), Modifier.padding(horizontal = 20.dp))
      }
      Row(
        Modifier.fillMaxWidth().ground().padding(start = 20.dp, end = 20.dp, top = 14.dp).bottomInsets(34.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button("New room", onNewRoom, Modifier.weight(1f), icon = Icon.Plus, fontSize = 17)
        Button("Join room", onJoin, Modifier.weight(1f), style = ButtonStyle.Secondary, icon = Icon.LogIn, fontSize = 17)
      }
    }

    BottomSheet(profile, onDismiss = close) {
      // Keyed on profile so the field goes back to the saved name every time the sheet opens.
      var name by rememberSaveable(profile) { mutableStateOf(me.name) }
      val ready = name.isNotBlank() && !busy
      val done = { if (ready) onRename(name, close) }

      Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText("Your profile", Modifier.weight(1f), style = Relay.type.heading(25))
        OfflineChip(connection, onReconnect)
      }
      Spacer(Modifier.height(4.dp))
      BasicText("Friends see these next to your messages.", style = Relay.type.body(14, color = c.neutral[700]))

      Spacer(Modifier.height(22.dp))
      KindPicker(Kind.portraits, me.portrait, onPortrait)
      ErrorLine(portraitError, Modifier.align(Alignment.CenterHorizontally), PaddingValues(top = 16.dp))

      Spacer(Modifier.height(24.dp))
      FieldLabel("Your name")
      TextInput(
        name,
        {
          name = it
          onEdit()
        },
        placeholder = "e.g. Sam",
        maxLength = 24,
        error = error != null,
        onDone = done,
      )
      ErrorLine(error, padding = PaddingValues(start = 16.dp, top = 10.dp))

      Spacer(Modifier.height(24.dp))
      Button("Done", done, Modifier.fillMaxWidth(), enabled = ready, height = 56.dp, fontSize = 17)
    }
  }
}

@Composable
private fun EmptyRooms() {
  val c = Relay.colors
  Column(
    Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 40.dp, bottom = 120.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(Modifier.size(120.dp).surface(CircleShape, c.coral[200], c.soft), contentAlignment = Alignment.Center) {
      IconGlyph(Icon.MessagesSquare, c.coral[700], 48.dp)
    }
    Spacer(Modifier.height(24.dp))
    BasicText("No rooms yet.", style = Relay.type.heading(25))
    Spacer(Modifier.height(6.dp))
    BasicText(
      "Start a room, or join a friend's with their 4-digit PIN.",
      Modifier.widthIn(max = 260.dp),
      style = Relay.type.body(15, color = c.neutral[700]).copy(textAlign = TextAlign.Center),
    )
  }
}

private val RowShape = RoundedCornerShape(28.dp)

@Composable
private fun RoomRow(room: Room, me: UserId, now: Long, modifier: Modifier, onClick: () -> Unit) {
  val c = Relay.colors
  val unread = room.unread > 0
  val press = rememberPress()

  Row(
    modifier.fillMaxWidth().surface(RowShape, if (press.pressed) c.surface else Color.Transparent).tap(press, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Portrait(room.picture, 54.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
          room.name,
          Modifier.weight(1f, fill = false),
          style = Relay.type.body(17, if (unread) FontWeight.Bold else FontWeight.SemiBold, lineHeight = 1.3f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        BasicText(
          room.pin.value,
          Modifier.surface(Pill, c.neutral[200]).padding(horizontal = 8.dp, vertical = 2.dp),
          style = Relay.type.body(11, FontWeight.SemiBold, c.neutral[700], lineHeight = 1.4f).copy(letterSpacing = 0.06.em),
        )
      }
      BasicText(
        room.last.preview(me),
        style =
          if (unread) Relay.type.body(14, FontWeight.SemiBold, lineHeight = 1.4f)
          else Relay.type.body(14, color = c.neutral[700], lineHeight = 1.4f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
      BasicText(timeAgo((now - room.activityAt).milliseconds), style = Relay.type.body(12, color = c.neutral[600], lineHeight = 1.4f))
      Badge(room.unread)
    }
  }
}
