package com.lockpicking.bench.domain.game

/**
 * What a player sends about the day they opened [lock]: how long it took, its stars, whether the
 * rake did it, and the [streak] of days running it made.
 */
data class DailyShare(val lock: DailyLock, val millis: Long, val stars: Int, val raked: Boolean, val streak: Int) {
  /** Which daily lock this is, the first being 1, or null for a day before the first, which only a clock set back can give. */
  val number: Long? get() = (lock.day - FIRST_DAY + 1).takeIf { it >= 1 }

  /** The stars as they read in a message: [stars] filled, then the rest of three hollow. */
  val starLine: String get() = "★".repeat(stars.coerceIn(0, MAX_STARS)) + "☆".repeat(MAX_STARS - stars.coerceIn(0, MAX_STARS))

  companion object {
    /** 2026-12-02, the first daily lock. Never change it: every day already shared would be renumbered. */
    const val FIRST_DAY = 20_789L
    private const val MAX_STARS = 3
  }
}
