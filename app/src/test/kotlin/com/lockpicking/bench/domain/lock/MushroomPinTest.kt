package com.lockpicking.bench.domain.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MushroomPinTest {
  private val events = mutableListOf<LockEvent>()

  // One mushroom and nothing else, so the plug rests on its taper as soon as it takes up.
  private val spec = PinSpec(1, liftToShear = 0.046f, springRest = 0.166f, mushroom = true)
  private val lock = LockMechanics(listOf(spec), onEvent = { events += it })

  private fun settle() = repeat(120) { lock.step(FRAME) }

  /** Pushes for [wanted] a frame at a time, as the bench does, until the pin stops or the lock opens. */
  private fun push(wanted: Float) = repeat(180) {
    lock.press(0, lock.reach(0, wanted, FRAME).coerceAtMost(lock.liftLimit(0)), wanted)
    lock.step(FRAME)
  }

  @Test
  fun `a driver is one kind of security pin, never two`() {
    assertThrows(IllegalArgumentException::class.java) { PinSpec(1, 0.04f, 0.16f, spool = true, mushroom = true) }
    assertThrows(IllegalArgumentException::class.java) { PinSpec(1, 0.04f, 0.16f, serrated = true, mushroom = true) }
  }

  @Test
  fun `the plug creeps further in as the pin is lifted, a little at a time`() {
    lock.applyTorque(LIGHT)
    var last = lock.falseSetDepth
    assertTrue("$last", last > 0f && last < 0.5f)
    for (lift in listOf(0.008f, 0.014f, 0.020f, 0.026f)) {
      push(lift)
      assertTrue("at $lift: ${lock.falseSetDepth} after $last", lock.falseSetDepth > last)
      last = lock.falseSetDepth
    }
    val steps = events.filterIsInstance<LockEvent.PlugCreep>().map { it.step }
    assertEquals(steps.sorted().distinct(), steps)
    assertTrue("$steps", steps.size >= 3)
  }

  @Test
  fun `the creep is kept when the pick lets go`() {
    lock.applyTorque(LIGHT)
    push(0.020f)
    val depth = lock.falseSetDepth
    lock.release()
    settle()
    assertEquals(0f, lock.keyLift(0), 0f)
    assertEquals(depth, lock.falseSetDepth, 0.02f)
  }

  @Test
  fun `the cap turns the plug back under a light wrench, and the pin sets`() {
    lock.applyTorque(LIGHT)
    push(spec.liftToShear)
    assertTrue(lock.opened)
    assertTrue(events.any { it is LockEvent.FalseSet })
    assertEquals(
      (1..LockMechanics.COUNTER_ROTATION_STEPS).toList(),
      events.filterIsInstance<LockEvent.CounterRotation>().map { it.step },
    )
  }

  @Test
  fun `the cap blocks at a torque that still lets the pick part way over a spool`() {
    lock.applyTorque(LockMechanics.T_MUSHROOM_BLOCK)
    push(spec.liftToShear)
    assertFalse(lock.opened)
    assertTrue(lock.keyLift(0) < spec.liftToShear - LockMechanics.MUSHROOM_CAP)
    assertEquals(0, lock.blockedPin)
    assertTrue(events.contains(LockEvent.SpoolBlocked(0)))
    assertFalse(events.any { it is LockEvent.CounterRotation })

    events.clear()
    val spool = PinSpec(1, liftToShear = 0.032f, springRest = 0.152f, spool = true)
    val spoolLock = LockMechanics(listOf(spool), onEvent = { events += it })
    spoolLock.applyTorque(LockMechanics.T_MUSHROOM_BLOCK)
    spoolLock.press(0, spoolLock.liftLimit(0), spool.liftToShear)
    assertTrue(events.any { it is LockEvent.CounterRotation })
  }

  @Test
  fun `easing the wrench with the pick held lets the cap through`() {
    lock.applyTorque(0.5f)
    push(spec.liftToShear)
    assertFalse(lock.opened)
    lock.applyTorque(LIGHT)
    push(spec.liftToShear)
    assertTrue(lock.opened)
  }

  @Test
  fun `a plain pin still unset keeps the plug off the taper`() {
    val both = LockMechanics(listOf(spec, PinSpec(2, liftToShear = 0.03f, springRest = 0.15f)))
    both.applyTorque(LIGHT)
    assertEquals(0f, both.falseSetDepth, 0f)
    assertEquals(1, both.bindingPin)
  }

  @Test
  fun `letting the wrench go gives up the creep`() {
    lock.applyTorque(LIGHT)
    push(0.020f)
    lock.release()
    lock.applyTorque(0f)
    settle()
    assertEquals(0f, lock.falseSetDepth, 0f)
    assertEquals(0f, lock.driverLift(0), 0f)
  }

  private companion object {
    const val FRAME = 1f / 60f
    const val LIGHT = 0.15f
  }
}
