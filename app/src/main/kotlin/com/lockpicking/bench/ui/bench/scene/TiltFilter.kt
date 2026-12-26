package com.lockpicking.bench.ui.bench.scene

import kotlin.math.abs
import kotlin.math.asin

/**
 * Turns the way the phone is rolled in the hands into a turn of the lights, so the highlights slide
 * over the metal as it tips. Smoothed, and still while the phone is: a resting phone reports
 * nothing, and the scene can park.
 */
internal class TiltFilter {
  private var smoothed = 0f
  private var reported = 0f

  /**
   * Takes a reading: [right] is gravity along the screen's right edge, [total] all of it. Returns
   * the turn in degrees if it has moved enough to show, or null.
   */
  fun onGravity(right: Float, total: Float): Float? {
    if (total < MIN_GRAVITY) return null
    val roll = Math.toDegrees(asin((right / total).coerceIn(-1f, 1f)).toDouble()).toFloat()
    val target = (roll * GAIN).coerceIn(-LIMIT_DEGREES, LIMIT_DEGREES)
    smoothed += (target - smoothed) * SMOOTHING
    if (abs(smoothed - reported) < STEP_DEGREES) return null
    reported = smoothed
    return reported
  }

  companion object {
    const val LIMIT_DEGREES = 14f
    private const val GAIN = 0.7f
    private const val SMOOTHING = 0.14f

    /** Below what an eye catches in a highlight, above what a hand shakes. */
    private const val STEP_DEGREES = 0.25f
    private const val MIN_GRAVITY = 1f
  }
}
