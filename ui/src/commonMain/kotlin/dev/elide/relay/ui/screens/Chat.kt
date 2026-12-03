package dev.elide.relay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import dev.elide.relay.ui.components.BottomSheet
import dev.elide.relay.ui.components.Button
import dev.elide.relay.ui.components.ButtonStyle
import dev.elide.relay.ui.components.CircleButton
import dev.elide.relay.ui.components.CircleStyle
import dev.elide.relay.ui.components.ErrorLine
import dev.elide.relay.ui.components.Fold
import dev.elide.relay.ui.components.Icon
import dev.elide.relay.ui.components.IconGlyph
import dev.elide.relay.ui.components.Listing
import dev.elide.relay.ui.components.LoadFailed
import dev.elide.relay.ui.components.Loading
import dev.elide.relay.ui.components.OfflineChip
import dev.elide.relay.ui.components.Portrait
import dev.elide.relay.ui.components.Spinner
import dev.elide.relay.ui.components.Unfold
import dev.elide.relay.ui.model.Media
import dev.elide.relay.ui.model.Message
import dev.elide.relay.ui.model.Pin
import dev.elide.relay.ui.model.Room
import dev.elide.relay.ui.model.Sent
import dev.elide.relay.ui.model.UserId
import dev.elide.relay.ui.model.startsGroupAfter
import dev.elide.relay.ui.state.Chat
import dev.elide.relay.ui.state.Connection
import dev.elide.relay.ui.state.Outgoing
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.bottomInsets
import dev.elide.relay.ui.theme.rememberPress
import dev.elide.relay.ui.theme.screenInsets
import dev.elide.relay.ui.theme.surface
import dev.elide.relay.ui.theme.tap

private const val MAX_TEXT = 2000

private sealed interface Bubble : Sent {
  val key: Any

  data class Posted(val message: Message) : Bubble {
    override val key: Any
      get() = message.seq

    override val userId: UserId
      get() = message.userId

    override val sentAt: Long
      get() = message.sentAt
  }

  data class Pending(val outgoing: Outgoing, override val userId: UserId) : Bubble {
    override val key: Any
      get() = "out-${outgoing.id}"

    override val sentAt: Long
      get() = outgoing.sentAt
  }
}

/** A bubble and where it sits in its group. */
private data class Placed(val bubble: Bubble, val own: Boolean, val first: Boolean, val last: Boolean)

/** Messages plus the outbox, newest first because the list is laid out in reverse. */
private fun bubbles(messages: List<Message>, outbox: List<Outgoing>, me: UserId): List<Placed> {
  val all = buildList<Bubble> {
    messages.mapTo(this, Bubble::Posted)
    outbox.mapTo(this) { Bubble.Pending(it, me) }
  }

  return all
    .mapIndexed { i, bubble ->
      Placed(
        bubble,
        own = bubble.userId == me,
        first = bubble startsGroupAfter all.getOrNull(i - 1),
        last = all.getOrNull(i + 1)?.startsGroupAfter(bubble) ?: true,
      )
    }
    .asReversed()
}

