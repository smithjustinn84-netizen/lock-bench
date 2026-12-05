package com.lockpicking.bench.ui.bench

import androidx.compose.runtime.IntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockpicking.bench.data.BenchPrefs
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.data.LockAssetRepository
import com.lockpicking.bench.domain.bench.BenchSimulation
import com.lockpicking.bench.domain.bench.BenchSnapshot
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.domain.game.GameClock
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.lesson.Lesson
import com.lockpicking.bench.domain.lesson.LessonStep
import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.lock.LockMechanics
import com.lockpicking.bench.domain.lock.LockReadout
import com.lockpicking.bench.domain.model.LockGeometry
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.domain.motion.FrameClock
import com.lockpicking.bench.domain.motion.RigPose
import com.lockpicking.bench.ui.bench.feedback.LockFeedback
import com.lockpicking.bench.ui.bench.input.PickInput
import com.lockpicking.bench.ui.bench.input.WrenchInput
import com.lockpicking.bench.ui.bench.scene.BenchSceneHost
import com.lockpicking.bench.ui.game.GameSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONException
import java.io.IOException

/**
 * Owns the bench's state for the life of the screen, rotation included.
 *
 * The 3D scene lives and dies with the composition, so it never reaches in here. It reports
 * the lock's [LockGeometry] once the model binds ([onModelBound]), then drives [runFrameLoop]
 * with the display's frame clock and poses itself from what each frame hands back.
 *
 * It also swaps locks. A lock is a model, so choosing one ([onLockSelected]) empties the bench
 * until the scene has loaded and bound the new one.
 *
 * The bench is the same one in every mode. In the sandbox it is the user's to set up; in a
 * game the [GameSession] deals each lock, and in the first lesson a [Lesson] follows along. A
 * game or the lesson borrows the bench, and the sandbox's own settings are left as they were.
 */
