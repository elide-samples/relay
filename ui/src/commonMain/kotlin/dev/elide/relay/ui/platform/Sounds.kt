package dev.elide.relay.ui.platform

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

private const val RATE = 22_050
private const val ATTACK_S = 0.005

/** A sine that glides linearly from [from] to [to] Hz. [third] is the level of an optional third harmonic. */
private class Tone(val from: Double, val to: Double, val seconds: Double, val peak: Double, val third: Double = 0.0)

/** Renders the sound as a WAV file (16-bit mono PCM at 22050 Hz). */
fun Sound.wav(): ByteArray {
  val tones =
    when (this) {
      Sound.Sent -> listOf(Tone(880.0, 1320.0, 0.090, 0.25))
      Sound.Received -> listOf(Tone(660.0, 660.0, 0.070, 0.3), Tone(880.0, 880.0, 0.090, 0.3))
      Sound.Joined -> listOf(523.0, 659.0, 784.0).map { Tone(it, it, 0.080, 0.3) }
      Sound.Denied -> listOf(Tone(196.0, 196.0, 0.160, 0.25, third = 1.0 / 3))
    }

  return riff(tones.map(::render))
}

/** The envelope is a 5 ms linear attack followed by an exponential decay that reaches -60 dB at the end of the tone. */
private fun render(tone: Tone): ShortArray {
  val count = (tone.seconds * RATE).roundToInt()
  val decay = ln(1000.0) / (tone.seconds - ATTACK_S)
  // Fundamental plus harmonic can add up to 1 + third at most, so dividing by that keeps the output within tone.peak.
  val scale = tone.peak / (1 + tone.third)
  var phase = 0.0

  return ShortArray(count) { i ->
    val t = i.toDouble() / RATE
    val frequency = tone.from + (tone.to - tone.from) * (t / tone.seconds)
    phase += 2 * PI * frequency / RATE

    val envelope = if (t < ATTACK_S) t / ATTACK_S else exp(-decay * (t - ATTACK_S))
    val value = (sin(phase) + tone.third * sin(3 * phase)) * scale * envelope
    (value * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
  }
}

private fun riff(chunks: List<ShortArray>): ByteArray {
  val data = chunks.sumOf { it.size } * 2
  val out = ByteArray(44 + data)
  var at = 0

  fun ascii(text: String) = text.forEach { out[at++] = it.code.toByte() }
  fun int(value: Int, bytes: Int) = repeat(bytes) { out[at++] = (value ushr (8 * it)).toByte() }

  ascii("RIFF")
  int(36 + data, 4)
  ascii("WAVE")

  ascii("fmt ")
  int(16, 4)
  int(1, 2) // PCM
  int(1, 2) // mono
  int(RATE, 4)
  int(RATE * 2, 4) // bytes per second
  int(2, 2) // bytes per frame
  int(16, 2) // bits per sample

  ascii("data")
  int(data, 4)
  for (samples in chunks) for (sample in samples) int(sample.toInt(), 2)

  return out
}
