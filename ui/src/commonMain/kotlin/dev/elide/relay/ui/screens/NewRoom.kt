package dev.elide.relay.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.elide.relay.ui.components.BackBar
import dev.elide.relay.ui.components.Button
import dev.elide.relay.ui.components.ErrorLine
import dev.elide.relay.ui.components.FieldLabel
import dev.elide.relay.ui.components.Heading
import dev.elide.relay.ui.components.KindPicker
import dev.elide.relay.ui.components.TextInput
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.state.Connection

@Composable
fun NewRoomScreen(
  busy: Boolean,
  error: String?,
  connection: Connection,
  onBack: () -> Unit,
  onEdit: () -> Unit,
  onCreate: (name: String, picture: Kind) -> Unit,
  onReconnect: () -> Unit,
  initialName: String = "",
) {
  var name by rememberSaveable { mutableStateOf(initialName) }
  var picture by rememberSaveable { mutableStateOf(Kind.Leaf) }
  val ready = name.isNotBlank() && !busy
  val submit = { if (ready) onCreate(name.trim(), picture) }

  FormColumn(
    top = 6.dp,
    action = { Button("Create", submit, Modifier.fillMaxWidth(), enabled = ready) },
  ) {
    BackBar(onBack, connection, onReconnect)
    Spacer(Modifier.height(28.dp))
    Heading("New room", "Pick a picture for it. You'll get a 4-digit PIN to share.")

    Spacer(Modifier.height(24.dp))
    KindPicker(Kind.pictures, picture, { picture = it })

    Spacer(Modifier.height(24.dp))
    FieldLabel("Room name")
    TextInput(
      name,
      {
        name = it
        onEdit()
      },
      placeholder = "e.g. Road trip",
      maxLength = 32,
      error = error != null,
      onDone = submit,
    )
    ErrorLine(error, padding = PaddingValues(start = 16.dp, top = 10.dp))
  }
}
