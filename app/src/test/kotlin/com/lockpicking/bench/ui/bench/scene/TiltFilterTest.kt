package com.lockpicking.bench.ui.bench.scene

import com.lockpicking.bench.ui.bench.scene.TiltFilter.Companion.LIMIT_DEGREES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TiltFilterTest {
  private val filter = TiltFilter()

  /** Holds the phone with [right] of its weight along the right edge. Returns every turn reported. */
  private fun hold(right: Float, readings: Int = 200) = (1..readings).mapNotNull { filter.onGravity(right * G, G) }

  @Test
  fun `a level phone turns nothing`() = assertTrue(hold(0f).isEmpty())

  @Test
  fun `a held tilt settles and then goes quiet`() {
    assertTrue(hold(0.2f).isNotEmpty())
    assertTrue(hold(0.2f).isEmpty())
  }

  @Test
  fun `the lights ease over instead of jumping`() {
    val turns = hold(0.3f)
    assertEquals(turns.sorted(), turns)
    assertTrue(turns.first() < turns.last() / 4)
  }

  @Test
  fun `left and right mirror each other`() {
    val right = hold(0.2f).last()
    assertEquals(-right, TiltFilter().let { left -> (1..200).mapNotNull { left.onGravity(-0.2f * G, G) } }.last(), 1e-4f)
  }

  @Test
  fun `a phone on its edge stops at the limit`() {
    val turns = hold(1f)
    assertTrue(turns.all { it <= LIMIT_DEGREES })
    assertEquals(LIMIT_DEGREES, turns.last(), 0.5f)
  }

  @Test
  fun `a hand's tremor moves nothing`() {
    hold(0.2f)
    val shakes = (1..200).mapNotNull { filter.onGravity((0.2f + if (it % 2 == 0) 0.004f else -0.004f) * G, G) }
    assertTrue("$shakes", shakes.isEmpty())
  }

  @Test
  fun `free fall and bad readings are ignored`() {
    assertNull(filter.onGravity(0.4f, 0.5f))
    assertTrue((1..200).mapNotNull { filter.onGravity(G * 1.2f, G) }.all { it.isFinite() })
  }

  private companion object {
    const val G = 9.81f
  }
}
