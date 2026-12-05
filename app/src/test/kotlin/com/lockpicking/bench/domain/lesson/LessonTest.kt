package com.lockpicking.bench.domain.lesson

import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.lock.PinFeel
import com.lockpicking.bench.domain.lock.TorqueBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonTest {
  private val lesson = Lesson(pinCount = 4)

  private fun feed(vararg events: LockEvent) = events.forEach { lesson.onEvent(it) }

  private fun touch(pin: Int, feel: PinFeel = PinFeel.Springy) = LockEvent.PinTouched(pin, feel)

  private val bite = LockEvent.TensionBite(heavy = false)

  @Test
  fun `starts on tension, with nothing wrong`() {
    assertEquals(LessonStep.Tension, lesson.step)
    assertNull(lesson.snag)
    assertFalse(lesson.finished)
  }

  @Test
  fun `the whole lesson, step by step`() {
    feed(bite)
    assertEquals(LessonStep.Probe, lesson.step)
    feed(touch(0), touch(1), touch(2))
    assertEquals(LessonStep.FindBinding, lesson.step)
    feed(touch(3, PinFeel.Binding))
    assertEquals(LessonStep.SetPin, lesson.step)
    feed(LockEvent.PinSet(3, setCount = 1))
    assertEquals(LessonStep.Finish, lesson.step)
    feed(LockEvent.PinSet(0, 2), LockEvent.PinSet(1, 3), LockEvent.PinSet(2, 4), LockEvent.Opened)
    assertTrue(lesson.finished)
  }

  @Test
  fun `probing counts different pins, not touches`() {
    feed(bite, touch(1), touch(1), touch(1), touch(2))
    assertEquals(LessonStep.Probe, lesson.step)
    feed(touch(0))
    assertEquals(LessonStep.FindBinding, lesson.step)
  }

  @Test
  fun `a lock with fewer pins than the probe asks for needs every one`() {
    val small = Lesson(pinCount = 2)
    small.onEvent(bite)
    small.onEvent(touch(0))
    assertEquals(LessonStep.Probe, small.step)
    small.onEvent(touch(1))
    assertEquals(LessonStep.FindBinding, small.step)
  }

  @Test
  fun `touching the binding pin early does not skip finding it`() {
    feed(bite, touch(0, PinFeel.Binding))
    assertEquals(LessonStep.Probe, lesson.step)
  }

  @Test
  fun `touching pins before tension does nothing`() {
    feed(touch(0), touch(1), touch(2), touch(3, PinFeel.Binding))
    assertEquals(LessonStep.Tension, lesson.step)
  }

  @Test
  fun `a set skips ahead to finishing, whatever step it comes on`() {
    feed(bite, LockEvent.PinSet(0, 1))
    assertEquals(LessonStep.Finish, lesson.step)
  }

  @Test
  fun `opening finishes the lesson from any step`() {
    feed(LockEvent.Opened)
    assertTrue(lesson.finished)
  }

  @Test
  fun `an overset is explained until the pin slips back`() {
    feed(bite, LockEvent.PinOverset(2))
    assertEquals(LessonSnag.Overset, lesson.snag)
    feed(LockEvent.OversetReleased(2))
    assertNull(lesson.snag)
  }

  @Test
  fun `a drop is explained until the wrench takes up again`() {
    feed(bite, LockEvent.PinSet(0, 1), LockEvent.Dropped)
    assertEquals(LessonSnag.Dropped, lesson.snag)
    feed(bite)
    assertNull(lesson.snag)
    assertEquals(LessonStep.Finish, lesson.step)
  }

  @Test
  fun `letting go of an overset pin is a drop`() {
    feed(bite, LockEvent.PinOverset(1), LockEvent.Dropped)
    assertEquals(LessonSnag.Dropped, lesson.snag)
  }

  @Test
  fun `a seize is explained until the wrench comes out of the heavy band`() {
    feed(bite, LockEvent.TensionBite(heavy = true))
    assertEquals(LessonSnag.Seized, lesson.snag)
    assertFalse(lesson.onBand(TorqueBand.Heavy))
    assertEquals(LessonSnag.Seized, lesson.snag)
    assertTrue(lesson.onBand(TorqueBand.Firm))
    assertNull(lesson.snag)
  }

  @Test
  fun `a seized pin under the pick is a seize too`() {
    feed(bite, LockEvent.Seized(0))
    assertEquals(LessonSnag.Seized, lesson.snag)
  }

  @Test
  fun `the band leaves other snags alone`() {
    feed(bite, LockEvent.PinOverset(0))
    assertFalse(lesson.onBand(TorqueBand.Eased))
    assertEquals(LessonSnag.Overset, lesson.snag)
  }

  @Test
  fun `onEvent says whether anything changed`() {
    assertTrue(lesson.onEvent(bite))
    assertFalse(lesson.onEvent(bite))
    assertFalse(lesson.onEvent(LockEvent.WardHit))
  }

  @Test
  fun `nothing changes once the lock is open`() {
    feed(LockEvent.Opened)
    assertFalse(lesson.onEvent(LockEvent.Dropped))
    assertNull(lesson.snag)
  }
}
