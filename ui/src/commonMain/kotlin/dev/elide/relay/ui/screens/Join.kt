package dev.elide.relay.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import dev.elide.relay.ui.components.BackBar
import dev.elide.relay.ui.components.ErrorLine
import dev.elide.relay.ui.components.Heading
import dev.elide.relay.ui.components.Icon
import dev.elide.relay.ui.components.IconGlyph
import dev.elide.relay.ui.components.Pill
import dev.elide.relay.ui.state.Connection
import dev.elide.relay.ui.state.JoinState
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.bottomInsets
import dev.elide.relay.ui.theme.rememberPress
import dev.elide.relay.ui.theme.screenInsets
import dev.elide.relay.ui.theme.surface
import dev.elide.relay.ui.theme.tap

private const val PIN_LENGTH = 4

private val SUBMIT_DELAY = 280.milliseconds

private sealed interface Key {
  data class Digit(val char: Char) : Key

  data object Backspace : Key
}

/** A null is an empty cell. */
private val KEYPAD: List<List<Key?>> =
  listOf("123", "456", "789").map { row -> row.map(Key::Digit) } + listOf(listOf(null, Key.Digit('0'), Key.Backspace))

@Composable
fun JoinScreen(
  state: JoinState,
  connection: Connection,
  onBack: () -> Unit,
  onSubmit: (String) -> Unit,
  onWrongShown: () -> Unit,
  onReconnect: () -> Unit,
) {
  var digits by remember { mutableStateOf("") }
  var message by remember { mutableStateOf<String?>(null) }
  val shake = remember { Animatable(0f) }

  LaunchedEffect(state) {
    when (state) {
      JoinState.Wrong -> {
        message = "No room with that PIN."
        digits = ""
        shake.animateTo(
          0f,
          keyframes {
            durationMillis = 360
            0f at 0
            -12f at 60
            12f at 120
            -8f at 180
            8f at 240
            -4f at 300
          },
        )
        onWrongShown()
      }
      JoinState.Offline -> {
        message = "Can't reach the server."
        digits = ""
      }
      else -> Unit
    }
  }

  // Changing the digits restarts this effect, so deleting one during the delay cancels the submit.
  LaunchedEffect(digits) {
    if (digits.length == PIN_LENGTH) {
      delay(SUBMIT_DELAY)
      onSubmit(digits)
    }
  }

  val enabled = state != JoinState.Checking
  fun type(key: Key) {
    if (state == JoinState.Checking) return
    message = null
    digits =
      when (key) {
        is Key.Digit -> (digits + key.char).take(PIN_LENGTH)
        Key.Backspace -> digits.dropLast(1)
      }
  }

  Column(Modifier.fillMaxSize().screenInsets().padding(start = 28.dp, end = 28.dp, top = 6.dp).bottomInsets(30.dp)) {
    BackBar(onBack, connection, onReconnect)
    Spacer(Modifier.height(28.dp))
    Heading("Join a room", "Enter the PIN your friend shared.")

    Spacer(Modifier.height(30.dp))
    Row(
      Modifier.fillMaxWidth().offset(x = shake.value.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
      repeat(PIN_LENGTH) { index ->
        Well(digits.getOrNull(index), active = index == digits.length, error = message != null)
      }
    }
    Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
      ErrorLine(message)
    }

    Spacer(Modifier.weight(1f))
    Keypad(enabled, ::type)
  }
}

@Composable
private fun Well(digit: Char?, active: Boolean, error: Boolean) {
  val c = Relay.colors
  val border by animateColorAsState(
    when {
      error -> c.coral[700]
      active -> c.accent
      else -> c.neutral[300]
    },
    tween(150),
  )
  val fill by animateColorAsState(
    when {
      error -> c.coral[100]
      digit != null -> c.surface
      // Field colour at zero alpha. Color.Transparent would darken the fade on the way.
      active -> c.field.copy(alpha = 0f)
      else -> c.field
    },
    tween(150),
  )
  val volume =
    when {
      error || active -> null
      digit != null -> c.raised
      else -> c.sunken
    }

  val scale = remember(digit) { Animatable(if (digit != null) 0.6f else 1f) }
  LaunchedEffect(digit) { scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f)) }

  Box(
    Modifier.size(62.dp).surface(CircleShape, fill, volume).border(2.5.dp, border, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (digit != null) {
      BasicText(
        digit.toString(),
        Modifier.graphicsLayer {
          scaleX = scale.value
          scaleY = scale.value
        },
        style = Relay.type.heading(28),
      )
    }
  }
}

@Composable
private fun Keypad(enabled: Boolean, onKey: (Key) -> Unit) {
  val c = Relay.colors

  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    KEYPAD.forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        row.forEach { key ->
          val cell = Modifier.weight(1f).height(64.dp)
          val press = rememberPress()

          when (key) {
            null -> Spacer(cell)
            Key.Backspace ->
              Box(
                cell.surface(Pill, if (press.pressed) c.surface else Color.Transparent).tap(press, enabled) { onKey(key) },
                contentAlignment = Alignment.Center,
              ) {
                IconGlyph(Icon.Delete, c.text, 26.dp)
              }
            is Key.Digit ->
              Box(
                cell
                  .surface(Pill, if (press.pressed) c.ink[200] else c.surface, if (press.pressed) c.pressed else c.raised)
                  .tap(press, enabled) { onKey(key) },
                contentAlignment = Alignment.Center,
              ) {
                BasicText(key.char.toString(), style = Relay.type.heading(26))
              }
          }
        }
      }
    }
  }
}
