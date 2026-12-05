package com.lockpicking.bench.ui.bench

import com.lockpicking.bench.data.BenchPrefs
import com.lockpicking.bench.data.DailyRecord
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.data.LockAssetRepository
import com.lockpicking.bench.data.SavedBench
import com.lockpicking.bench.data.glb.GlbInfo
import com.lockpicking.bench.domain.bench.Keyway
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.domain.game.GameClock
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.lesson.LessonSnag
import com.lockpicking.bench.domain.lesson.LessonStep
import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.lock.LockMechanics
import com.lockpicking.bench.domain.lock.PinState
import com.lockpicking.bench.domain.lock.TorqueBand
import com.lockpicking.bench.domain.model.LockGeometry
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.domain.motion.FrameClock
import com.lockpicking.bench.testing.alloy5Geometry
import com.lockpicking.bench.testing.laminatedGeometry
import com.lockpicking.bench.testing.testGeometry
import com.lockpicking.bench.testing.trainerGeometry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LockBenchViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val modelInfo = GlbInfo(triangles = 1200, primitives = 18, nodes = 20, trianglesByNode = emptyMap(), baseColors = emptyMap())

  private class FakeRepository(private val result: () -> GlbInfo) : LockAssetRepository {
    val asked = mutableListOf<LockModel>()

    override suspend fun loadModelInfo(lock: LockModel): GlbInfo {
      asked += lock
      return result()
    }
  }

  @Before
  fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() = Dispatchers.resetMain()

  private class FakeRecords : GameRecords {
    val best = mutableMapOf<Pair<LockModel, GameTier>, Long>()
    val rakeBest = mutableMapOf<Pair<LockModel, GameTier>, Long>()
    val stars = mutableMapOf<Pair<LockModel, GameTier>, Int>()
    private fun times(tool: PickTool) = if (tool == PickTool.Rake) rakeBest else best
    override suspend fun bestMillis(lock: LockModel, tier: GameTier, tool: PickTool): Long? = times(tool)[lock to tier]
    override suspend fun saveBest(lock: LockModel, tier: GameTier, millis: Long, tool: PickTool) {
      times(tool)[lock to tier] = millis
    }
    override suspend fun saveStars(lock: LockModel, tier: GameTier, stars: Int) {
      this.stars[lock to tier] = maxOf(stars, this.stars[lock to tier] ?: 0)
    }
    override suspend fun board(): Map<Pair<LockModel, GameTier>, GameRecord> = LockModel.entries
      .flatMap { lock -> GameTier.entries.map { lock to it } }
      .associateWith { GameRecord(best[it], rakeBest[it], stars[it] ?: 0) }

    val dailies = mutableMapOf<Long, DailyRecord>()
    override suspend fun daily(day: Long): DailyRecord? = dailies[day]
    override suspend fun claimDaily(day: Long): Boolean {
      if (day in dailies) return false
      dailies[day] = DailyRecord.unopened(day)
      return true
    }
    override suspend fun completeDaily(record: DailyRecord) {
      if (dailies[record.day]?.opened != true) dailies[record.day] = record
    }
    override suspend fun dailyHistory(): List<DailyRecord> = dailies.values.sortedByDescending { it.day }
  }

  private val records = FakeRecords()

  private class FakePrefs : BenchPrefs {
    var lock: LockModel? = null
    var preset: CameraPreset? = null
    var hints: Boolean? = null
    var swapHands: Boolean? = null
    var ghost: Boolean? = null
    var lessonDone = false

    override suspend fun load(): SavedBench {
      val defaults = SavedBench()
      return SavedBench(
        lock ?: defaults.lock,
        preset ?: defaults.preset,
        hints ?: defaults.hints,
        swapHands ?: defaults.swapHands,
        ghost ?: defaults.ghost,
        lessonDone,
      )
    }
    override suspend fun saveLock(lock: LockModel) {
      this.lock = lock
    }
    override suspend fun savePreset(preset: CameraPreset) {
      this.preset = preset
    }
    override suspend fun saveHints(hints: Boolean) {
      this.hints = hints
    }
    override suspend fun saveSwapHands(swapHands: Boolean) {
      this.swapHands = swapHands
    }
    override suspend fun saveGhost(ghost: Boolean) {
      this.ghost = ghost
    }
    override suspend fun saveLessonDone() {
      lessonDone = true
    }
  }

  private val prefs = FakePrefs()

  /** The round's clock runs on the test scheduler's virtual time. */
  private val clock = GameClock { dispatcher.scheduler.currentTime }

  private var repository = FakeRepository { modelInfo }

  /**
   * A view model that has read back its saved lock, as it has by the time the splash screen
   * lifts. Pass [restore] false to look at it before that read has run.
   */
  private fun viewModel(restore: Boolean = true, result: () -> GlbInfo = { modelInfo }): LockBenchViewModel {
    repository = FakeRepository(result)
    return LockBenchViewModel(repository, records, clock, prefs).also { if (restore) dispatcher.scheduler.runCurrent() }
  }

  /** A 60 fps display on the test scheduler's virtual clock. */
  private fun TestScope.frameClock() = FrameClock {
    delay(FRAME_MILLIS)
    testScheduler.currentTime * 1_000_000L
  }

  /** Binds the model and starts the frame loop, as the scene does. Cancel the job to tear the scene down. */
  private fun TestScope.startScene(vm: LockBenchViewModel): Job {
    vm.onModelBound(testGeometry)
    return backgroundScope.launch { vm.runFrameLoop(frameClock()) { _, _ -> } }
  }

  /** The thumb puts the pick under [pin] and lifts it to [fraction] of that pin's travel, on whatever lock is bound. */
  private fun LockBenchViewModel.dragPin(pin: Int, fraction: Float) {
    val geometry = uiState.value.geometry ?: testGeometry
    val maxLift = geometry.pinSpecs[pin].liftToShear + LockMechanics.MAX_OVERTRAVEL
    val range = geometry.pinSpecs.maxOf { it.liftToShear } + LockMechanics.MAX_OVERTRAVEL
    onPickMoved(Keyway(geometry).depthOf(pin), fraction * maxLift / range)
  }

  private fun TestScope.bound(vm: LockBenchViewModel): LockBenchViewModel = vm.also { startScene(it) }

  /** Lets the frame loop play out [seconds] of virtual time. */
  private fun TestScope.play(seconds: Float = 2f) = advanceTimeBy((seconds * 1000).toLong())

  /** Pulls the wrench lightly and taps whichever pin is binding until the lock opens. */
  private fun TestScope.pickOpen(vm: LockBenchViewModel) {
    vm.onWrenchPulled(EASED)
    play(0.5f)
    repeat(2 * testGeometry.pinCount) {
      if (vm.uiState.value.opened) return@repeat
      vm.onPinTapped(vm.uiState.value.bindingPin)
      play()
    }
  }

  /**
   * Picks the lock open by hand, the way a player has to when blind: light tension, then the
   * binding pin raised a little at a time until it sets.
   */
  private fun TestScope.pickOpenByHand(vm: LockBenchViewModel) {
    vm.onWrenchPulled(EASED)
    play(0.5f)
    repeat(4 * testGeometry.pinCount) {
      val state = vm.uiState.value
      if (state.opened) return
      val pin = state.bindingPin
      if (pin < 0) return@repeat
      vm.dragPin(pin, 0f)
      play(0.2f)
      var fraction = 0f
      while (fraction < 1f && vm.readout!!.state(pin) != PinState.Set && !vm.uiState.value.opened) {
        fraction += 0.02f
        vm.dragPin(pin, fraction)
        play(0.1f)
      }
      vm.onPickRested()
      play(0.3f)
    }
  }

  @Test
  fun `loads the model info off the screen`() = runTest(dispatcher) {
    val vm = viewModel(restore = false)
    assertFalse(vm.uiState.value.restored)
    assertNull(vm.uiState.value.modelInfo)
    advanceUntilIdle()
    assertSame(modelInfo, vm.uiState.value.modelInfo)
  }

  @Test
  fun `a failed load surfaces its message`() = runTest(dispatcher) {
    val vm = viewModel { throw IOException("disk on fire") }
    advanceUntilIdle()
    assertEquals("disk on fire", vm.uiState.value.loadError)
  }

  @Test
  fun `pin input is ignored until the model binds`() = runTest(dispatcher) {
    val vm = viewModel()
    vm.onPickMoved(0.5f, 0.5f)
    vm.onPickTapped(0.5f)
    vm.onWrenchPulled(0.5f)
    assertEquals(-1, vm.uiState.value.selectedPin)
    assertFalse(vm.uiState.value.tension)
    assertNull(vm.readout)
    assertNull(vm.pose)
    assertNull(vm.telemetry())
  }

  @Test
  fun `binding the model publishes its geometry`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    assertEquals(testGeometry, vm.uiState.value.geometry)
  }

  @Test
  fun `controls update the ui state`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onHintsToggled()
    vm.onGhostToggled()
    vm.onExplodedToggled()
    vm.onPresetSelected(CameraPreset.ShearSide)
    vm.onPresetSelected(CameraPreset.ShearSide)
    val state = vm.uiState.value
    assertFalse(state.hints)
    assertTrue(state.ghost)
    assertEquals(1f, state.explode, 0f)
    assertEquals(CameraPreset.ShearSide, state.preset)
    assertEquals(2, state.presetResetKey)
  }

  @Test
  fun `explode is clamped and survives until the model binds`() = runTest(dispatcher) {
    val vm = viewModel()
    vm.onExplodeChanged(3f)
    assertEquals(1f, vm.uiState.value.explode, 0f)
    bound(vm)
    play()
    assertEquals(1f, vm.uiState.value.explode, 0f)
  }

  @Test
  fun `pulling the wrench publishes the band and the live torque`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onWrenchPulled(0.5f)
    play(0.5f)
    assertEquals(TorqueBand.Firm, vm.uiState.value.band)
    assertTrue(vm.uiState.value.tension)
    assertEquals(0.5f, vm.pose!!.torque, 0f)
    assertEquals(0.5f, vm.telemetry()!!.torque, 0f)

    vm.onWrenchReleased()
    play(0.5f)
    assertEquals(TorqueBand.Slack, vm.uiState.value.band)
    assertEquals(0f, vm.pose!!.torque, 0f)
  }

  @Test
  fun `the motion tick advances while the torque changes`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    play(0.5f)
    val before = vm.motionTick.intValue
    vm.onWrenchPulled(0.5f)
    play(0.1f)
    assertTrue(vm.motionTick.intValue > before)
  }

  @Test
  fun `picking the binding pin each time opens the lock and emits its events`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    val events = mutableListOf<LockEvent>()
    val scrapes = mutableListOf<LockEvent>()
    backgroundScope.launch { vm.events.collect { events += it.event } }
    backgroundScope.launch { vm.textures.collect { scrapes += it.event } }
    pickOpen(vm)
    assertTrue(vm.uiState.value.opened)
    assertEquals(4, vm.uiState.value.setPulse)
    assertEquals(3, events.count { it is LockEvent.PinSet })
    assertEquals(2, events.count { it is LockEvent.FalseSet })
    assertEquals(LockEvent.Opened, events.last())
    assertTrue("textures are kept off the event stream", events.none { it is LockEvent.Grit || it is LockEvent.SpringTick })
    assertTrue(scrapes.any { it is LockEvent.Grit })
    assertTrue(scrapes.all { it is LockEvent.Grit || it is LockEvent.SpringTick || it == LockEvent.WardScrape })
  }

  @Test
  fun `events carry the torque they happened under`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    val sets = mutableListOf<Float>()
    backgroundScope.launch { vm.events.collect { if (it.event is LockEvent.PinSet) sets += it.torque } }
    vm.onWrenchPulled(0.5f)
    play(0.5f)
    vm.onPinTapped(vm.uiState.value.bindingPin)
    play()
    assertEquals(listOf(0.5f), sets)
  }

  @Test
  fun `a blocked spool and a false set reach the ui state`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onWrenchPulled(0.5f)
    play(0.5f)
    repeat(2) {
      vm.onPinTapped(vm.uiState.value.bindingPin)
      play()
    }
    // Pin 2 comes off its flange and the plug drops into the spools.
    vm.dragPin(1, 0f)
    play(0.5f)
    vm.dragPin(1, 0.15f)
    play(0.5f)
    vm.onPickRested()
    play(0.5f)
    assertEquals(2, vm.uiState.value.falseSetPin)
    assertEquals(BenchStatus.FalseSet(pinNumber = 3), vm.uiState.value.status())

    vm.dragPin(2, 0f)
    play(0.5f)
    vm.dragPin(2, 0.5f)
    play(0.5f)
    assertEquals(2, vm.uiState.value.blockedPin)
    assertEquals(BenchStatus.EaseOff(pinNumber = 3), vm.uiState.value.status())
  }

  @Test
  fun `dragging a pin reports its lift in telemetry`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.dragPin(1, 0f)
    play(0.5f)
    vm.dragPin(1, 0.2f)
    play(0.1f)
    val telemetry = vm.telemetry()!!
    assertEquals("KeyPin_2", telemetry.selectedPinNode)
    assertTrue(telemetry.selectedLiftMm > 0f)
    assertEquals(1, vm.uiState.value.selectedPin)
  }

  @Test
  fun `the motion tick advances while a pin moves`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.dragPin(0, 0f)
    play(0.5f)
    val before = vm.motionTick.intValue
    vm.dragPin(0, 0.3f)
    play(0.1f)
    assertTrue(vm.motionTick.intValue > before)
  }

  @Test
  fun `a rebind after rotation keeps the lock as it was`() = runTest(dispatcher) {
    val vm = viewModel()
    val firstScene = startScene(vm)
    vm.onWrenchPulled(0.5f)
    play(0.5f)
    val first = vm.uiState.value.bindingPin
    vm.onPinTapped(first)
    play()
    assertEquals(1, vm.uiState.value.setCount)

    // The scene is torn down and rebuilt: a new rig reports the same geometry and restarts the loop.
    firstScene.cancel()
    startScene(vm)
    play()
    assertEquals(1, vm.uiState.value.setCount)
    assertTrue(vm.uiState.value.tension)
    assertEquals(PinState.Set, vm.readout!!.state(first))
  }

  @Test
  fun `reset relocks an open lock`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    pickOpen(vm)
    assertTrue(vm.uiState.value.opened)
    vm.onReset()
    play(5f)
    val state = vm.uiState.value
    assertFalse(state.opened)
    assertFalse(state.tension)
    assertEquals(0, state.setCount)
  }

  @Test
  fun `a game shows none of the sandbox's aids and ignores its controls`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGhostToggled()
    vm.onExplodedToggled()
    vm.onGameStarted(LockModel.Trainer, GameTier.Journeyman)
    val state = vm.uiState.value
    assertTrue(state.blind)
    assertEquals(CameraPreset.Blind, state.camera)
    // The lock is whole and solid, whatever the sandbox was showing.
    play()
    assertEquals(1f, vm.pose!!.bodyAlpha, 0.01f)
    assertEquals(0f, vm.pose!!.explode, 0.01f)

    // None of the sandbox's controls reach a game.
    vm.onHintsToggled()
    vm.onGhostToggled()
    vm.onExplodeChanged(0f)
    vm.onPresetSelected(CameraPreset.Isometric)
    vm.onWrenchPulled(0.5f)
    play(0.5f)
    // No pin is named, and there is no tapping one up to the shear line.
    assertEquals(-1, vm.uiState.value.display().bindingPin)
    vm.onPinTapped(vm.uiState.value.bindingPin)
    vm.onPickTapped(0.5f)
    play()
    assertEquals(CameraPreset.Blind, vm.uiState.value.camera)
    assertEquals(1f, vm.pose!!.bodyAlpha, 0.01f)
    assertEquals(0, vm.uiState.value.setCount)
  }

  @Test
  fun `the sandbox comes back from a game exactly as it was left`() = runTest(dispatcher) {
    prefs.preset = CameraPreset.KeywayFront
    val vm = bound(viewModel())
    vm.onHintsToggled()
    vm.onGhostToggled()
    vm.onExplodedToggled()
    advanceUntilIdle()

    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    pickOpenByHand(vm)
    // After the round, too, the sandbox's controls are out of reach.
    vm.onHintsToggled()
    vm.onGhostToggled()
    vm.onPresetSelected(CameraPreset.Isometric)
    vm.onGameQuit()
    advanceUntilIdle()

    val state = vm.uiState.value
    assertNull(state.game)
    assertFalse(state.hints)
    assertTrue(state.ghost)
    assertEquals(1f, state.explode, 0f)
    assertEquals(CameraPreset.KeywayFront, state.camera)
    play()
    assertTrue(vm.pose!!.bodyAlpha < 1f)
    assertEquals(1f, vm.pose!!.explode, 0.01f)
    assertEquals(CameraPreset.KeywayFront, prefs.preset)
    assertEquals(false, prefs.hints)
    assertEquals(true, prefs.ghost)
  }

  @Test
  fun `a game started before the lock is on the bench deals when it arrives`() = runTest(dispatcher) {
    val vm = viewModel()
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    assertNotNull(vm.uiState.value.game)
    assertNull(vm.readout)

    bound(vm)
    assertTrue(vm.uiState.value.blind)
    vm.onWrenchPulled(0.3f)
    play(1f)
    assertTrue(vm.gameElapsedMillis() > 0L)
  }

  @Test
  fun `a game on another lock puts that lock on the bench first`() = runTest(dispatcher) {
    records.best[LockModel.Alloy5 to GameTier.Master] = 7_000L
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Alloy5, GameTier.Master)
    var state = vm.uiState.value
    assertEquals(LockModel.Alloy5, state.lock)
    assertEquals(GameTier.Master, state.game!!.tier)
    // The trainer is gone and the new lock has not arrived: nothing to pick yet.
    assertNull(vm.readout)

    advanceUntilIdle()
    vm.onModelBound(alloy5Geometry)
    advanceUntilIdle()
    state = vm.uiState.value
    assertEquals(5, state.pinCount)
    assertEquals(7_000L, state.game!!.bestMillis)
    assertNull("a game's lock is not the sandbox's", prefs.lock)
  }

  @Test
  fun `the sandbox gets its own lock back after a game on another`() = runTest(dispatcher) {
    prefs.lock = LockModel.Laminated
    val vm = viewModel()
    val scene = startScene(vm)
    vm.onDailyStarted(DailyLock(day = 20_000L, lock = LockModel.Alloy5, tier = GameTier.Master))
    assertEquals(LockModel.Alloy5, vm.uiState.value.lock)
    scene.cancel()
    vm.onModelBound(alloy5Geometry)
    vm.onGameQuit()
    advanceUntilIdle()

    assertEquals(LockModel.Laminated, vm.uiState.value.lock)
    assertNull(vm.uiState.value.game)
    assertNull("nothing to pick until it is back", vm.readout)
    assertEquals(LockModel.Laminated, prefs.lock)

    // And picks like the sandbox's: no game deals it when it arrives.
    startScene(vm)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    assertEquals(0, vm.uiState.value.bindingPin)
    assertEquals(0L, vm.gameElapsedMillis())
  }

  @Test
  fun `a second game started before the first is quit still gives the sandbox's lock back`() = runTest(dispatcher) {
    prefs.lock = LockModel.Laminated
    val vm = viewModel()
    vm.onGameStarted(LockModel.Alloy5, GameTier.Apprentice)
    vm.onGameStarted(LockModel.Brass, GameTier.Apprentice)
    vm.onGameQuit()
    assertEquals(LockModel.Laminated, vm.uiState.value.lock)
  }

  @Test
  fun `the daily lock is dealt once it is on the bench, and again after it opens`() = runTest(dispatcher) {
    val daily = DailyLock(day = 20_000L, lock = LockModel.Laminated, tier = GameTier.Apprentice)
    val vm = viewModel()
    val trainerScene = startScene(vm)
    vm.onDailyStarted(daily)
    assertEquals(LockModel.Laminated, vm.uiState.value.lock)
    trainerScene.cancel()
    advanceUntilIdle()
    startScene(vm)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    val first = vm.uiState.value.bindingPin
    vm.onWrenchReleased()
    play()
    pickOpenByHand(vm)
    assertTrue(vm.uiState.value.opened)
    play()
    assertEquals(true, vm.uiState.value.game!!.dailyCounted)

    vm.onNextLock()
    assertEquals(daily, vm.uiState.value.game!!.daily)
    play()
    vm.onWrenchPulled(EASED)
    play(0.5f)
    assertEquals(first, vm.uiState.value.bindingPin)
  }

  @Test
  fun `the clock starts on the first pull and stops while paused`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    play(1f)
    assertEquals(0L, vm.gameElapsedMillis())
    vm.onWrenchPulled(0.3f)
    play(1f)
    val running = vm.gameElapsedMillis()
    assertTrue(running in 900L..1100L)
    vm.onPaused()
    play(5f)
    assertEquals(running, vm.gameElapsedMillis())
    vm.onResumed()
    play(1f)
    assertTrue(vm.gameElapsedMillis() > running)
  }

  @Test
  fun `opening a blind lock scores the round, reveals the pins and keeps the best time`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    pickOpenByHand(vm)
    val state = vm.uiState.value
    assertTrue(state.opened)
    val result = state.game?.result
    assertNotNull(result)
    result!!
    assertFalse("the reveal shows the pins", state.blind)
    assertEquals(CameraPreset.ShearSide, state.camera)
    assertTrue(result.newBest)
    assertEquals(result.timeMillis, records.best[LockModel.Trainer to GameTier.Apprentice])
    assertEquals(result.stars, records.stars[LockModel.Trainer to GameTier.Apprentice])
    assertTrue(result.stars in 1..3)

    // The clock is stopped once the shackle releases.
    play(3f)
    assertEquals(result.timeMillis, vm.gameElapsedMillis())
  }

  @Test
  fun `tapping the shackle of an open lock relocks it`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    assertFalse("a closed lock ignores the tap", vm.onShackleTapped())
    pickOpen(vm)
    assertTrue(vm.onShackleTapped())
    play(5f)
    assertFalse(vm.uiState.value.opened)
    assertEquals(0, vm.uiState.value.setCount)
  }

  @Test
  fun `tapping the shackle after a blind round deals the next lock`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    pickOpenByHand(vm)
    assertTrue(vm.uiState.value.opened)
    assertTrue(vm.onShackleTapped())
    play(5f)
    val state = vm.uiState.value
    assertFalse(state.opened)
    assertTrue(state.blind)
    assertEquals(2, state.game!!.lockNumber)
    assertEquals(CameraPreset.Blind, state.camera)
    assertNull(state.game!!.result)
  }

  @Test
  fun `giving up goes back to the sandbox and its usual lock`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Master)
    vm.onGameQuit()
    play()
    val state = vm.uiState.value
    assertNull(state.game)
    assertTrue(state.hints)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    // The usual lock: pin 3 is first in its order, but a spool at rest has its flange clear of
    // the shear line, so pin 1 is the one that binds.
    assertEquals(0, vm.uiState.value.bindingPin)
  }

  // ── Locks ───────────────────────────────────────────────────────────────────────────────────

  @Test
  fun `choosing another lock empties the bench until its model binds`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    advanceUntilIdle()
    vm.onWrenchPulled(EASED)
    play(0.5f)
    assertTrue(vm.uiState.value.tension)

    vm.onLockSelected(LockModel.Alloy5)
    var state = vm.uiState.value
    assertEquals(LockModel.Alloy5, state.lock)
    // Nothing of the old lock is left to draw or to pick.
    assertNull(state.modelInfo)
    assertNull(state.geometry)
    assertNull(vm.readout)
    assertFalse(state.tension)

    advanceUntilIdle()
    assertEquals(listOf(LockModel.Trainer, LockModel.Alloy5), repository.asked)
    assertSame(modelInfo, vm.uiState.value.modelInfo)

    vm.onModelBound(alloy5Geometry)
    state = vm.uiState.value
    assertEquals(5, state.pinCount)
    assertEquals(5, vm.readout!!.pinCount)
  }

  @Test
  fun `the chosen lock is remembered for the next launch`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onLockSelected(LockModel.Laminated)
    advanceUntilIdle()
    assertEquals(LockModel.Laminated, prefs.lock)

    // Nothing is loaded until the saved lock is read back: the trainer never shows first.
    val next = viewModel(restore = false)
    assertTrue(repository.asked.isEmpty())
    advanceUntilIdle()
    assertTrue(next.uiState.value.restored)
    assertEquals(LockModel.Laminated, next.uiState.value.lock)
    assertEquals(listOf(LockModel.Laminated), repository.asked)
  }

  @Test
  fun `the camera and hints chosen on the bench are remembered for the next launch`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onPresetSelected(CameraPreset.Isometric)
    vm.onHintsToggled()
    advanceUntilIdle()
    assertEquals(CameraPreset.Isometric, prefs.preset)
    assertEquals(false, prefs.hints)

    val next = viewModel()
    assertEquals(CameraPreset.Isometric, next.uiState.value.preset)
    assertFalse(next.uiState.value.hints)
  }

  @Test
  fun `swapped hands and the ghost are remembered for the next launch`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onHandsSwapped()
    vm.onGhostToggled()
    advanceUntilIdle()
    assertEquals(true, prefs.swapHands)
    assertEquals(true, prefs.ghost)

    val next = bound(viewModel())
    assertTrue(next.uiState.value.swapHands)
    assertTrue(next.uiState.value.ghost)
  }

  @Test
  fun `a lock cannot be chosen before the saved one is read back`() = runTest(dispatcher) {
    prefs.lock = LockModel.Alloy5
    val vm = viewModel(restore = false)
    vm.onLockSelected(LockModel.Laminated)
    advanceUntilIdle()
    assertEquals(LockModel.Alloy5, vm.uiState.value.lock)
  }

  @Test
  fun `a blind round shows the best time kept from before`() = runTest(dispatcher) {
    records.best[LockModel.Trainer to GameTier.Apprentice] = 42_000L
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    advanceTimeBy(1)
    assertEquals(42_000L, vm.uiState.value.game!!.bestMillis)
  }

  @Test
  fun `a blind round that is refused a lock change leaves the saved lock alone`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    vm.onLockSelected(LockModel.Laminated)
    advanceUntilIdle()
    assertNull(prefs.lock)
  }

  @Test
  fun `the bench settings survive a change of lock`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onHintsToggled()
    vm.onHandsSwapped()
    vm.onGhostToggled()
    vm.onLockSelected(LockModel.Laminated)
    val state = vm.uiState.value
    assertFalse(state.hints)
    assertTrue(state.swapHands)
    assertTrue(state.ghost)
  }

  @Test
  fun `a blind lock cannot be swapped for another while it is being picked`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    vm.onLockSelected(LockModel.Laminated)
    assertEquals(LockModel.Trainer, vm.uiState.value.lock)
    assertNotNull(vm.uiState.value.game)
  }

  @Test
  fun `the lock cannot be swapped once a round is over either`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    pickOpenByHand(vm)
    assertNotNull(vm.uiState.value.game!!.result)
    vm.onLockSelected(LockModel.Laminated)
    assertEquals(LockModel.Trainer, vm.uiState.value.lock)
    assertNotNull(vm.uiState.value.game)
  }

  @Test
  fun `each lock keeps its own best times and stretches the par`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onLockSelected(LockModel.Alloy5)
    vm.onModelBound(alloy5Geometry)
    backgroundScope.launch { vm.runFrameLoop(frameClock()) { _, _ -> } }
    records.best[LockModel.Trainer to GameTier.Apprentice] = 1_000L
    vm.onGameStarted(LockModel.Alloy5, GameTier.Apprentice)
    advanceUntilIdle()
    // The trainer's record is not this lock's.
    assertNull(vm.uiState.value.game!!.bestMillis)
  }

  // ── The rake ────────────────────────────────────────────────────────────────────────────────

  /** Scrubs the pick pad back and forth for [seconds], two strokes a second, with a wandering lift. */
  private fun TestScope.scrub(vm: LockBenchViewModel, seconds: Float) {
    val frames = (seconds * 1000 / FRAME_MILLIS).toInt()
    for (frame in 0 until frames) {
      val t = frame * FRAME_MILLIS / 1000f
      val stroke = (t * 2f) % 1f
      val wander = (t * 0.7f) % 1f
      val across = if (stroke < 0.5f) stroke * 2f else 2f - stroke * 2f
      val height = 0.4f + 0.4f * (if (wander < 0.5f) wander * 2f else 2f - wander * 2f)
      vm.onPickMoved(across, height)
      advanceTimeBy(FRAME_MILLIS)
      if (vm.uiState.value.opened) return
    }
  }

  private fun TestScope.boundTo(vm: LockBenchViewModel, geometry: LockGeometry): LockBenchViewModel {
    advanceUntilIdle()
    vm.onModelBound(geometry)
    backgroundScope.launch { vm.runFrameLoop(frameClock()) { _, _ -> } }
    return vm
  }

  @Test
  fun `the rake is offered only for a lock whose model has one`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    // The bare test geometry has no rake in it.
    assertFalse(vm.uiState.value.hasRake)
    vm.onToolSelected(PickTool.Rake)
    assertEquals(PickTool.Hook, vm.uiState.value.tool)
  }

  @Test
  fun `picking up the rake keeps the wrench and the sets, and so does putting it down`() = runTest(dispatcher) {
    val vm = boundTo(viewModel(), trainerGeometry)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    vm.onPinTapped(vm.uiState.value.bindingPin)
    play()
    assertEquals(1, vm.uiState.value.setCount)

    vm.onToolSelected(PickTool.Rake)
    play(0.3f)
    assertEquals(PickTool.Rake, vm.uiState.value.tool)
    assertEquals(PickTool.Rake, vm.pose!!.tool)
    assertEquals(1, vm.uiState.value.setCount)
    assertTrue(vm.uiState.value.tension)

    vm.onToolSelected(PickTool.Hook)
    play(0.3f)
    assertEquals(PickTool.Hook, vm.pose!!.tool)
    assertEquals(1, vm.uiState.value.setCount)
    assertTrue(vm.uiState.value.tension)
  }

  @Test
  fun `a tap on the pad does nothing with the rake in hand`() = runTest(dispatcher) {
    val vm = boundTo(viewModel(), trainerGeometry)
    vm.onToolSelected(PickTool.Rake)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    vm.onPinTapped(vm.uiState.value.bindingPin)
    play()
    assertEquals(0, vm.uiState.value.setCount)
  }

  @Test
  fun `the rake stays in hand when the lock is changed`() = runTest(dispatcher) {
    val vm = boundTo(viewModel(), trainerGeometry)
    vm.onToolSelected(PickTool.Rake)
    vm.onLockSelected(LockModel.Laminated)
    assertEquals(PickTool.Rake, vm.uiState.value.tool)
    advanceUntilIdle()
    vm.onModelBound(laminatedGeometry)
    assertEquals(PickTool.Rake, vm.pose!!.tool)
  }

  @Test
  fun `raking a blind lock open is a rake time and leaves the hook time alone`() = runTest(dispatcher) {
    records.best[LockModel.Trainer to GameTier.Apprentice] = 9_000L
    val vm = boundTo(viewModel(), laminatedGeometry)
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    advanceUntilIdle()
    assertEquals(9_000L, vm.uiState.value.game!!.bestMillis)
    assertFalse(vm.uiState.value.game!!.raked)

    vm.onToolSelected(PickTool.Rake)
    // Holding the rake is not using it.
    assertFalse(vm.uiState.value.game!!.raked)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    scrub(vm, seconds = 5f)

    val game = vm.uiState.value.game!!
    assertTrue(vm.uiState.value.opened)
    assertTrue(game.raked)
    val result = game.result!!
    assertTrue(result.raked)
    // The first raked round has no raked time to beat, whatever the hook's best is.
    assertNull(result.previousBestMillis)
    assertTrue(result.newBest)
    advanceUntilIdle()
    assertEquals(result.timeMillis, records.rakeBest[LockModel.Trainer to GameTier.Apprentice])
    assertEquals(9_000L, records.best[LockModel.Trainer to GameTier.Apprentice])
  }

  @Test
  fun `a round the rake only started is still a rake round when the hook finishes it`() = runTest(dispatcher) {
    val vm = boundTo(viewModel(), laminatedGeometry)
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    vm.onToolSelected(PickTool.Rake)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    vm.onPickMoved(0.5f, 0.2f)
    play(0.2f)
    vm.onPickRested()
    vm.onToolSelected(PickTool.Hook)
    assertTrue(vm.uiState.value.game!!.raked)
  }

  // ── Lesson ──────────────────────────────────────────────────────────────────────────────────

  /** A view model with the Laminated lock bound and the lesson dealt on it. */
  private fun TestScope.inLesson(): LockBenchViewModel {
    prefs.lock = LockModel.Laminated
    val vm = boundTo(viewModel(), laminatedGeometry)
    vm.onLessonStarted()
    return vm
  }

  @Test
  fun `the lesson borrows the bench and gives the sandbox back as it was`() = runTest(dispatcher) {
    prefs.lock = LockModel.Trainer
    prefs.preset = CameraPreset.KeywayFront
    val vm = boundTo(viewModel(), trainerGeometry)
    vm.onGhostToggled()
    vm.onExplodedToggled()
    vm.onToolSelected(PickTool.Rake)
    advanceUntilIdle()

    vm.onLessonStarted()
    var state = vm.uiState.value
    assertNotNull(state.lesson)
    assertEquals(LockModel.Laminated, state.lock)
    assertEquals(PickTool.Hook, state.tool)
    assertEquals(LessonUiState.CAMERA, state.camera)
    // None of the sandbox's controls reach it.
    vm.onGhostToggled()
    vm.onPresetSelected(CameraPreset.Isometric)
    vm.onLockSelected(LockModel.Brass)
    assertEquals(LockModel.Laminated, vm.uiState.value.lock)

    vm.onModelBound(laminatedGeometry)
    play(0.5f)
    assertEquals(0f, vm.pose!!.explode, 0.01f)
    assertEquals(1f, vm.pose!!.bodyAlpha, 0.01f)

    vm.onLessonQuit()
    advanceUntilIdle()
    state = vm.uiState.value
    assertNull(state.lesson)
    assertEquals(LockModel.Trainer, state.lock)
    assertEquals(PickTool.Rake, state.tool)
    assertTrue(state.ghost)
    assertEquals(1f, state.explode, 0f)
    assertEquals(CameraPreset.KeywayFront, state.camera)
    assertEquals(LockModel.Trainer, prefs.lock)
    assertEquals(true, prefs.ghost)
  }

  @Test
  fun `the lesson is hook only, with no taps to lift a pin`() = runTest(dispatcher) {
    val vm = inLesson()
    vm.onToolSelected(PickTool.Rake)
    assertEquals(PickTool.Hook, vm.uiState.value.tool)

    vm.onWrenchPulled(EASED)
    play(0.5f)
    vm.onPinTapped(vm.uiState.value.bindingPin)
    play()
    assertEquals(0, vm.uiState.value.setCount)
  }

  @Test
  fun `the lesson follows the lock and is kept as done once it opens`() = runTest(dispatcher) {
    val vm = inLesson()
    assertEquals(LessonStep.Tension, vm.uiState.value.lesson!!.step)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    assertEquals(LessonStep.Probe, vm.uiState.value.lesson!!.step)

    pickOpenByHand(vm)
    advanceUntilIdle()
    val state = vm.uiState.value
    assertTrue(state.opened)
    assertTrue(state.lesson!!.finished)
    assertTrue(state.lessonDone)
    assertTrue(prefs.lessonDone)
    // An open lesson stays open until it is left: the shackle does not relock it.
    assertFalse(vm.onShackleTapped())
  }

  @Test
  fun `the lesson keeps no game records`() = runTest(dispatcher) {
    val vm = inLesson()
    pickOpenByHand(vm)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.opened)
    assertTrue(records.best.isEmpty())
    assertTrue(records.stars.isEmpty())
    assertEquals(0L, vm.gameElapsedMillis())
  }

  @Test
  fun `the binding pin is marked only once the lesson has had it found by feel`() = runTest(dispatcher) {
    val vm = inLesson()
    vm.onWrenchPulled(EASED)
    play(0.5f)
    val binding = vm.uiState.value.bindingPin
    assertTrue(binding >= 0)
    assertEquals(-1, vm.uiState.value.display().bindingPin)

    for (pin in 0 until laminatedGeometry.pinCount) {
      vm.dragPin(pin, 0f)
      play(0.2f)
    }
    for (pin in 0 until laminatedGeometry.pinCount) {
      if (vm.uiState.value.lesson!!.step == LessonStep.SetPin) break
      vm.dragPin(pin, 0f)
      play(0.2f)
    }
    assertEquals(LessonStep.SetPin, vm.uiState.value.lesson!!.step)
    assertEquals(binding, vm.uiState.value.display().bindingPin)
  }

  @Test
  fun `letting go with a pin set is explained until the wrench is back`() = runTest(dispatcher) {
    val vm = inLesson()
    vm.onWrenchPulled(EASED)
    play(0.5f)
    val pin = vm.uiState.value.bindingPin
    var fraction = 0f
    while (vm.uiState.value.setCount == 0 && fraction < 1f) {
      fraction += 0.02f
      vm.dragPin(pin, fraction)
      play(0.1f)
    }
    vm.onPickRested()
    play(0.3f)
    assertEquals(1, vm.uiState.value.setCount)

    vm.onWrenchReleased()
    play(0.5f)
    assertEquals(LessonSnag.Dropped, vm.uiState.value.lesson!!.snag)
    vm.onWrenchPulled(EASED)
    play(0.5f)
    assertNull(vm.uiState.value.lesson!!.snag)
  }

  @Test
  fun `letting go with nothing set is not a drop`() = runTest(dispatcher) {
    val vm = inLesson()
    vm.onWrenchPulled(EASED)
    play(0.5f)
    vm.dragPin(0, 0f)
    play(0.2f)
    vm.dragPin(0, 0.3f)
    play(0.2f)
    assertEquals(0, vm.uiState.value.setCount)
    vm.onWrenchReleased()
    play(0.5f)
    assertNull(vm.uiState.value.lesson!!.snag)
  }

  @Test
  fun `a step that goes nowhere says more, and the next step starts quiet`() = runTest(dispatcher) {
    val vm = inLesson()
    advanceTimeBy(14_000L)
    assertFalse(vm.uiState.value.lesson!!.stuck)
    advanceTimeBy(2_000L)
    assertTrue(vm.uiState.value.lesson!!.stuck)

    vm.onWrenchPulled(EASED)
    play(0.5f)
    assertEquals(LessonStep.Probe, vm.uiState.value.lesson!!.step)
    assertFalse(vm.uiState.value.lesson!!.stuck)
  }

  @Test
  fun `the wait for a step stops while the app is behind another`() = runTest(dispatcher) {
    val vm = inLesson()
    advanceTimeBy(10_000L)
    vm.onPaused()
    advanceTimeBy(60_000L)
    assertFalse(vm.uiState.value.lesson!!.stuck)
    vm.onResumed()
    advanceTimeBy(16_000L)
    assertTrue(vm.uiState.value.lesson!!.stuck)
  }

  @Test
  fun `leaving the lesson can leave another lock on the sandbox's bench`() = runTest(dispatcher) {
    val vm = inLesson()
    vm.onLessonQuit(nextLock = LockModel.Trainer)
    advanceUntilIdle()
    assertEquals(LockModel.Trainer, vm.uiState.value.lock)
    assertEquals(LockModel.Trainer, prefs.lock)
  }

  @Test
  fun `a lesson cannot start over a game`() = runTest(dispatcher) {
    val vm = bound(viewModel())
    vm.onGameStarted(LockModel.Trainer, GameTier.Apprentice)
    vm.onLessonStarted()
    assertNull(vm.uiState.value.lesson)
    assertNotNull(vm.uiState.value.game)
  }

  @Test
  fun `whether the lesson is done is read back on launch`() = runTest(dispatcher) {
    prefs.lessonDone = true
    assertTrue(viewModel().uiState.value.lessonDone)
  }

  private companion object {
    const val FRAME_MILLIS = 16L

    /** Light enough that a spool turns the plug back without help. */
    const val EASED = 0.15f
  }
}
