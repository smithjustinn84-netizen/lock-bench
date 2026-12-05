package com.lockpicking.bench.domain.lesson

import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.lock.PinFeel
import com.lockpicking.bench.domain.lock.TorqueBand

/** The first lesson's steps, in order. Each is done by something the lock does, never by a timer. */
enum class LessonStep {
  /** Pull the wrench until it takes up against the pins. */
  Tension,

  /** Run the pick under the pins. */
  Probe,

  /** With tension on, find the pin that feels stiff. */
  FindBinding,

  /** Lift it until it sets. */
  SetPin,

  /** Set the rest, one bind at a time, and open the lock. */
  Finish,
}

/** Something gone wrong that the lesson stops to explain. It clears when the lock is put right. */
enum class LessonSnag {
  /** A pin was lifted past its set and jammed. Cleared when the wrench is eased and it slips back. */
  Overset,

  /** The wrench came off with pins set and they fell. Cleared when the wrench takes up again. */
  Dropped,

  /** The wrench is pulled so hard the binding pin will not lift. Cleared when it is eased. */
  Seized,
}

/**
 * The first lesson, as a state machine fed the lock's events and torque band. Pure Kotlin: it
 * knows nothing about the screen, and nothing here runs on a clock, because a thumb held still
 * on the bench makes no frames.
 *
 * A step is done by the event that shows it was learned. Setting a pin or opening the lock is
 * that whatever step the lesson is on, so a player who is ahead of it is never held back; the
 * other steps only count in their turn.
 */
class Lesson(private val pinCount: Int) {
  var step: LessonStep = LessonStep.Tension
    private set

  /** What has gone wrong and is being explained, or null. */
  var snag: LessonSnag? = null
    private set

  /** True once the lock has opened. */
  var finished: Boolean = false
    private set

  /** Bit i is set once the pick has been under pin i in the probe step. */
  private var probed = 0

  /** Hears one of the lock's events. Returns true if the step, the snag or [finished] changed. */
  fun onEvent(event: LockEvent): Boolean {
    if (finished) return false
    val before = Triple(step, snag, finished)
    when (event) {
      LockEvent.Opened -> {
        finished = true
        snag = null
      }

      is LockEvent.PinSet -> if (step < LessonStep.Finish) step = LessonStep.Finish

      is LockEvent.TensionBite -> onBite(event.heavy)

      is LockEvent.PinTouched -> onTouched(event.pin, event.feel)

      is LockEvent.PinOverset -> snag = LessonSnag.Overset

      is LockEvent.OversetReleased -> if (snag == LessonSnag.Overset) snag = null

      LockEvent.Dropped -> snag = LessonSnag.Dropped

      is LockEvent.Seized -> snag = LessonSnag.Seized

      else -> Unit
    }
    return before != Triple(step, snag, finished)
  }

  /** Hears where the torque sits now. Returns true if the snag changed. */
  fun onBand(band: TorqueBand): Boolean {
    if (snag == LessonSnag.Seized && band != TorqueBand.Heavy) {
      snag = null
      return true
    }
    return false
  }

  private fun onBite(heavy: Boolean) {
    if (heavy) {
      snag = LessonSnag.Seized
      return
    }
    if (snag == LessonSnag.Dropped) snag = null
    if (step == LessonStep.Tension) step = LessonStep.Probe
  }

  private fun onTouched(pin: Int, feel: PinFeel) {
    when (step) {
      LessonStep.Probe -> {
        probed = probed or (1 shl pin)
        if (Integer.bitCount(probed) >= minOf(PROBE_PINS, pinCount)) step = LessonStep.FindBinding
      }

      LessonStep.FindBinding -> if (feel == PinFeel.Binding) step = LessonStep.SetPin

      else -> Unit
    }
  }

  private companion object {
    /** How many different pins the pick has to go under to finish the probe step. */
    const val PROBE_PINS = 3
  }
}
