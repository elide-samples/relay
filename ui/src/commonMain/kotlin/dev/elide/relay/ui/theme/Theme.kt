package dev.elide.relay.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.random.Random

val Brand = Color(0xFF34508F)
val Brand2 = Color(0xFFD9785B)

val OnMedia = Color(0xFFF1F5FF)

/** Index with the tone, 100 to 900 in steps of 100. */
@Immutable
class Ramp(private val steps: List<Color>) {
  operator fun get(step: Int): Color = steps[step / 100 - 1]

  /** Dark palettes reverse the ramp so controls can use the same tone indices. */
  fun mirrored() = Ramp(steps.reversed())
}

private fun ramp(vararg argb: Long) = Ramp(argb.map(::Color))

private val neutralLight = ramp(0xFFF1F5FF, 0xFFE1E8F7, 0xFFCCD4E7, 0xFFAFB7CC, 0xFF8F98AD, 0xFF727A8E, 0xFF575D6E, 0xFF3D424E, 0xFF282B33)
private val inkLight = ramp(0xFFF0F5FF, 0xFFDDE8FF, 0xFFC1D5FD, 0xFF94B6FE, 0xFF7396E2, 0xFF5878BE, 0xFF405B96, 0xFF2D416C, 0xFF1E2B45)
private val coralLight = ramp(0xFFFFF2EE, 0xFFFEE0D7, 0xFFFFC5B3, 0xFFFE997B, 0xFFE17655, 0xFFBC593B, 0xFF944128, 0xFF6B2D1B, 0xFF451F14)

/** Offsets, blur and spread are in dp. Only drop shadows can spread. */
@Immutable
sealed interface Shadow {
  val y: Float
  val blur: Float
  val color: Color

  @Immutable
  class Drop(override val y: Float, override val blur: Float, override val color: Color, val spread: Float = 0f) : Shadow

  @Immutable class Inset(override val y: Float, override val blur: Float, override val color: Color) : Shadow
}

@Immutable class Volume(val layers: List<Shadow>)

private fun inset(y: Float, blur: Float, color: Color) = Shadow.Inset(y, blur, color)

private fun drop(y: Float, blur: Float, color: Color, spread: Float = 0f) = Shadow.Drop(y, blur, color, spread)

@Immutable
class Palette(
  val dark: Boolean,
  val bg: Color,
  val surface: Color,
  val field: Color,
  val text: Color,
  val accent: Color,
  val accent2: Color,
  val media: Color,
  val neutral: Ramp,
  val ink: Ramp,
  val coral: Ramp,
  val raised: Volume,
  val pressed: Volume,
  val sunken: Volume,
  val fill: Volume,
  val soft: Volume,
  val shadowMd: Volume,
  val shadowLg: Volume,
  val sheen: Brush,
  val grainColor: Color,
) {
  val divider = text.copy(alpha = 0.16f)
}

private val ink = Color(0xFF1B1F2A)
private val white = Color.White
private val black = Color.Black

val LightPalette =
  Palette(
    dark = false,
    bg = Color(0xFFEEF0F4),
    surface = Color(0xFFE1E5EC),
    field = Color(0xFFFAFBFD),
    text = ink,
    accent = Color(0xFF34508F),
    accent2 = Color(0xFFD9785B),
    media = Color(0xFF0E1016),
    neutral = neutralLight,
    ink = inkLight,
    coral = coralLight,
    raised =
      Volume(
        listOf(
          drop(1f, 2f, ink.copy(alpha = 0.10f)),
          drop(6f, 14f, ink.copy(alpha = 0.30f), spread = -8f),
          inset(1f, 0f, white.copy(alpha = 0.7f)),
          inset(-2f, 3f, ink.copy(alpha = 0.07f)),
        )
      ),
    pressed = Volume(listOf(inset(2f, 5f, ink.copy(alpha = 0.18f)))),
    sunken = Volume(listOf(inset(2f, 4f, ink.copy(alpha = 0.09f)), inset(-1f, 0f, white.copy(alpha = 0.6f)))),
    fill =
      Volume(
        listOf(
          drop(2f, 3f, ink.copy(alpha = 0.14f)),
          drop(10f, 20f, ink.copy(alpha = 0.45f), spread = -10f),
          inset(1f, 0f, white.copy(alpha = 0.25f)),
          inset(-3f, 6f, black.copy(alpha = 0.16f)),
        )
      ),
    soft = Volume(listOf(inset(3f, 2f, white.copy(alpha = 0.45f)), inset(-4f, 8f, ink.copy(alpha = 0.10f)))),
    shadowMd = Volume(listOf(drop(3f, 10f, ink.copy(alpha = 0.16f)))),
    shadowLg = Volume(listOf(drop(12f, 32f, ink.copy(alpha = 0.22f)))),
    sheen = Brush.verticalGradient(0f to white.copy(alpha = 0.18f), 0.6f to white.copy(alpha = 0f)),
    grainColor = Color(0xFF1A1A1A).copy(alpha = 0.09f),
  )

private val textDark = Color(0xFFE8EBF1)

