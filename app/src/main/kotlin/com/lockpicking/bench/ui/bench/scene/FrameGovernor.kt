package com.lockpicking.bench.ui.bench.scene

/**
 * Watches the frames go by and says when the full look is more than this phone can draw: a run of
 * [WINDOW] frames that were mostly late. It only ever steps down, and only once, so the picture
 * never flips back and forth.
 */
internal class FrameGovernor {
  enum class Tier { Full, Lean }

  var tier = Tier.Full
    private set

  private var last = 0L
  private var seen = 0
  private var late = 0

  /** Takes a frame's time. Returns true if this is the one that changed the [tier]. */
  fun onFrame(nanos: Long): Boolean {
    val gap = nanos - last
    last = nanos
    if (tier == Tier.Lean) return false
    if (gap !in 1..PARKED_NANOS) {
      // Frames come on demand: after a rest the count starts again.
      seen = 0
      late = 0
      return false
    }
    seen++
    if (gap > LATE_NANOS) late++
    if (seen < WINDOW) return false
    val struggling = late > MOSTLY
    seen = 0
    late = 0
    if (struggling) tier = Tier.Lean
    return struggling
  }

  companion object {
    /** About a second and a half of steady motion. */
    const val WINDOW = 90

    /** How many of [WINDOW] may be late: a load or a lock swap drops a few on any phone. */
    const val MOSTLY = 60

    /** Under 45 frames a second. */
    const val LATE_NANOS = 22_000_000L

    /** Longer than this between frames is a rest, not a slow one. */
    const val PARKED_NANOS = 250_000_000L
  }
}
