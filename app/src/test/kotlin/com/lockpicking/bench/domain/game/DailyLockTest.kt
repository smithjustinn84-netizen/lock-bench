package com.lockpicking.bench.domain.game

import com.lockpicking.bench.domain.model.LockModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyLockTest {
  /** Days already played. If this fails, the rule has changed under everyone who shares a lock. */
  @Test
  fun `a day's lock never changes`() {
    val days = (20_000L..20_004L).map { DailyLock.of(it) }
    assertEquals(GOLDEN, days.map { Triple(it.lock, it.tier, it.bindingOrder(5)) })
  }

  @Test
  fun `the order names every pin once, whatever the lock`() {
    for (day in 20_000L until 20_200L) {
      for (pins in 4..5) assertEquals((0 until pins).toList(), DailyLock.of(day).bindingOrder(pins).sorted())
    }
  }

  @Test
  fun `a year has every lock at every tier and plenty of orders`() {
    val year = (20_000L until 20_365L).map { DailyLock.of(it) }
    assertEquals(LockModel.entries.size * GameTier.entries.size, year.map { it.lock to it.tier }.toSet().size)
    assertEquals(24, year.map { it.bindingOrder(4) }.toSet().size)
    assertTrue(year.map { it.bindingOrder(5) }.toSet().size > 90)
  }

  @Test
  fun `days before 1970 have a lock too`() {
    assertEquals((0 until 4).toList(), DailyLock.of(-1L).bindingOrder(4).sorted())
  }

  private companion object {
    val GOLDEN = listOf(
      Triple(LockModel.Trainer, GameTier.Journeyman, listOf(2, 0, 1, 4, 3)),
      Triple(LockModel.Trainer, GameTier.Master, listOf(2, 0, 4, 1, 3)),
      Triple(LockModel.Trainer, GameTier.Master, listOf(0, 2, 1, 3, 4)),
      Triple(LockModel.Brass, GameTier.Master, listOf(0, 1, 3, 4, 2)),
      Triple(LockModel.Laminated, GameTier.Apprentice, listOf(4, 0, 1, 3, 2)),
    )
  }
}
