package com.lockpicking.bench.domain.game

import com.lockpicking.bench.domain.model.LockModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyShareTest {
  private fun share(day: Long = DailyShare.FIRST_DAY, stars: Int = 3) =
    DailyShare(DailyLock(day, LockModel.Brass, GameTier.Journeyman), millis = 83_400L, stars = stars, raked = false, streak = 1)

  @Test
  fun `the first daily lock is number one`() = assertEquals(1L, share().number)

  @Test
  fun `each day after counts up by one`() = assertEquals(4L, share(day = DailyShare.FIRST_DAY + 3).number)

  @Test
  fun `a day before the first has no number`() = assertNull(share(day = DailyShare.FIRST_DAY - 1).number)

  @Test
  fun `the first daily lock was the second of December 2026`() =
    assertEquals(java.time.LocalDate.of(2026, 12, 2).toEpochDay(), DailyShare.FIRST_DAY)

  @Test
  fun `the stars are filled up to how many were earned`() {
    assertEquals("★★★", share(stars = 3).starLine)
    assertEquals("★☆☆", share(stars = 1).starLine)
    assertEquals("☆☆☆", share(stars = 0).starLine)
  }
}
