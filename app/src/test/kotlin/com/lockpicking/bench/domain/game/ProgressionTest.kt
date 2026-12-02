package com.lockpicking.bench.domain.game

import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.isOpen
import com.lockpicking.bench.domain.model.LockModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {
  private fun board(vararg kept: Pair<Pair<LockModel, GameTier>, GameRecord>) = mapOf(*kept)

  @Test
  fun `apprentice is open on every lock from the start`() {
    LockModel.entries.forEach { assertTrue(board().isOpen(it, GameTier.Apprentice)) }
    LockModel.entries.forEach { assertFalse(board().isOpen(it, GameTier.Journeyman)) }
    LockModel.entries.forEach { assertFalse(board().isOpen(it, GameTier.Master)) }
  }

  @Test
  fun `two stars on the tier below open the next, on that lock only`() {
    val kept = board((LockModel.Trainer to GameTier.Apprentice) to GameRecord(stars = 2))
    assertTrue(kept.isOpen(LockModel.Trainer, GameTier.Journeyman))
    assertFalse(kept.isOpen(LockModel.Trainer, GameTier.Master))
    assertFalse(kept.isOpen(LockModel.Laminated, GameTier.Journeyman))
  }

  @Test
  fun `one star is not enough`() {
    val kept = board((LockModel.Trainer to GameTier.Apprentice) to GameRecord(hookMillis = 50_000L, stars = 1))
    assertFalse(kept.isOpen(LockModel.Trainer, GameTier.Journeyman))
  }

  @Test
  fun `master opens on two journeyman stars`() {
    val kept = board(
      (LockModel.Alloy5 to GameTier.Apprentice) to GameRecord(stars = 3),
      (LockModel.Alloy5 to GameTier.Journeyman) to GameRecord(stars = 2),
    )
    assertTrue(kept.isOpen(LockModel.Alloy5, GameTier.Master))
  }

  @Test
  fun `a tier played before stars were kept stays open`() {
    val kept = board(
      (LockModel.Trainer to GameTier.Journeyman) to GameRecord(hookMillis = 70_000L),
      (LockModel.Laminated to GameTier.Master) to GameRecord(rakeMillis = 20_000L),
    )
    assertTrue(kept.isOpen(LockModel.Trainer, GameTier.Journeyman))
    assertTrue(kept.isOpen(LockModel.Laminated, GameTier.Master))
    assertFalse(kept.isOpen(LockModel.Laminated, GameTier.Journeyman))
  }

  @Test
  fun `tiers climb in order`() {
    assertNull(GameTier.Apprentice.below)
    assertEquals(GameTier.Journeyman, GameTier.Apprentice.above)
    assertEquals(GameTier.Master, GameTier.Journeyman.above)
    assertNull(GameTier.Master.above)
  }
}
