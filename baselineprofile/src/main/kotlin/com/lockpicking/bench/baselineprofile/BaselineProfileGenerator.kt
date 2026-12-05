package com.lockpicking.bench.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Enough for the journeys here: the rule's own cap of 15 rounds can take ten minutes a journey.
private const val MAX_ITERATIONS = 5

/**
 * Records the code the journeys run into the app's baseline profile.
 *
 * `./gradlew :app:generateBaselineProfile` runs this on a connected device (API 33+, or
 * a rooted one such as a userdebug emulator) and writes the result to
 * `app/src/main/generated/baselineProfiles/`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
  @get:Rule
  val rule = BaselineProfileRule()

  @Test
  fun coldStart() = rule.collect(packageName = TARGET_PACKAGE, maxIterations = MAX_ITERATIONS, includeInStartupProfile = true) {
    pressHome()
    startActivityAndWait()
    waitForBench()
    keepAChoice()
  }

  @Test
  fun picking() = rule.collect(packageName = TARGET_PACKAGE, maxIterations = MAX_ITERATIONS) {
    pressHome()
    startActivityAndWait()
    waitForBench()
    pickTheLock()
    keepAChoice()
  }

  @Test
  fun game() = rule.collect(packageName = TARGET_PACKAGE, maxIterations = MAX_ITERATIONS) {
    pressHome()
    startActivityAndWait()
    waitForGame()
    pickTheLock()
    keepAChoice()
  }
}