@Composable
fun ChatScreen(
  room: Room,
  me: UserId,
  chat: Chat?,
  outbox: List<Outgoing>,
  uploading: Boolean,
  connection: Connection,
  busy: Boolean,
  error: String?,
  image: (Media) -> ImageBitmap?,
  imageFailed: (Media) -> Boolean,
  formatTime: (Long) -> String,
  onBack: () -> Unit,
  onSend: (String) -> Unit,
  onPhoto: () -> Unit,
  onRetry: (Long) -> Unit,
  onOlder: () -> Unit,
  onView: (Media) -> Unit,
  onLeaveOrDelete: () -> Unit,
  onReconnect: () -> Unit,
  onReload: () -> Unit,
  onEdit: () -> Unit,
  initialSheet: SheetStep = SheetStep.Closed,
) {
  val c = Relay.colors
  val messages = chat?.messages ?: emptyList()
  val items = remember(messages, outbox, me) { bubbles(messages, outbox, me) }

  // Newest seq at the time the room finished loading. Only messages after it animate in.
  var baseline by remember(room.pin) { mutableStateOf<Long?>(null) }
  LaunchedEffect(room.pin, chat?.loading) {
    if (baseline == null && chat != null && !chat.loading) baseline = messages.lastOrNull()?.seq ?: 0
  }

  val list = rememberLazyListState()
  LaunchedEffect(items.firstOrNull()?.bubble?.key) {
    val newest = items.firstOrNull() ?: return@LaunchedEffect
    if (baseline == null) return@LaunchedEffect
    if (newest.own || list.firstVisibleItemIndex <= 1) list.animateScrollToItem(0)
  }

  // connection is a key so that a failed page load gets retried after a reconnect, without the user having to scroll.
  LaunchedEffect(list, connection) {
    snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index to list.layoutInfo.totalItemsCount }
      .collect { (index, total) -> if (index != null && total > 0 && index >= total - 1) onOlder() }
  }

  var sheet by remember { mutableStateOf(initialSheet != SheetStep.Closed) }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().screenInsets()) {
      Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CircleButton(Icon.ChevronLeft, onBack, style = CircleStyle.Clear)
        Portrait(room.picture, 40.dp)
        Column(Modifier.weight(1f)) {
          BasicText(
            room.name,
            style = Relay.type.heading(19).copy(lineHeight = (19 * 1.15f).sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          BasicText(room.caption, style = Relay.type.body(13, color = c.neutral[700], lineHeight = 1.4f))
        }
        CircleButton(
          Icon.Ellipsis,
          {
            onEdit()
            sheet = true
          },
          iconSize = 20.dp,
        )
      }
      OfflineChip(connection, onReconnect, Modifier.align(Alignment.CenterHorizontally), PaddingValues(bottom = 10.dp))

      val listing =
        when {
          items.isNotEmpty() -> Listing.Items
          chat == null || chat.loading -> Listing.Loading
          chat.failed -> Listing.Failed
          else -> Listing.Empty
        }
      AnimatedContent(
        listing,
        Modifier.fillMaxWidth().weight(1f),
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
      ) { shown ->
        when (shown) {
          Listing.Loading -> Loading()
          Listing.Failed -> LoadFailed("Couldn't load messages.", onReload, Modifier.padding(horizontal = 40.dp))
          Listing.Empty -> EmptyChat(room.pin)
          Listing.Items ->
            LazyColumn(
              Modifier.fillMaxSize(),
              state = list,
              reverseLayout = true,
              contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 8.dp),
            ) {
              items(items, key = { it.bubble.key }) { placed ->
                val animate =
                  remember {
                    when (val bubble = placed.bubble) {
                      is Bubble.Pending -> true
                      is Bubble.Posted -> !placed.own && baseline.let { it != null && bubble.message.seq > it }
                    }
                  }

                BubbleRow(
                  placed,
                  oldest = placed === items.last(),
                  animate = animate,
                  modifier = Modifier.animateItem(),
                  image = image,
                  imageFailed = imageFailed,
                  formatTime = formatTime,
                  onView = onView,
                  onRetry = onRetry,
                )
              }
            }
        }
      }

      Composer(room.pin, uploading, onSend, onPhoto)
    }

    RoomSheet(
      sheet,
      room,
      initialSheet == SheetStep.Confirm,
      busy,
      error,
      onDismiss = {
        sheet = false
        onEdit()
      },
      onConfirm = onLeaveOrDelete,
    )
  }
}

