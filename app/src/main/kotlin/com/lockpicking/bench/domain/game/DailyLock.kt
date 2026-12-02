package com.lockpicking.bench.domain.game

import com.lockpicking.bench.domain.model.LockModel

/**
 * The lock of one day: the same lock, tier and binding order for everyone who picks it that day.
 *
 * Everything comes from [day], days since 1970-01-01, by arithmetic kept here. Kotlin's seeded
 * random may change its sequence between versions, and so would the lock of the day.
 */
data class DailyLock(val day: Long, val lock: LockModel, val tier: GameTier) {
  /** The order its [pinCount] pins bind in, from the tightest. */
  fun bindingOrder(pinCount: Int): List<Int> {
    val order = (0 until pinCount).toMutableList()
    for (i in pinCount - 1 downTo 1) {
      val j = pick(ORDER_DRAW + i, i + 1)
      order[i] = order[j].also { order[j] = order[i] }
    }
    return order
  }

  private fun pick(draw: Int, bound: Int): Int = pick(day, draw, bound)

  companion object {
    // Spelled out, not the enums' own lists: a lock added to the bench must not change a day already played.
    private val Locks = listOf(LockModel.Laminated, LockModel.Trainer, LockModel.Brass, LockModel.Alloy5)
    private val Tiers = listOf(GameTier.Apprentice, GameTier.Journeyman, GameTier.Master)

    private const val LOCK_DRAW = 0
    private const val TIER_DRAW = 1
    private const val ORDER_DRAW = 2
    private const val DRAWS_PER_DAY = 64

    // SplitMix64.
    private const val GOLDEN_GAMMA = -0x61c8864680b583ebL
    private const val MIX_1 = -0x40a7b892e31b1a47L
    private const val MIX_2 = -0x6b2fb644ecceee15L
    private const val SHIFT_1 = 30
    private const val SHIFT_2 = 27
    private const val SHIFT_3 = 31

    fun of(day: Long): DailyLock =
      DailyLock(day, Locks[pick(day, LOCK_DRAW, Locks.size)], Tiers[pick(day, TIER_DRAW, Tiers.size)])

    /** The [draw]th number of [day], below [bound]. */
    private fun pick(day: Long, draw: Int, bound: Int): Int {
      var z = (day * DRAWS_PER_DAY + draw) * GOLDEN_GAMMA
      z = (z xor (z ushr SHIFT_1)) * MIX_1
      z = (z xor (z ushr SHIFT_2)) * MIX_2
      z = z xor (z ushr SHIFT_3)
      return Math.floorMod(z, bound.toLong()).toInt()
    }
  }
}
