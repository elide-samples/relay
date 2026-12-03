package dev.elide.relay.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import dev.elide.relay.ui.components.rememberLast
import dev.elide.relay.ui.model.User
import dev.elide.relay.ui.model.UserId
import dev.elide.relay.ui.model.get
import dev.elide.relay.ui.screens.ChatScreen
import dev.elide.relay.ui.screens.HomeScreen
import dev.elide.relay.ui.screens.JoinScreen
import dev.elide.relay.ui.screens.NewRoomScreen
import dev.elide.relay.ui.screens.ViewerScreen
import dev.elide.relay.ui.screens.WelcomeScreen
import dev.elide.relay.ui.state.RelayStore
import dev.elide.relay.ui.state.Screen
import dev.elide.relay.ui.theme.RelayFonts
import dev.elide.relay.ui.theme.RelayTheme
import dev.elide.relay.ui.theme.ground

@Composable
fun RelayApp(store: RelayStore, fonts: RelayFonts) {
  var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }

  LaunchedEffect(Unit) {
    while (true) {
      delay(30.seconds)
      now = Clock.System.now().toEpochMilliseconds()
    }
  }

  RelayTheme(fonts) {
    // No insets at this level. Backgrounds, scrims and the photo viewer go edge to edge, and every screen pads its own content.
    Box(Modifier.fillMaxSize().ground()) {
      AnimatedContent(
        targetState = store.stack,
        contentKey = { it.last() },
        transitionSpec = {
          val from = initialState.last()
          val to = targetState.last()

          when {
            to is Screen.Viewer -> (scaleIn(initialScale = 0.92f) + fadeIn(tween(180))) togetherWith fadeOut(tween(180))
            from is Screen.Viewer ->
              (fadeIn(tween(180)) togetherWith (scaleOut(targetScale = 0.92f) + fadeOut(tween(180)))).apply {
                targetContentZIndex = -1f
              }
            targetState.size >= initialState.size ->
              (slideInHorizontally { it / 4 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally { -it / 4 } + fadeOut(tween(160)))
            else ->
              ((slideInHorizontally { -it / 4 } + fadeIn(tween(220))) togetherWith
                  (slideOutHorizontally { it / 4 } + fadeOut(tween(160))))
                .apply { targetContentZIndex = -1f }
          }
        },
      ) { stack ->
        Screen(store, stack.last(), now)
      }
    }
  }
}

@Composable
private fun Screen(store: RelayStore, screen: Screen, now: Long) {
  val me = store.identity?.user ?: User(UserId(0), "")

  when (screen) {
    Screen.Welcome -> WelcomeScreen(store.busy, store.error, store::clearError, store.server, store::register)
    Screen.Home ->
      HomeScreen(
        store.rooms,
        store.roomsState,
        me,
        store.connection,
        store.notice,
        now,
        store.busy,
        store.error,
        store.portraitError,
        onNewRoom = { store.push(Screen.NewRoom) },
        onJoin = { store.push(Screen.Join) },
        onOpen = store::open,
        onReconnect = store::reconnect,
        onReload = store::refresh,
        onPortrait = store::setPortrait,
        onEdit = store::clearError,
        onRename = store::rename,
      )
    Screen.NewRoom ->
      NewRoomScreen(store.busy, store.error, store.connection, { store.back() }, store::clearError, store::createRoom, store::reconnect)
    Screen.Join -> JoinScreen(store.join, store.connection, { store.back() }, store::joinRoom, store::resetJoin, store::reconnect)
    is Screen.Chat -> {
      // Hold on to the last known room so the screen can still draw while it animates out after a delete.
      val room = rememberLast(store.rooms[screen.pin]) ?: return

      ChatScreen(
        room = room,
        me = me.id,
        chat = store.chats[screen.pin],
        outbox = store.outbox.filter { it.pin == screen.pin },
        uploading = store.uploading(screen.pin),
        connection = store.connection,
        busy = store.busy,
        error = store.error,
        image = store::image,
        imageFailed = store::imageFailed,
        formatTime = store::formatTime,
        onBack = { store.back() },
        onSend = store::send,
        onPhoto = store::sendImage,
        onRetry = store::retry,
        onOlder = { store.loadOlder(screen.pin) },
        onView = store::view,
        onLeaveOrDelete = { store.leaveOrDelete(screen.pin) },
        onReconnect = store::reconnect,
        onReload = { store.loadLatest(screen.pin) },
        onEdit = store::clearError,
      )
    }
    is Screen.Viewer -> ViewerScreen(store.images[screen.media.id]) { store.back() }
  }
}
