package com.lockpicking.bench.domain.game

/**
 * Days in a row on which the daily lock was opened: the run that is [current], and the [longest]
 * there has been.
 */
data class DailyStreak(val current: Int, val longest: Int) {
  companion object {
    /**
     * The streak as of [today], from the [opened] days. Today's lock can still be opened, so a
     * run up to yesterday is not broken yet. A day after today is a clock that was set ahead,
     * and does not count.
     */
    fun of(opened: Collection<Long>, today: Long): DailyStreak {
      val days = opened.filter { it <= today }.toSortedSet()
      var run = 0
      var longest = 0
      var last = Long.MIN_VALUE
      for (day in days) {
        run = if (run > 0 && day == last + 1) run + 1 else 1
        longest = maxOf(longest, run)
        last = day
      }
      val alive = run > 0 && last >= today - 1
      return DailyStreak(current = if (alive) run else 0, longest = longest)
    }
  }
}
