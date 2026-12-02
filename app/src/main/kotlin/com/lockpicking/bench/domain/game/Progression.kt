package com.lockpicking.bench.domain.game

import com.lockpicking.bench.domain.model.LockModel

/**
 * How the tiers open, one lock at a time: Apprentice is always open, and each tier above opens
 * once the tier below it on the same lock has earned [UNLOCK_STARS].
 */
object Progression {
  /** Stars on a tier that open the next one up on the same lock: opened with at most two mistakes. */
  const val UNLOCK_STARS = 2

  /**
   * Whether [tier] on [lock] can be played. [stars] is the most a round has earned there;
   * [played] is whether anything at all is kept there.
   *
   * A tier with anything kept stays open whatever the tier below holds: times were kept before
   * stars were, so an older save can have played a tier without the stars that open it now.
   */
  fun isOpen(
    lock: LockModel,
    tier: GameTier,
    stars: (LockModel, GameTier) -> Int,
    played: (LockModel, GameTier) -> Boolean,
  ): Boolean {
    val below = tier.below ?: return true
    return stars(lock, below) >= UNLOCK_STARS || played(lock, tier)
  }
}

/** The tier under this one, or null for the first. */
val GameTier.below: GameTier? get() = GameTier.entries.getOrNull(ordinal - 1)

/** The tier this one opens, or null for the last. */
val GameTier.above: GameTier? get() = GameTier.entries.getOrNull(ordinal + 1)
