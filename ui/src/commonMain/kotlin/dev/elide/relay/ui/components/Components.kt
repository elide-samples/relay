package dev.elide.relay.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import dev.elide.relay.ui.model.Kind
import dev.elide.relay.ui.state.Connection
import dev.elide.relay.ui.theme.OnMedia
import dev.elide.relay.ui.theme.Relay
import dev.elide.relay.ui.theme.bottomInsets
import dev.elide.relay.ui.theme.Volume
import dev.elide.relay.ui.theme.grain
import dev.elide.relay.ui.theme.rememberPress
import dev.elide.relay.ui.theme.surface
import dev.elide.relay.ui.theme.tap

val Pill = RoundedCornerShape(percent = 50)

enum class ButtonStyle {
  Primary,
  Secondary,
  /** The button that carries out a destructive action. */
  Danger,
  /** The button that leads to the confirmation for one. */
  Caution,
  Plain,
}

@Composable
fun Button(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  style: ButtonStyle = ButtonStyle.Primary,
  enabled: Boolean = true,
  icon: Icon? = null,
  height: Dp = 58.dp,
  fontSize: Int = 18,
) {
  val c = Relay.colors
  val press = rememberPress()
  val down = press.pressed

  val (fill, ink) =
    when (style) {
      ButtonStyle.Primary -> (if (down) c.ink[700] else c.accent) to c.bg
      ButtonStyle.Secondary -> (if (down) c.neutral[300] else c.surface) to c.text
      ButtonStyle.Danger -> (if (down) c.coral[800] else c.coral[700]) to c.bg
      ButtonStyle.Caution -> (if (down) c.coral[200] else c.coral[100]) to c.coral[800]
      ButtonStyle.Plain -> (if (down) c.surface else Color.Transparent) to c.text
    }
  val filled = style == ButtonStyle.Primary || style == ButtonStyle.Danger
  val volume =
    when {
      style == ButtonStyle.Plain -> null
      down -> c.pressed
      filled -> c.fill
      else -> c.raised
    }
  val sheen = if (filled) c.sheen else null

  val label =
    when (style) {
      ButtonStyle.Caution -> Relay.type.body(16, FontWeight.Bold, ink, lineHeight = 1.2f)
      ButtonStyle.Plain -> Relay.type.body(16, FontWeight.SemiBold, ink, lineHeight = 1.2f)
      else -> Relay.type.heading(fontSize, ink)
    }

  Row(
    modifier
      .height(height)
      .alpha(if (enabled) 1f else 0.45f)
      .surface(Pill, fill, volume, sheen)
      .tap(press, enabled, onClick),
    horizontalArrangement = Arrangement.spacedBy(if (style == ButtonStyle.Caution) 10.dp else 8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) IconGlyph(icon, ink, if (style == ButtonStyle.Caution) 19.dp else 18.dp)
    BasicText(text, style = label)
  }
}

enum class CircleStyle {
  Surface,
  Clear,
  Media,
}

@Composable
fun CircleButton(
  icon: Icon,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  style: CircleStyle = CircleStyle.Surface,
  size: Dp = 44.dp,
  iconSize: Dp = 22.dp,
) {
  val c = Relay.colors
  val press = rememberPress()
  val (fill, volume, tint) =
    when (style) {
      CircleStyle.Surface ->
        Coat(if (press.pressed) c.neutral[300] else c.surface, if (press.pressed) c.pressed else c.raised, c.text)
      CircleStyle.Clear -> Coat(if (press.pressed) c.surface else Color.Transparent, null, c.text)
      CircleStyle.Media -> Coat(OnMedia.copy(alpha = if (press.pressed) 0.3f else 0.18f), null, OnMedia)
    }

  Box(
    modifier.size(size).surface(CircleShape, fill, volume).tap(press, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    IconGlyph(icon, tint, iconSize)
  }
}

private data class Coat(val fill: Color, val volume: Volume?, val tint: Color)

@Composable
fun BackBar(onBack: () -> Unit, connection: Connection, onRetry: () -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    CircleButton(Icon.ChevronLeft, onBack, Modifier.offset(x = (-8).dp))
    Spacer(Modifier.weight(1f))
    OfflineChip(connection, onRetry)
  }
}

@Composable
fun TextInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  maxLength: Int,
  error: Boolean,
  modifier: Modifier = Modifier,
  onDone: () -> Unit,
) {
  val c = Relay.colors
  val outline by animateColorAsState(if (error) c.coral[700] else c.divider, tween(150))
  val style = Relay.type.body(17, lineHeight = 1.3f)

  BasicTextField(
    value = value,
    onValueChange = { onValueChange(it.replace("\n", "").take(maxLength)) },
    modifier = modifier.fillMaxWidth(),
    singleLine = true,
    textStyle = style,
    cursorBrush = SolidColor(c.accent),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { onDone() }),
    decorationBox = { inner ->
      Box(
        Modifier.fillMaxWidth()
          .height(56.dp)
          .surface(Pill, c.field, c.sunken)
          .border(2.dp, outline, Pill)
          .padding(horizontal = 22.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (value.isEmpty()) BasicText(placeholder, style = style.copy(color = c.neutral[500]))
        inner()
      }
    },
  )
}

