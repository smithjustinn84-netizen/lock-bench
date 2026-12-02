package com.lockpicking.bench.testing

import com.lockpicking.bench.domain.bench.RakeProfile
import com.lockpicking.bench.domain.lock.PinSpec
import com.lockpicking.bench.domain.model.LockGeometry

/** A four-pin lock with the model's proportions, for tests that need no 3D scene. */
val testGeometry = LockGeometry(
  pinSpecs = listOf(
    PinSpec(1, liftToShear = 0.032f, springRest = 0.152f),
    PinSpec(2, liftToShear = 0.048f, springRest = 0.168f, spool = true),
    PinSpec(3, liftToShear = 0.022f, springRest = 0.142f, spool = true),
    PinSpec(4, liftToShear = 0.040f, springRest = 0.160f),
  ),
  pinZ = listOf(-0.06f, -0.02f, 0.02f, 0.06f),
  pinNodeNames = listOf("KeyPin_1", "KeyPin_2", "KeyPin_3", "KeyPin_4"),
  pinRestY = 0f,
  shearY = 0.07f,
  chamberTop = 0.25f,
  driverLength = 0.06f,
  openDegrees = -90f,
  shackleTravel = 0.077f,
  pickParkedZ = 0.20f,
  pickParkedY = -0.01f,
)

/** The laminated lock as `laminated_padlock.glb` authors it: four plain stacks. */
val laminatedGeometry = LockGeometry(
  pinSpecs = listOf(
    PinSpec(1, liftToShear = 0.042f, springRest = 0.162f),
    PinSpec(2, liftToShear = 0.030f, springRest = 0.150f),
    PinSpec(3, liftToShear = 0.050f, springRest = 0.170f),
    PinSpec(4, liftToShear = 0.036f, springRest = 0.156f),
  ),
  pinZ = listOf(0.066f, 0.022f, -0.022f, -0.066f),
  pinNodeNames = listOf("KeyPin_1", "KeyPin_2", "KeyPin_3", "KeyPin_4"),
  pinRestY = -0.03f,
  shearY = 0.07f,
  chamberTop = 0.25f,
  driverLength = 0.06f,
  openDegrees = -90f,
  shackleTravel = 0.077f,
  pickParkedZ = 0.165f,
  pickParkedY = -0.036f,
  pickFulcrumZ = 0.135f,
  rake = RakeProfile.Standard,
)

/** The aluminium block as `alloy_5pin_padlock.glb` authors it: five stacks, serrated and spooled turn about. */
val alloy5Geometry = LockGeometry(
  pinSpecs = listOf(
    PinSpec(1, liftToShear = 0.040f, springRest = 0.160f, serrated = true),
    PinSpec(2, liftToShear = 0.026f, springRest = 0.146f, spool = true),
    PinSpec(3, liftToShear = 0.048f, springRest = 0.168f, serrated = true),
    PinSpec(4, liftToShear = 0.032f, springRest = 0.152f, spool = true),
    PinSpec(5, liftToShear = 0.054f, springRest = 0.174f, serrated = true),
  ),
  pinZ = listOf(0.080f, 0.040f, 0f, -0.040f, -0.080f),
  pinNodeNames = listOf("KeyPin_1", "KeyPin_2", "KeyPin_3", "KeyPin_4", "KeyPin_5"),
  pinRestY = -0.03f,
  shearY = 0.07f,
  chamberTop = 0.25f,
  driverLength = 0.06f,
  openDegrees = -90f,
  shackleTravel = 0.077f,
  pickParkedZ = 0.185f,
  pickParkedY = -0.036f,
  pickFulcrumZ = 0.155f,
  rake = RakeProfile.Standard,
)

/** The brass lock as `brass_padlock.glb` authors it: four stacks, two of them mushrooms. */
val brassGeometry = LockGeometry(
  pinSpecs = listOf(
    PinSpec(1, liftToShear = 0.034f, springRest = 0.154f),
    PinSpec(2, liftToShear = 0.046f, springRest = 0.166f, mushroom = true),
    PinSpec(3, liftToShear = 0.028f, springRest = 0.148f),
    PinSpec(4, liftToShear = 0.040f, springRest = 0.160f, mushroom = true),
  ),
  pinZ = listOf(0.066f, 0.022f, -0.022f, -0.066f),
  pinNodeNames = listOf("KeyPin_1", "KeyPin_2", "KeyPin_3", "KeyPin_4"),
  pinRestY = -0.03f,
  shearY = 0.07f,
  chamberTop = 0.25f,
  driverLength = 0.06f,
  openDegrees = -90f,
  shackleTravel = 0.077f,
  pickParkedZ = 0.165f,
  pickParkedY = -0.036f,
  pickFulcrumZ = 0.135f,
  rake = RakeProfile.Standard,
)

/** The trainer as `cutaway_padlock.glb` authors it, where [testGeometry] only has its proportions. */
val trainerGeometry = LockGeometry(
  pinSpecs = listOf(
    PinSpec(1, liftToShear = 0.032f, springRest = 0.152f),
    PinSpec(2, liftToShear = 0.048f, springRest = 0.168f, spool = true),
    PinSpec(3, liftToShear = 0.022f, springRest = 0.142f, spool = true),
    PinSpec(4, liftToShear = 0.040f, springRest = 0.160f),
  ),
  pinZ = listOf(0.066f, 0.022f, -0.022f, -0.066f),
  pinNodeNames = listOf("KeyPin_1", "KeyPin_2", "KeyPin_3", "KeyPin_4"),
  pinRestY = -0.03f,
  shearY = 0.07f,
  chamberTop = 0.25f,
  driverLength = 0.06f,
  openDegrees = -90f,
  shackleTravel = 0.077f,
  pickParkedZ = 0.165f,
  pickParkedY = -0.036f,
  pickFulcrumZ = 0.135f,
  rake = RakeProfile.Standard,
)