class LockBenchViewModel(
  private val assets: LockAssetRepository,
  records: GameRecords,
  clock: GameClock,
  private val prefs: BenchPrefs,
) : ViewModel(), PickInput, WrenchInput, BenchSceneHost {

  private val _uiState = MutableStateFlow(BenchUiState())
  val uiState: StateFlow<BenchUiState> = _uiState.asStateFlow()

  // Snapshot state, not a flow: it changes every frame, and the pads read it in their draw
  // phase. A flow would box each value and resume a collector on every frame to get it there.
  private val _motionTick = mutableIntStateOf(0)

  /** Changes on every frame a pin moved. Read it only where pins are drawn, in the draw phase. */
  val motionTick: IntState get() = _motionTick

  private val _events = Channel<LockFeedback>(Channel.BUFFERED)

  /** One-shot lock events with the torque they happened under, for haptics and sound. */
  val events: Flow<LockFeedback> = _events.receiveAsFlow()

  private val _textures = MutableSharedFlow<LockFeedback>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

  /**
   * What the pick's tip drags over: a binding pin scraping up, a spring giving, a land sliding
   * past. These come in a stream while the pick moves. Kept apart
   * from [events] and allowed to drop, so a burst of texture can never hold up or push out a set.
   */
  val textures: SharedFlow<LockFeedback> = _textures.asSharedFlow()

  private val wake = Channel<Unit>(Channel.CONFLATED)
  private var simulation: BenchSimulation? = null
  private var lastSnapshot: BenchSnapshot? = null

  /** The lock the sandbox was left with when a game started, to go back on the bench after it. */
  private var sandboxLock: LockModel? = null

  /** The pick the sandbox had in hand when the lesson, which is hook only, started. */
  private var sandboxTool: PickTool? = null
  private var lesson: Lesson? = null

  /** Says a little more on a lesson step that has gone a while with nothing happening. */
  private var stuckTimer: Job? = null
  private val session = GameSession(records, clock, viewModelScope, update = ::updateGame)

  /** Live pin travel, or null until the model has bound. */
  val readout: LockReadout? get() = simulation?.readout

  /** The live pose, torque and plug angle included, or null until the model has bound. */
  val pose: RigPose? get() = simulation?.pose

  private var infoLoad: Job? = null

  init {
    // The bench opens as it was left: lock, camera, hints, hands and ghost. Nothing loads until that is known,
    // so the trainer never flashes up first.
    viewModelScope.launch {
      val saved = prefs.load()
      _uiState.update {
        it.copy(
          lock = saved.lock,
          preset = saved.preset,
          hints = saved.hints,
          swapHands = saved.swapHands,
          ghost = saved.ghost,
          lessonDone = saved.lessonDone,
          restored = true,
        )
      }
      loadModelInfo(saved.lock)
    }
  }

  private fun loadModelInfo(lock: LockModel) {
    infoLoad?.cancel()
    infoLoad = viewModelScope.launch {
      try {
        val info = assets.loadModelInfo(lock)
        // A slow read must not land on a bench that has moved on to another lock.
        _uiState.update { if (it.lock == lock) it.copy(modelInfo = info) else it }
      } catch (e: IOException) {
        onModelFailed(e.message ?: e.toString())
      } catch (e: IllegalArgumentException) {
        // GlbParser's checks on the header.
        onModelFailed(e.message ?: e.toString())
      } catch (e: JSONException) {
        onModelFailed(e.message ?: e.toString())
      }
    }
  }

  /**
   * Puts [lock] on the sandbox's bench. The lock that was there goes at once, simulation and
   * all; the new one arrives when the scene has loaded its model and calls [onModelBound]. A
   * game chooses its own lock when it starts.
   */
  fun onLockSelected(lock: LockModel) {
    val state = _uiState.value
    if (!state.restored || state.borrowed || lock == state.lock) return
    putOnBench(lock)
    viewModelScope.launch { prefs.saveLock(lock) }
  }

  private fun putOnBench(lock: LockModel) {
    simulation = null
    lastSnapshot = null
    _motionTick.intValue = 0
    _uiState.update {
      BenchUiState(
        lock = lock,
        hints = it.hints,
        tool = it.tool,
        explode = it.explode,
        ghost = it.ghost,
        swapHands = it.swapHands,
        preset = it.preset,
        presetResetKey = it.presetResetKey + 1,
        restored = true,
        mode = it.mode,
        lessonDone = it.lessonDone,
      )
    }
    loadModelInfo(lock)
  }

  // ── Scene lifecycle ─────────────────────────────────────────────────────────────────────────

  /**
   * The 3D model is bound and these are its dimensions. Called again on every new scene (after
   * a rotation, say); the running simulation is kept so the lock comes back exactly as it was.
   */
  override fun onModelBound(geometry: LockGeometry) {
    val current = simulation
    if (current == null || current.geometry != geometry) {
      val state = _uiState.value
      val sandbox = !state.borrowed
      simulation = BenchSimulation(geometry, ::emit).apply {
        // A game shows the lock whole and solid, whatever the sandbox was left showing.
        setExplode(if (sandbox) state.explode else 0f)
        setGhost(sandbox && state.ghost)
        setTool(if (geometry.rake != null) state.tool else PickTool.Hook)
      }
      lastSnapshot = null
      // A game or a lesson that started before its lock was on the bench is dealt now.
      if (!sandbox) dealBorrowed()
    }
    _uiState.update { it.copy(geometry = geometry, loadError = null) }
    publish()
    wake()
  }

  override fun onModelFailed(message: String) {
    _uiState.update { it.copy(loadError = message) }
  }

  /**
   * Steps the bench on [clock] and hands every frame's pose to [onFrame]. Sleeps while nothing
   * moves, so an idle bench asks the renderer for nothing; any intent wakes it. Runs until
   * cancelled. Call it from the composition, whose frame clock this needs.
   */
  override suspend fun runFrameLoop(clock: FrameClock, onFrame: (RigPose, LockReadout) -> Unit) {
    val sim = simulation ?: return
    // A new scene: pose it at once, then run a frame in case it was mid-motion.
    onFrame(sim.pose, sim.readout)
    wake()
    while (true) {
      wake.receive()
      var last = 0L
      do {
        val now = clock.awaitFrameNanos()
        val dt = if (last == 0L) FIRST_FRAME_SECONDS else ((now - last) / NANOS_PER_SECOND).coerceIn(0f, MAX_FRAME_SECONDS)
        last = now
        val moving = sim.advance(dt)
        onFrame(sim.pose, sim.readout)
        publish()
      } while (moving)
    }
  }

  /** The numbers behind the stats readout, or null before the model binds. */
  fun telemetry(): BenchTelemetry? {
    val sim = simulation ?: return null
    val pin = _uiState.value.selectedPin
    return BenchTelemetry(
      selectedPinNode = if (pin >= 0) sim.geometry.pinNodeNames[pin] else null,
      selectedLiftMm = if (pin >= 0) sim.readout.keyLift(pin) * MM_PER_UNIT else 0f,
      plugDegrees = sim.pose.plugDegrees,
      torque = sim.pose.torque,
    )
  }

  // ── Pick input ──────────────────────────────────────────────────────────────────────────────

  override val pickDepth: Float get() = simulation?.pickDepthNow ?: 0f

  override fun onPickMoved(depth: Float, lift: Float) {
    if (lift > 0f && simulation?.tool == PickTool.Rake) session.markRaked()
    act { movePick(depth, lift * liftRange) }
  }

  override fun onPickRested() = act { letGo() }

  override fun onPickTapped(across: Float) {
    val count = simulation?.geometry?.pinCount ?: return
    onPinTapped((across * count).toInt().coerceIn(0, count - 1))
  }

  /** The beginner's shortcut: the pick goes to [pin], lifts it exactly to the shear line, and lets go. */
  fun onPinTapped(pin: Int) {
    // Blind, there is no tapping a pin up to the shear line: that would give the lock away.
    if (_uiState.value.borrowed) return
    // And a rake is not aimed at a pin.
    if (_uiState.value.tool != PickTool.Hook) return
    act { nudge(pin) }
  }

  // ── Wrench input ────────────────────────────────────────────────────────────────────────────

  override fun onWrenchPulled(amount: Float) {
    val sim = simulation ?: return
    // The clock starts with the first pull on a lock that is ready to be picked.
    if (!sim.isOpen) session.start()
    act { pullWrench(amount) }
  }

  override fun onWrenchReleased() = act { releaseWrench() }

  // ── Controls ────────────────────────────────────────────────────────────────────────────────

  // The sandbox's own settings. A game has no use for them and never changes them.

  fun onHintsToggled() {
    if (_uiState.value.borrowed) return
    val hints = !_uiState.value.hints
    _uiState.update { it.copy(hints = hints) }
    viewModelScope.launch { prefs.saveHints(hints) }
  }

  fun onHandsSwapped() {
    val swapHands = !_uiState.value.swapHands
    _uiState.update { it.copy(swapHands = swapHands) }
    viewModelScope.launch { prefs.saveSwapHands(swapHands) }
  }

  /**
   * Swap the pick in hand. Allowed at any time, a blind round included: raking to a false set
   * and finishing with the hook is how it is done. The wrench and the sets are not disturbed.
   */
  fun onToolSelected(tool: PickTool) {
    val state = _uiState.value
    if (tool == state.tool || (tool == PickTool.Rake && !state.hasRake)) return
    // The lesson is about feeling each pin: a rake would open the lock without any of that.
    if (state.lesson != null) return
    _uiState.update { it.copy(tool = tool) }
    act { setTool(tool) }
  }

  fun onReset() = act { reset() }

  fun onExplodeChanged(amount: Float) {
    if (_uiState.value.borrowed) return
    val clamped = amount.coerceIn(0f, 1f)
    _uiState.update { it.copy(explode = clamped) }
    act { setExplode(clamped) }
  }

  fun onExplodedToggled() = onExplodeChanged(if (_uiState.value.exploded) 0f else 1f)

  fun onGhostToggled() {
    if (_uiState.value.borrowed) return
    val ghost = !_uiState.value.ghost
    _uiState.update { it.copy(ghost = ghost) }
    act { setGhost(ghost) }
    viewModelScope.launch { prefs.saveGhost(ghost) }
  }

  fun onPresetSelected(preset: CameraPreset) {
    if (_uiState.value.borrowed) return
    _uiState.update { it.copy(preset = preset, presetResetKey = it.presetResetKey + 1) }
    viewModelScope.launch { prefs.savePreset(preset) }
  }

  /**
   * A tap on the shackle. On an open lock it closes it, the same as RESET; after a game round
   * it deals the next lock. Returns true if the tap did something.
   */
  override fun onShackleTapped(): Boolean {
    val state = _uiState.value
    if (!state.opened || state.lesson != null) return false
    if (state.game != null) onNextLock() else onReset()
    return true
  }

  // ── Game ────────────────────────────────────────────────────────────────────────────────────

  /**
   * Start a game of [tier] on [lock]. The game is on at once; its first lock is dealt as soon
   * as [lock] is on the bench, which is now if it already is.
   */
  fun onGameStarted(lock: LockModel, tier: GameTier) = startGame(lock, tier, daily = null)

  private fun startGame(lock: LockModel, tier: GameTier, daily: DailyLock?) {
    val state = _uiState.value
    if (!state.restored) return
    if (!state.borrowed) sandboxLock = state.lock
    session.end()
    _uiState.update {
      it.copy(
        mode = BenchMode.Game(GameUiState(tier = tier, lockNumber = 1, bestMillis = null, daily = daily)),
        presetResetKey = it.presetResetKey + 1,
      )
    }
    if (lock != state.lock) putOnBench(lock) else dealRound()
  }

  /** Start on the lock of the day: a game of its own, with nothing to choose and one order to find. */
  fun onDailyStarted(daily: DailyLock) = startGame(daily.lock, daily.tier, daily)

  /** Relock and deal another lock of the same tier, or the daily lock again. */
  fun onNextLock() {
    val game = _uiState.value.game ?: return
    _uiState.update {
      it.copy(
        mode = BenchMode.Game(GameUiState(tier = game.tier, lockNumber = game.lockNumber + 1, bestMillis = null, daily = game.daily)),
        presetResetKey = it.presetResetKey + 1,
      )
    }
    dealRound()
  }

  /** End the game, given up or done with. The bench goes back to the sandbox as it was left. */
  fun onGameQuit() {
    if (_uiState.value.game == null) return
    session.end()
    returnBench()
  }

  /** Gives the bench back to the sandbox, with its own lock, pick, explode and ghost as they were left. */
  private fun returnBench() {
    val state = _uiState.value
    _uiState.update { it.copy(mode = BenchMode.Sandbox, presetResetKey = it.presetResetKey + 1) }
    val usual = sandboxLock ?: state.lock
    if (usual != state.lock) {
      putOnBench(usual)
      return
    }
    simulation?.run {
      deal(LockMechanics.defaultBindingOrder(geometry.pinCount))
      setExplode(state.explode)
      setGhost(state.ghost)
      setTool(if (geometry.rake != null) state.tool else PickTool.Hook)
    }
    publish()
    wake()
  }

  /** The app went behind another: stop the clock, and the lesson's wait for a step. */
  fun onPaused() {
    session.pause()
    stuckTimer?.cancel()
  }

  fun onResumed() {
    session.resume()
    if (_uiState.value.lesson?.stuck == false) startStuckTimer()
  }

  // ── Lesson ──────────────────────────────────────────────────────────────────────────────────

  /**
   * Start the first lesson: the Laminated lock, hook only, side on, with a fixed binding order.
   * It is dealt as soon as that lock is on the bench, which is now if it already is.
   */
  fun onLessonStarted() {
    val state = _uiState.value
    if (!state.restored || state.borrowed) return
    sandboxLock = state.lock
    sandboxTool = state.tool
    lesson = null
    _uiState.update {
      it.copy(mode = BenchMode.Lesson(LessonUiState()), tool = PickTool.Hook, presetResetKey = it.presetResetKey + 1)
    }
    if (state.lock != LessonUiState.LOCK) putOnBench(LessonUiState.LOCK) else dealBorrowed()
  }

  /**
   * End the lesson, finished or not, and give the bench back to the sandbox. Pass [nextLock] to
   * leave a different lock on the sandbox's bench than the one it had.
   */
  fun onLessonQuit(nextLock: LockModel? = null) {
    if (_uiState.value.lesson == null) return
    lesson = null
    stuckTimer?.cancel()
    sandboxTool?.let { tool -> _uiState.update { it.copy(tool = tool) } }
    if (nextLock != null) {
      sandboxLock = nextLock
      viewModelScope.launch { prefs.saveLock(nextLock) }
    }
    returnBench()
  }

  private fun dealLesson() {
    val sim = simulation ?: return
    lesson = Lesson(sim.geometry.pinCount)
    sim.setExplode(0f)
    sim.setGhost(false)
    sim.setTool(PickTool.Hook)
    sim.deal(LockMechanics.defaultBindingOrder(sim.geometry.pinCount))
    updateLesson(LessonStep.Tension)
    startStuckTimer()
    publish()
    wake()
  }

  /** Shows the lesson's state, and says the step afresh if it has moved on from [stepBefore]. */
  private fun updateLesson(stepBefore: LessonStep) {
    val current = lesson ?: return
    val moved = current.step != stepBefore
    _uiState.update { state ->
      val shown = state.lesson ?: return@update state
      val next = LessonUiState(current.step, current.snag, current.finished, stuck = shown.stuck && !moved)
      state.copy(mode = BenchMode.Lesson(next), lessonDone = state.lessonDone || current.finished)
    }
    when {
      current.finished -> {
        stuckTimer?.cancel()
        viewModelScope.launch { prefs.saveLessonDone() }
      }

      moved -> startStuckTimer()
    }
  }

  private fun startStuckTimer() {
    stuckTimer?.cancel()
    val current = lesson ?: return
    if (current.finished) return
    stuckTimer = viewModelScope.launch {
      delay(STUCK_MILLIS)
      _uiState.update { state ->
        val shown = state.lesson ?: return@update state
        state.copy(mode = BenchMode.Lesson(shown.copy(stuck = true)))
      }
    }
  }

  /** Time on the round's clock, for a timer that polls it. Zero outside a game. */
  fun gameElapsedMillis(): Long = session.elapsedMillis()

  /** Deals whatever has borrowed the bench, once there is a lock there to deal on. */
  private fun dealBorrowed() {
    if (_uiState.value.lesson != null) dealLesson() else dealRound()
  }

  /** Deals the game's next lock on the bench, once there is a lock there to deal on. */
  private fun dealRound() {
    val sim = simulation ?: return
    val state = _uiState.value
    val game = state.game ?: return
    val tier = game.tier
    val round = session.deal(state.lock, tier, sim.geometry.pinCount, game.daily)
    sim.setExplode(0f)
    sim.setGhost(false)
    sim.deal(round.bindingOrder, tier.seizeAt)
    publish()
    wake()
  }

  /** Changes the game the HUD shows, if one is on. A change of camera sends the camera there. */
  private fun updateGame(transform: (GameUiState) -> GameUiState) {
    _uiState.update { state ->
      val game = state.game ?: return@update state
      val next = transform(game)
      val moved = next.camera != game.camera
      state.copy(mode = BenchMode.Game(next), presetResetKey = if (moved) state.presetResetKey + 1 else state.presetResetKey)
    }
  }

  // ── Internals ───────────────────────────────────────────────────────────────────────────────

  /** Runs [action] on the simulation, if there is one yet, then publishes and wakes the loop. */
  private inline fun act(action: BenchSimulation.() -> Unit) {
    val sim = simulation ?: return
    sim.action()
    publish()
    wake()
  }

  private fun emit(event: LockEvent) {
    session.score(event)
    lesson?.let { current ->
      val before = current.step
      if (current.onEvent(event)) updateLesson(before)
    }
    val feedback = LockFeedback(event, simulation?.pose?.torque ?: 0f)
    val texture = event is LockEvent.Grit || event is LockEvent.SpringTick || event === LockEvent.WardScrape
    if (texture) _textures.tryEmit(feedback) else _events.trySend(feedback)
  }

  private fun wake() {
    wake.trySend(Unit)
  }

  private fun publish() {
    val sim = simulation ?: return
    _motionTick.intValue = sim.motionTick
    val snapshot = sim.snapshot()
    if (snapshot == lastSnapshot) return
    lastSnapshot = snapshot
    lesson?.let { current -> if (current.onBand(snapshot.band)) updateLesson(current.step) }
    _uiState.update {
      it.copy(
        band = snapshot.band,
        opened = snapshot.opened,
        setCount = snapshot.setCount,
        bindingPin = snapshot.bindingPin,
        oversetPin = snapshot.oversetPin,
        falseSetPin = snapshot.falseSetPin,
        blockedPin = snapshot.blockedPin,
        selectedPin = snapshot.selectedPin,
        setPulse = snapshot.setPulse,
      )
    }
  }

  private companion object {
    const val FIRST_FRAME_SECONDS = 1f / 60f

    /** How long a lesson step goes with nothing happening before its card says more. */
    const val STUCK_MILLIS = 15_000L
    const val MAX_FRAME_SECONDS = 1f / 20f
    const val NANOS_PER_SECOND = 1e9f

    /** 1 model unit = 100 mm. */
    const val MM_PER_UNIT = 100f
  }
}
