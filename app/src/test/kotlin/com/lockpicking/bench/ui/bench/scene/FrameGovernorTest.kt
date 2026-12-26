package com.lockpicking.bench.ui.bench.scene

import com.lockpicking.bench.ui.bench.scene.FrameGovernor.Companion.MOSTLY
import com.lockpicking.bench.ui.bench.scene.FrameGovernor.Companion.WINDOW
import com.lockpicking.bench.ui.bench.scene.FrameGovernor.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FrameGovernorTest {
  private val governor = FrameGovernor()
  private var now = 1_000_000_000L

  /** Draws [count] frames [millis] apart. Returns how many of them changed the tier. */
  private fun frames(count: Int, millis: Long) = (1..count).count {
    now += millis * 1_000_000
    governor.onFrame(now)
  }

  /** The first frame only starts the clock. */
  private fun start() = frames(1, 0)

  @Test
  fun `a phone that keeps up keeps the full look`() {
    start()
    frames(WINDOW * 5, millis = 16)
    assertEquals(Tier.Full, governor.tier)
  }

  @Test
  fun `a phone that is mostly late steps down once`() {
    start()
    assertEquals(1, frames(WINDOW, millis = 30))
    assertEquals(Tier.Lean, governor.tier)
    assertEquals(0, frames(WINDOW * 3, millis = 30))
  }

  @Test
  fun `it waits for a whole window before judging`() {
    start()
    frames(WINDOW - 1, millis = 30)
    assertEquals(Tier.Full, governor.tier)
  }

  @Test
  fun `a load that drops some frames is forgiven`() {
    start()
    frames(MOSTLY, millis = 30)
    frames(WINDOW - MOSTLY, millis = 16)
    assertEquals(Tier.Full, governor.tier)
  }

  @Test
  fun `each window is judged on its own`() {
    start()
    repeat(4) {
      frames(MOSTLY, millis = 30)
      frames(WINDOW - MOSTLY, millis = 16)
    }
    assertEquals(Tier.Full, governor.tier)
  }

  @Test
  fun `a rest between frames is not a slow frame`() {
    start()
    repeat(WINDOW * 2) {
      assertFalse(frames(1, millis = 400) > 0)
    }
    assertEquals(Tier.Full, governor.tier)
  }

  @Test
  fun `short pauses between bursts are not a struggle`() {
    // What a hand tipping the phone asks for: SceneView draws every frame for half a second after
    // each request, then parks until the next.
    start()
    repeat(40) {
      frames(30, millis = 16)
      frames(1, millis = 120)
    }
    assertEquals(Tier.Full, governor.tier)
  }

  @Test
  fun `a rest starts the count again`() {
    start()
    frames(WINDOW - 1, millis = 30)
    frames(1, millis = 1_000)
    assertEquals(0, frames(WINDOW - 1, millis = 30))
    assertEquals(1, frames(1, millis = 30))
  }

  @Test
  fun `it never steps back up`() {
    start()
    frames(WINDOW, millis = 30)
    frames(WINDOW * 5, millis = 8)
    assertEquals(Tier.Lean, governor.tier)
  }
}