@Composable
private fun EmptyChat(pin: Pin) {
  val c = Relay.colors
  Column(
    Modifier.fillMaxSize().padding(horizontal = 40.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
  ) {
    Box(Modifier.size(190.dp).surface(CircleShape, c.coral[200], c.soft), contentAlignment = Alignment.Center) {
      BasicText(pin.value, style = Relay.type.heading(56, c.coral[900]).copy(letterSpacing = 0.04.em))
    }
    BasicText("Friends join with this PIN.", style = Relay.type.body(16, color = c.neutral[700]))
  }
}

private fun bubbleShape(own: Boolean, radius: Int) =
  if (own) RoundedCornerShape(radius.dp, radius.dp, 8.dp, radius.dp) else RoundedCornerShape(radius.dp, radius.dp, radius.dp, 8.dp)

@Composable
private fun BubbleRow(
  placed: Placed,
  oldest: Boolean,
  animate: Boolean,
  modifier: Modifier,
  image: (Media) -> ImageBitmap?,
  imageFailed: (Media) -> Boolean,
  formatTime: (Long) -> String,
  onView: (Media) -> Unit,
  onRetry: (Long) -> Unit,
) {
  val c = Relay.colors
  val own = placed.own
  val bubble = placed.bubble
  val sending = (bubble as? Bubble.Pending)?.outgoing
  val shown = remember { MutableTransitionState(!animate).apply { targetState = true } }

  AnimatedVisibility(
    visibleState = shown,
    modifier = modifier.fillMaxWidth(),
    enter =
      fadeIn(tween(220)) + slideInVertically { it / 2 } +
        scaleIn(initialScale = 0.9f, transformOrigin = TransformOrigin(if (own) 1f else 0f, 1f)),
    exit = ExitTransition.None,
  ) {
    Column(
      Modifier.fillMaxWidth().padding(top = if (oldest) 0.dp else if (placed.first) 18.dp else 4.dp),
      horizontalAlignment = if (own) Alignment.End else Alignment.Start,
    ) {
      if (!own && placed.first && bubble is Bubble.Posted) {
        Row(
          Modifier.padding(start = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Portrait(bubble.message.userPortrait, 24.dp)
          BasicText(bubble.message.userName, style = Relay.type.body(12, FontWeight.Bold, c.coral[700], lineHeight = 1.3f))
        }
      }

      val failed = sending?.failed == true
      val retryPress = rememberPress()
      val retry = if (sending != null && failed) Modifier.tap(retryPress) { onRetry(sending.id) } else Modifier
      val dim = if (sending == null) 1f else animateFloatAsState(if (failed) 0.55f else 1f, tween(200)).value
      when (bubble) {
        is Bubble.Posted -> {
          val media = bubble.message.media
          if (media != null) {
            Photo(own, image(media), unavailable = imageFailed(media), uploading = false, onClick = { onView(media) })
          } else {
            TextBubble(bubble.message.text, own, retry.alpha(dim))
          }
        }
        is Bubble.Pending ->
          when (val outgoing = bubble.outgoing) {
            is Outgoing.Photo ->
              Box(retry.alpha(dim)) { Photo(own, outgoing.preview, unavailable = false, uploading = !failed, onClick = null) }
            is Outgoing.Text -> TextBubble(outgoing.text, own, retry.alpha(dim))
          }
      }

      val time =
        @Composable {
          BasicText(
            formatTime(bubble.sentAt),
            Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp),
            style = Relay.type.body(11, color = c.neutral[600], lineHeight = 1.3f),
          )
        }
      if (sending == null) {
        if (placed.last) time()
      } else {
        val photo = sending is Outgoing.Photo
        ErrorLine(
          if (!failed) null else if (photo) "Photo not sent" else "Not sent",
          padding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp),
          size = 13,
          iconSize = 14.dp,
        )
        AnimatedVisibility(!failed && placed.last && !photo, enter = Unfold, exit = Fold) { time() }
      }
    }
  }
}

@Composable
private fun TextBubble(text: String, own: Boolean, modifier: Modifier) {
  val c = Relay.colors
  val shape = bubbleShape(own, 22)

  Box(modifier.fillMaxWidth(0.78f), contentAlignment = if (own) Alignment.CenterEnd else Alignment.CenterStart) {
    BasicText(
      text,
      Modifier
        .then(if (own) Modifier.surface(shape, c.accent, c.fill, c.sheen) else Modifier.surface(shape, c.surface, c.raised))
        .padding(horizontal = 15.dp, vertical = 10.dp),
      style = Relay.type.body(15, color = if (own) c.bg else c.text, lineHeight = 1.4f),
    )
  }
}

