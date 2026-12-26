package com.lockpicking.bench.ui.bench.scene

import com.lockpicking.bench.ui.bench.CameraPreset
import io.github.sceneview.math.Position

/**
 * Eye position in model units. Selecting a preset glides the camera here. Close in: the lock
 * has only the strip between the two thumb zones of a landscape screen to itself.
 */
internal val CameraPreset.eye: Position
  get() = when (this) {
    CameraPreset.Isometric -> Position(1.06f, 0.59f, 0.69f)
    CameraPreset.KeywayFront -> Position(0f, 0.13f, 1.36f)
    CameraPreset.ShearSide -> Position(1.17f, 0.14f, 0f)
    CameraPreset.Blind -> Position(-0.62f, 0.30f, 1.18f)
  }

/** The point the camera orbits and looks at, in model units. */
internal val CameraPreset.target: Position
  get() = when (this) {
    CameraPreset.Isometric, CameraPreset.KeywayFront, CameraPreset.Blind -> Position(0f, 0.17f, 0f)

    // Higher than the shear line it is named for: the shackle has to clear the status line.
    CameraPreset.ShearSide -> Position(0f, 0.14f, 0f)
  }