val DarkPalette =
  Palette(
    dark = true,
    bg = Color(0xFF12151C),
    surface = Color(0xFF1E232D),
    field = Color(0xFF0A0C11),
    text = textDark,
    accent = Color(0xFF8EA5DC),
    accent2 = Color(0xFFE8927A),
    media = Color(0xFF07080B),
    neutral = neutralLight.mirrored(),
    ink = inkLight.mirrored(),
    coral = coralLight.mirrored(),
    raised =
      Volume(
        listOf(
          drop(1f, 2f, black.copy(alpha = 0.4f)),
          drop(8f, 16f, black.copy(alpha = 0.6f), spread = -8f),
          inset(1f, 0f, white.copy(alpha = 0.07f)),
          inset(-2f, 3f, black.copy(alpha = 0.25f)),
        )
      ),
    pressed = Volume(listOf(inset(2f, 6f, black.copy(alpha = 0.5f)))),
    sunken = Volume(listOf(inset(2f, 5f, black.copy(alpha = 0.35f)), inset(-1f, 0f, white.copy(alpha = 0.05f)))),
    fill =
      Volume(
        listOf(
          drop(2f, 4f, black.copy(alpha = 0.4f)),
          drop(10f, 22f, black.copy(alpha = 0.7f), spread = -10f),
          inset(1f, 0f, white.copy(alpha = 0.3f)),
          inset(-3f, 6f, black.copy(alpha = 0.18f)),
        )
      ),
    soft = Volume(listOf(inset(2f, 1f, white.copy(alpha = 0.1f)), inset(-4f, 8f, black.copy(alpha = 0.25f)))),
    shadowMd = Volume(listOf(drop(0f, 0f, textDark.copy(alpha = 0.08f), spread = 1f), drop(4f, 14f, black.copy(alpha = 0.4f)))),
    shadowLg = Volume(listOf(drop(0f, 0f, textDark.copy(alpha = 0.10f), spread = 1f), drop(14f, 36f, black.copy(alpha = 0.55f)))),
    sheen = Brush.verticalGradient(0f to white.copy(alpha = 0.12f), 0.6f to white.copy(alpha = 0f)),
    grainColor = white.copy(alpha = 0.05f),
  )

/** The platforms load these. [heading] and [display] are Bricolage Grotesque at two optical sizes and [body] is Figtree. */
@Immutable
class RelayFonts(val heading: FontFamily, val display: FontFamily, val body: FontFamily) {
  companion object {
    val System = RelayFonts(FontFamily.SansSerif, FontFamily.SansSerif, FontFamily.SansSerif)
  }
}

@Immutable
class RelayType(private val fonts: RelayFonts, private val text: Color) {
  fun heading(size: Int, color: Color = text) =
    TextStyle(
      color = color,
      fontFamily = if (size > 24) fonts.display else fonts.heading,
      fontWeight = FontWeight.SemiBold,
      fontSize = size.sp,
      lineHeight = (size * 1.12f).sp,
      letterSpacing = (-0.015).em,
    )

  fun body(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = text, lineHeight: Float = 1.55f) =
    TextStyle(
      color = color,
      fontFamily = fonts.body,
      fontWeight = weight,
      fontSize = size.sp,
      lineHeight = (size * lineHeight).sp,
    )
}

private class Theme(val palette: Palette, val type: RelayType, val grain: ImageBitmap)

private val LocalTheme = staticCompositionLocalOf<Theme> { error("RelayTheme is not set") }

object Relay {
  val colors: Palette
    @Composable @ReadOnlyComposable get() = LocalTheme.current.palette

  val type: RelayType
    @Composable @ReadOnlyComposable get() = LocalTheme.current.type

  val grain: ImageBitmap
    @Composable @ReadOnlyComposable get() = LocalTheme.current.grain
}

@Composable
fun RelayTheme(fonts: RelayFonts, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
  val palette = if (dark) DarkPalette else LightPalette
  val density = LocalDensity.current.density
  val theme =
    remember(palette, fonts, density) { Theme(palette, RelayType(fonts, palette.text), grain(palette.grainColor, density)) }

  CompositionLocalProvider(LocalTheme provides theme, content = content)
}

private const val GRAIN_DP = 180

private fun grain(color: Color, density: Float): ImageBitmap {
  val side = (GRAIN_DP * density).roundToInt()
  val bitmap = ImageBitmap(side, side)
  val canvas = Canvas(bitmap)

  val random = Random(1180)
  val levels = 8
  val cells = Array(levels) { ArrayList<Float>() }
  for (y in 0..<GRAIN_DP) {
    for (x in 0..<GRAIN_DP) {
      // Average of three samples, so most cells end up near half opacity.
      val value = ((random.nextFloat() + random.nextFloat() + random.nextFloat()) / 3f).coerceIn(0f, 0.999f)
      cells[(value * levels).toInt()].apply {
        add((x + 0.5f) * density)
        add((y + 0.5f) * density)
      }
    }
  }

  val paint = Paint().apply {
    strokeWidth = density
    strokeCap = StrokeCap.Square
  }
  cells.forEachIndexed { level, points ->
    if (points.isEmpty()) return@forEachIndexed
    paint.color = color.copy(alpha = color.alpha * (level + 0.5f) / levels)
    canvas.drawRawPoints(PointMode.Points, points.toFloatArray(), paint)
  }

  return bitmap
}
