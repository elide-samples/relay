package dev.elide.relay.ui.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class SoundsTest {
  @Test
  fun `wav header says 22050 Hz mono 16-bit`() {
    val bytes = Sound.Sent.wav()
    fun int(at: Int, size: Int) = (0 until size).sumOf { (bytes[at + it].toInt() and 0xFF) shl (8 * it) }

    assertEquals("RIFF", bytes.copyOfRange(0, 4).decodeToString())
    assertEquals("WAVE", bytes.copyOfRange(8, 12).decodeToString())

    assertEquals(1, int(22, 2))
    assertEquals(22_050, int(24, 4))
    assertEquals(16, int(34, 2))
    assertEquals(bytes.size - 44, int(40, 4))
    assertEquals(bytes.size - 8, int(4, 4))
  }
}
