package com.lockpicking.bench.domain.game

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyStreakTest {
  private fun streak(vararg opened: Long) = DailyStreak.of(opened.toList(), TODAY)

  @Test
  fun `nothing opened is no streak`() = assertEquals(DailyStreak(0, 0), streak())

  @Test
  fun `today alone is a streak of one`() = assertEquals(DailyStreak(1, 1), streak(TODAY))

  @Test
  fun `a run up to yesterday is alive until today is over`() {
    assertEquals(DailyStreak(2, 2), streak(TODAY - 2, TODAY - 1))
    assertEquals(DailyStreak(3, 3), streak(TODAY - 2, TODAY - 1, TODAY))
  }

  @Test
  fun `a run that ended the day before yesterday is broken, but remembered`() =
    assertEquals(DailyStreak(0, 3), streak(TODAY - 4, TODAY - 3, TODAY - 2))

  @Test
  fun `a missed day starts the count again`() = assertEquals(DailyStreak(1, 2), streak(TODAY - 3, TODAY - 2, TODAY))

  @Test
  fun `the order the days come in does not matter, nor does a day twice`() =
    assertEquals(DailyStreak(3, 3), streak(TODAY, TODAY - 2, TODAY - 1, TODAY))

  @Test
  fun `a day after today does not count`() {
    assertEquals(DailyStreak(1, 1), streak(TODAY, TODAY + 1, TODAY + 2))
    assertEquals(DailyStreak(0, 0), streak(TODAY + 1))
  }

  private companion object {
    const val TODAY = 20_000L
  }
}
