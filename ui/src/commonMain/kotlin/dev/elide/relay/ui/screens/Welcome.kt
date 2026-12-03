package dev.elide.relay.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.elide.relay.ui.components.AppIcon
import dev.elide.relay.ui.components.Button
import dev.elide.relay.ui.components.ErrorLine
import dev.elide.relay.ui.components.FieldLabel
import dev.elide.relay.ui.components.KindPicker
import dev.elide.relay.ui.components.TextInput
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.bottomInsets
import dev.elide.relay.ui.theme.screenInsets

@Composable
fun WelcomeScreen(
  busy: Boolean,
  error: String?,
  onEdit: () -> Unit,
  initialServer: String,
  onContinue: (name: String, portrait: Kind, server: String) -> Unit,
  initialName: String = "",
) {
  var name by rememberSaveable { mutableStateOf(initialName) }
  var portrait by rememberSaveable { mutableStateOf(Kind.Gem) }
  var server by rememberSaveable { mutableStateOf(initialServer) }
  val ready = name.isNotBlank() && server.isNotBlank() && !busy
  val submit = { if (ready) onContinue(name.trim(), portrait, server) }

  FormColumn(
    top = 40.dp,
    action = { Button("Continue", submit, Modifier.fillMaxWidth(), enabled = ready) },
  ) {
    AppIcon(80.dp, Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(20.dp))
    BasicText(
      "Relay",
      Modifier.fillMaxWidth(),
      style = Relay.type.heading(40).copy(textAlign = TextAlign.Center),
    )
    Spacer(Modifier.height(6.dp))
    BasicText(
      "Connect to your Relay server, then join your agent’s room with its PIN.",
      Modifier.widthIn(max = 280.dp).align(Alignment.CenterHorizontally),
      style = Relay.type.body(16, color = Relay.colors.neutral[700]).copy(textAlign = TextAlign.Center),
    )

    Spacer(Modifier.height(24.dp))
    KindPicker(Kind.portraits, portrait, { portrait = it })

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
      onDone = submit,
    )
    Spacer(Modifier.height(16.dp))
    FieldLabel("Server address")
    TextInput(server, { server = it; onEdit() }, "relay.local", 255, error != null, onDone = submit)
    ErrorLine(error, padding = PaddingValues(start = 16.dp, top = 10.dp))
  }
}

@Composable
fun FormColumn(top: Dp, action: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val scroll = rememberScrollState()
  LaunchedEffect(scroll) {
    // The scroll range grows when the keyboard opens. Scroll to the end then so the last field stays visible.
    // previousMax starts at MAX_VALUE so the first layout doesn't trigger it.
    var previousMax = Int.MAX_VALUE
    snapshotFlow { scroll.maxValue }
      .collect { max ->
        if (max > previousMax) scroll.scrollTo(max)
        previousMax = max
      }
  }

  Column(Modifier.fillMaxSize().screenInsets().bottomInsets(34.dp)) {
    Column(
      Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(start = 28.dp, end = 28.dp, top = top),
      content = content,
    )
    Box(Modifier.padding(start = 28.dp, end = 28.dp, top = 24.dp)) { action() }
  }
}
