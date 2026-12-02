package com.lockpicking.bench.ui.components

import com.lockpicking.bench.R
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel

/** The studio-lit 3D render of each lock model. */
val LockModel.thumbnail: Int
  get() = when (this) {
    LockModel.Laminated -> R.drawable.thumb_lock_laminated
    LockModel.Trainer -> R.drawable.thumb_lock_trainer
    LockModel.Brass -> R.drawable.thumb_lock_brass
    LockModel.Alloy5 -> R.drawable.thumb_lock_alloy5
  }

/** The name a lock goes by on its button and in the HUD. */
val LockModel.label: Int
  get() = when (this) {
    LockModel.Laminated -> R.string.lock_laminated
    LockModel.Trainer -> R.string.lock_trainer
    LockModel.Brass -> R.string.lock_brass
    LockModel.Alloy5 -> R.string.lock_alloy5
  }

/** The stamped metallic crest for each blind-picking tier. */
val GameTier.crest: Int
  get() = when (this) {
    GameTier.Apprentice -> R.drawable.ic_tier_apprentice
    GameTier.Journeyman -> R.drawable.ic_tier_journeyman
    GameTier.Master -> R.drawable.ic_tier_master
  }

/** The name a tier goes by on its button and in the HUD. */
val GameTier.label: Int
  get() = when (this) {
    GameTier.Apprentice -> R.string.tier_apprentice
    GameTier.Journeyman -> R.string.tier_journeyman
    GameTier.Master -> R.string.tier_master
  }