@Composable
fun FieldLabel(text: String) {
  BasicText(text, Modifier.padding(start = 16.dp, bottom = 8.dp), style = Relay.type.body(13, FontWeight.SemiBold, lineHeight = 1.3f))
}

internal val Unfold = expandVertically(expandFrom = Alignment.Top) + fadeIn()
internal val Fold = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()

@Composable
fun ErrorLine(
  text: String?,
  modifier: Modifier = Modifier,
  padding: PaddingValues = PaddingValues(),
  size: Int = 14,
  iconSize: Dp = 16.dp,
) {
  val color = Relay.colors.coral[700]
  AnimatedVisibility(text != null, modifier, enter = Unfold, exit = Fold) {
    // Keep the message visible through its exit animation.
    val shown = rememberLast(text).orEmpty()

    Row(Modifier.padding(padding), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      IconGlyph(Icon.CircleAlert, color, iconSize)
      BasicText(shown, style = Relay.type.body(size, FontWeight.SemiBold, color, lineHeight = 1.3f))
    }
  }
}

private class Last<T>(var value: T? = null)

/** Returns [value], or the last non-null one while it is null, so content can stay drawn while it animates out. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
  val last = remember { Last<T>() }
  if (value != null) last.value = value
  return last.value
}

@Composable
fun Heading(title: String, subtitle: String, modifier: Modifier = Modifier) {
  val c = Relay.colors
  Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    BasicText(title, style = Relay.type.heading(40).copy(textAlign = TextAlign.Center))
    Spacer(Modifier.height(8.dp))
    BasicText(subtitle, style = Relay.type.body(16, color = c.neutral[700]).copy(textAlign = TextAlign.Center))
  }
}

@Composable
fun StatusChip(connection: Connection, onRetry: () -> Unit) {
  val c = Relay.colors
  AnimatedContent(connection, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) }) { state ->
    val press = rememberPress()
    val (label, fill, ink, dot) =
      when (state) {
        Connection.Online -> Chip("Online", c.ink[100], c.ink[800], c.ink[500])
        Connection.Connecting -> Chip("Connecting…", c.neutral[200], c.neutral[800], c.neutral[500])
        Connection.Offline -> Chip("Offline", if (press.pressed) c.coral[300] else c.coral[200], c.coral[800], c.coral[600])
      }

    Row(
      Modifier.height(38.dp)
        .surface(Pill, fill)
        .then(if (state == Connection.Offline) Modifier.tap(press, onClick = onRetry) else Modifier)
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Box(Modifier.size(8.dp).surface(CircleShape, dot))
      BasicText(label, style = Relay.type.body(12, FontWeight.SemiBold, ink, lineHeight = 1.3f))
    }
  }
}

private val BACK_ONLINE = 1.6.seconds

@Composable
fun OfflineChip(
  connection: Connection,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
  padding: PaddingValues = PaddingValues(),
) {
  var shown by remember { mutableStateOf(connection != Connection.Online) }
  LaunchedEffect(connection) {
    if (connection == Connection.Online) delay(BACK_ONLINE)
    shown = connection != Connection.Online
  }

  AnimatedVisibility(shown, modifier, enter = Unfold, exit = Fold) {
    Box(Modifier.padding(padding)) { StatusChip(connection, onRetry) }
  }
}

private data class Chip(val label: String, val fill: Color, val ink: Color, val dot: Color)

@Composable
fun Badge(count: Int) {
  val c = Relay.colors
  AnimatedVisibility(
    visible = count > 0,
    enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(),
    exit = scaleOut() + fadeOut(),
  ) {
    Box(
      Modifier.defaultMinSize(minWidth = 22.dp).height(22.dp).surface(Pill, c.accent, c.fill, c.sheen).padding(horizontal = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedContent(
        targetState = count,
        transitionSpec = {
          val up = targetState > initialState
          (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith (slideOutVertically { if (up) -it else it } + fadeOut())
        },
      ) { value ->
        BasicText("$value", style = Relay.type.body(12, FontWeight.Bold, c.bg, lineHeight = 1.2f).copy(textAlign = TextAlign.Center))
      }
    }
  }
}

@Composable
fun Spinner(size: Dp, onMedia: Boolean = false) {
  val c = Relay.colors
  val turn by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
  val track = if (onMedia) OnMedia.copy(alpha = 0.35f) else c.neutral[400]
  val head = if (onMedia) OnMedia else c.accent

  Canvas(Modifier.size(size)) {
    val width = (if (onMedia) 3.dp else 2.5.dp).toPx()
    val inset = width / 2
    val arc = Size(this.size.width - width, this.size.height - width)
    val at = Offset(inset, inset)

    drawArc(track, 0f, 360f, false, at, arc, style = Stroke(width))
    drawArc(head, turn - 135f, 90f, false, at, arc, style = Stroke(width, cap = StrokeCap.Butt))
  }
}

enum class Listing {
  Items,
  Loading,
  Failed,
  Empty,
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
  val shown = remember { MutableTransitionState(false).apply { targetState = true } }
  Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    AnimatedVisibility(shown, enter = fadeIn(tween(200, delayMillis = 300)), exit = ExitTransition.None) { Spinner(30.dp) }
  }
}

@Composable
fun LoadFailed(
  title: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
  arrangement: Arrangement.Vertical = Arrangement.Center,
) {
  val c = Relay.colors
  Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = arrangement) {
    Box(Modifier.size(120.dp).surface(CircleShape, c.coral[200], c.soft), contentAlignment = Alignment.Center) {
      IconGlyph(Icon.WifiOff, c.coral[700], 48.dp)
    }
    Spacer(Modifier.height(24.dp))
    BasicText(title, style = Relay.type.heading(25).copy(textAlign = TextAlign.Center))
    Spacer(Modifier.height(6.dp))
    BasicText("Can't reach the server.", style = Relay.type.body(15, color = c.neutral[700]).copy(textAlign = TextAlign.Center))

    Spacer(Modifier.height(22.dp))
    Button("Try again", onRetry, Modifier.width(190.dp), style = ButtonStyle.Secondary, icon = Icon.RotateCw, height = 52.dp, fontSize = 17)
  }
}

@Composable
fun KindPicker(kinds: List<Kind>, selected: Kind, onPick: (Kind) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    kinds.chunked(3).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { row.forEach { kind -> KindChoice(kind, kind == selected) { onPick(kind) } } }
    }
  }
}

private const val SQUEEZED = 0.88f

@Composable
private fun KindChoice(kind: Kind, selected: Boolean, onPick: () -> Unit) {
  val accent = Relay.colors.accent
  val press = rememberPress()
  val scale = remember { Animatable(1f) }
  val ring = remember { Animatable(if (selected) 1f else 0f) }

  // Keyed on the source because rememberPress() hands back a new Press on every recomposition.
  LaunchedEffect(press.source) {
    press.source.interactions.filterIsInstance<PressInteraction>().collectLatest { interaction ->
      // Always run the squeeze to the end, even on a quick tap, then spring back.
      scale.animateTo(SQUEEZED, spring(stiffness = Spring.StiffnessHigh))
      if (interaction !is PressInteraction.Press) scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f))
    }
  }
  LaunchedEffect(selected) {
    if (selected) ring.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f)) else ring.animateTo(0f, tween(150))
  }

  Box(
    Modifier.size(56.dp)
      // tap() comes before graphicsLayer so the touch target doesn't shrink with the portrait.
      .tap(press, onClick = onPick)
      .graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
      }
      .drawBehind {
        val grown = ring.value
        if (grown > 0f) drawCircle(accent, size.minDimension / 2 + 4.5.dp.toPx() * grown, style = Stroke(3.dp.toPx() * grown))
      }
  ) {
    Portrait(kind, 56.dp)
  }
}

@Composable
fun Toast(text: String, modifier: Modifier = Modifier) {
  val c = Relay.colors
  BasicText(
    text,
    modifier.fillMaxWidth().surface(Pill, c.neutral[900], c.fill, c.sheen).padding(horizontal = 20.dp, vertical = 14.dp),
    style = Relay.type.body(14, color = c.neutral[100], lineHeight = 1.3f),
  )
}

@Composable
fun BottomSheet(open: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val c = Relay.colors
  Box(Modifier.fillMaxSize()) {
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
      Box(
        Modifier.fillMaxSize()
          .surface(RoundedCornerShape(0.dp), c.media.copy(alpha = 0.55f))
          .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
      )
    }

    AnimatedVisibility(
      open,
      modifier = Modifier.align(Alignment.BottomCenter),
      enter = slideInVertically { it } + fadeIn(),
      exit = slideOutVertically { it } + fadeOut(),
    ) {
      val shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
      Column(
        Modifier.fillMaxWidth()
          .surface(shape, c.bg, c.shadowLg)
          .clip(shape)
          .grain()
          .clickable(remember { MutableInteractionSource() }, indication = null) {}
          .padding(start = 22.dp, end = 22.dp, top = 12.dp)
          .bottomInsets(34.dp),
      ) {
        Box(
          Modifier.align(Alignment.CenterHorizontally).padding(bottom = 20.dp).size(40.dp, 5.dp).surface(Pill, c.neutral[400])
        )
        content()
      }
    }
  }
}
