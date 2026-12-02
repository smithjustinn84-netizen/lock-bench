package com.lockpicking.bench.domain.model

/**
 * The padlocks on the bench, ordered from easiest to hardest. Each is a 3D model of its own,
 * and brings its own pins: how many stacks, how far each lifts, and which drivers are spools,
 * mushrooms or serrated all come from the model.
 *
 * @property id the lock's name in the model script (`tools/build_padlock.py`) and in saved records.
 * @property parFactor how a blind tier's par time stretches for this lock.
 */
enum class LockModel(val id: String, val parFactor: Float) {
  /** Laminated steel plates with four plain pins. The easiest lock to learn on. */
  Laminated("laminated", parFactor = 0.75f),

  /** The anodized training block: four pins, two of them spools. */
  Trainer("trainer", parFactor = 1f),

  /** Solid brass block: four pins, two of them mushrooms. */
  Brass("brass", parFactor = 1.25f),

  /** Solid red anodized aluminium block: five pins, all serrated or spooled. */
  Alloy5("alloy5", parFactor = 1.75f),
}
