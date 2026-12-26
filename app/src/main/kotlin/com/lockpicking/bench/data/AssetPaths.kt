package com.lockpicking.bench.data

import com.lockpicking.bench.domain.model.LockModel

/** Paths inside `app/src/main/assets`. */
object AssetPaths {
  const val STUDIO_ENVIRONMENT = "environments/studio.hdr"

  /** The bench top and the workshop behind it: the same for every lock. */
  const val STAGE = "models/stage.glb"

  /** The .glb `tools/build_padlock.py` writes for [lock]. */
  fun model(lock: LockModel): String = when (lock) {
    LockModel.Laminated -> "models/laminated_padlock.glb"
    LockModel.Trainer -> "models/cutaway_padlock.glb"
    LockModel.Brass -> "models/brass_padlock.glb"
    LockModel.Alloy5 -> "models/alloy_5pin_padlock.glb"
  }
}