internal val Washed: ColorFilter = run {
  val s = 0.6f
  val contrast = 0.85f
  val brightness = 1.1f
  val scale = contrast * brightness
  val offset = brightness * (0.5f - 0.5f * contrast) * 255f

  // Same maths as the CSS filter saturate() contrast() brightness(), applied in that order.
  val r = floatArrayOf(0.213f + 0.787f * s, 0.715f - 0.715f * s, 0.072f - 0.072f * s)
  val g = floatArrayOf(0.213f - 0.213f * s, 0.715f + 0.285f * s, 0.072f - 0.072f * s)
  val b = floatArrayOf(0.213f - 0.213f * s, 0.715f - 0.715f * s, 0.072f + 0.928f * s)
  fun row(m: FloatArray) = floatArrayOf(m[0] * scale, m[1] * scale, m[2] * scale, 0f, offset)
  ColorFilter.colorMatrix(ColorMatrix(row(r) + row(g) + row(b) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

@Composable
private fun Photo(own: Boolean, bitmap: ImageBitmap?, unavailable: Boolean, uploading: Boolean, onClick: (() -> Unit)?) {
  val c = Relay.colors
  val shape = bubbleShape(own, 26)
  val size = Modifier.size(220.dp, 165.dp)

  // "using null" turns off the size transform. Both states are the same size anyway, and its clip would cut off the photo's shadow.
  AnimatedContent(unavailable, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) using null }) { missing ->
    if (missing) {
      Column(
        size.drawBehind {
          val width = 2.dp.toPx()
          drawRoundRect(
            c.neutral[400],
            topLeft = Offset(width / 2, width / 2),
            size = Size(this.size.width - width, this.size.height - width),
            cornerRadius = CornerRadius(25.dp.toPx()),
            style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
          )
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
      ) {
        IconGlyph(Icon.ImageOff, c.neutral[700], 26.dp)
        BasicText("Photo unavailable", style = Relay.type.body(13, color = c.neutral[700], lineHeight = 1.3f))
      }
    } else {
      val alpha by animateFloatAsState(if (bitmap != null) 1f else 0f, tween(200))
      val press = rememberPress()

      Box(
        size
          .surface(shape, c.surface, c.shadowMd)
          .clip(shape)
          .then(if (bitmap != null && onClick != null) Modifier.tap(press, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
      ) {
        if (bitmap != null) {
          Image(
            bitmap,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
            contentScale = ContentScale.Crop,
            colorFilter = Washed,
          )
        }

        if (uploading) {
          Box(Modifier.fillMaxSize().surface(RoundedCornerShape(0.dp), c.media.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            Spinner(34.dp, onMedia = true)
          }
        }
      }
    }
  }
}

@Composable
private fun Composer(pin: Pin, uploading: Boolean, onSend: (String) -> Unit, onPhoto: () -> Unit) {
  val c = Relay.colors
  var text by rememberSaveable(pin) { mutableStateOf("") }
  val ready = text.isNotBlank()
  val send = {
    if (text.isNotBlank()) {
      onSend(text.trim())
      text = ""
    }
  }

  Row(
    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp).bottomInsets(30.dp),
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val photo = rememberPress()
    Box(
      Modifier.size(48.dp)
        .surface(CircleShape, if (photo.pressed) c.neutral[300] else c.surface, if (photo.pressed) c.pressed else c.raised)
        .tap(photo, enabled = !uploading, onClick = onPhoto),
      contentAlignment = Alignment.Center,
    ) {
      if (uploading) Spinner(20.dp) else IconGlyph(Icon.Image, c.text, 22.dp)
    }

    val style = Relay.type.body(16, lineHeight = 1.4f)
    BasicTextField(
      value = text,
      onValueChange = { value ->
        // Keyboards without a Send action type a newline on Return, so a trailing newline counts as send.
        if (value.length == text.length + 1 && value.endsWith("\n")) send() else text = value.take(MAX_TEXT)
      },
      modifier = Modifier.weight(1f),
      textStyle = style,
      cursorBrush = SolidColor(c.accent),
      maxLines = 5,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
      keyboardActions = KeyboardActions(onSend = { send() }),
      decorationBox = { inner ->
        val shape = RoundedCornerShape(24.dp)
        Box(
          Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .surface(shape, c.field, c.sunken)
            .border(1.dp, c.divider, shape)
            .padding(horizontal = 18.dp, vertical = 12.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          if (text.isEmpty()) BasicText("Message", style = style.copy(color = c.neutral[500]))
          inner()
        }
      },
    )

    val press = rememberPress()
    Box(
      Modifier.size(48.dp)
        .then(
          when {
            !ready -> Modifier.surface(CircleShape, c.neutral[400])
            press.pressed -> Modifier.surface(CircleShape, c.ink[700], c.pressed)
            else -> Modifier.surface(CircleShape, c.accent, c.fill, c.sheen)
          }
        )
        .tap(press, enabled = ready, onClick = send),
      contentAlignment = Alignment.Center,
    ) {
      IconGlyph(Icon.ArrowUp, if (ready) c.bg else c.neutral[100], 22.dp)
    }
  }
}

@Composable
private fun RoomSheet(
  open: Boolean,
  room: Room,
  confirmFirst: Boolean,
  busy: Boolean,
  error: String?,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  val c = Relay.colors
  var confirming by remember(open) { mutableStateOf(open && confirmFirst) }

  BottomSheet(open, onDismiss) {
    AnimatedContent(confirming, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }) { asking ->
      Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (asking) {
          Box(Modifier.size(60.dp).surface(CircleShape, c.coral[100]), contentAlignment = Alignment.Center) {
            IconGlyph(Icon.Trash, c.coral[700], 26.dp)
          }
          BasicText("Delete “${room.name}”?", Modifier.padding(top = 10.dp), style = Relay.type.heading(25))
          Column(Modifier.padding(bottom = 14.dp)) {
            BasicText("This deletes the room and all its messages for everyone.", style = Relay.type.body(15, color = c.neutral[700]))
            ErrorLine(error, padding = PaddingValues(top = 12.dp))
          }

          Button("Delete", onConfirm, Modifier.fillMaxWidth(), style = ButtonStyle.Danger, enabled = !busy, height = 56.dp, fontSize = 17)
          Button("Cancel", onDismiss, Modifier.fillMaxWidth(), style = ButtonStyle.Secondary, height = 56.dp, fontSize = 17)
        } else {
          Column(Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Portrait(room.picture, 48.dp)
              Column {
                BasicText(room.name, style = Relay.type.heading(21), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(room.caption, style = Relay.type.body(13, color = c.neutral[700], lineHeight = 1.4f))
              }
            }
            ErrorLine(error, padding = PaddingValues(top = 14.dp))
          }

          if (room.owner) {
            Button("Delete room", { confirming = true }, Modifier.fillMaxWidth(), style = ButtonStyle.Caution, icon = Icon.Trash, height = 56.dp)
          } else {
            Button(
              "Leave room",
              onConfirm,
              Modifier.fillMaxWidth(),
              style = ButtonStyle.Caution,
              enabled = !busy,
              icon = Icon.LogOut,
              height = 56.dp,
            )
          }
          Button("Cancel", onDismiss, Modifier.fillMaxWidth(), style = ButtonStyle.Plain, height = 56.dp)
        }
      }
    }
  }
}

/** Initial state of the room sheet. Previews use it to open the sheet on a particular step. */
enum class SheetStep {
  Closed,
  Open,
  Confirm,
}
