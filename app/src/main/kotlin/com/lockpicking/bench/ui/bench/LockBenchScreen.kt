package com.lockpicking.bench.ui.bench

import android.view.ViewConfiguration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.toRect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.lock.LockReadout
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.bench.feedback.LockFeedback
import com.lockpicking.bench.ui.bench.feedback.LockHaptics
import com.lockpicking.bench.ui.bench.feedback.LockSoundEngine
import com.lockpicking.bench.ui.bench.feedback.cueFor
import com.lockpicking.bench.ui.bench.input.BenchTouchHandler
import com.lockpicking.bench.ui.bench.input.BenchTouchRouter
import com.lockpicking.bench.ui.bench.input.TouchRect
import com.lockpicking.bench.ui.bench.juice.BenchJuice
import com.lockpicking.bench.ui.bench.juice.JuiceOverlay
import com.lockpicking.bench.ui.bench.juice.JuiceRules
import com.lockpicking.bench.ui.bench.juice.juiceShake
import com.lockpicking.bench.ui.bench.juice.rememberBenchJuice
import com.lockpicking.bench.ui.bench.scene.BenchScene
import com.lockpicking.bench.ui.components.PickPad
import com.lockpicking.bench.ui.components.PickPadInset
import com.lockpicking.bench.ui.components.TensionLever
import com.lockpicking.bench.ui.components.Vignette
import com.lockpicking.bench.ui.components.WrenchThrowLength
import com.lockpicking.bench.ui.game.GameOverlays
import com.lockpicking.bench.ui.game.GameTopBar
import com.lockpicking.bench.ui.game.shareDaily
import com.lockpicking.bench.ui.lesson.LessonOverlays
import com.lockpicking.bench.ui.lesson.LessonTopBar
import com.lockpicking.bench.ui.lesson.focus
import com.lockpicking.bench.ui.lesson.focusPulse
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchType
import org.koin.compose.viewmodel.koinViewModel

/** Thumb travel that lifts the pick's tip through its whole range. */
private val PickLiftRange = 150.dp

/** Room the status block, the stats pill and the drawer button take at the top of the screen. */
private val HudTopBand = 68.dp

/** Space kept between a top bar taller than [HudTopBand] and the thumb zones under it. */
private val TopBarGap = 12.dp

/** The two thumb zones. The lock is framed in what they leave between them. */
private val TensionZoneWidth = 132.dp
private val PickPadWidth = 264.dp
private val HudMargin = 12.dp

/** The parts of the HUD the touch router has to know the whereabouts of. */
enum class HudPart {
  /** The 3D view itself: every other rectangle is measured from its corner. */
  Scene,

  /** The tension zone. A thumb that lands here is a hand on the wrench. */
  Wrench,

  /** The pick pad. A thumb that lands here is a hand on the pick. */
  Pick,

  /** The drawer, which takes its own touches even where it lies over a thumb zone. */
  Controls,

  /** The results card after a blind round, which takes its own touches. */
  Results,

  /** The guide, which takes its own touches. */
  Guide,

  /** The question a game asks before it is given up, which takes its own touches. */
  Confirm,

  /** The hook and rake switch in the pick pad's header: buttons, not part of the trackpad around them. */
  Tool,
}

/** The parts that take their own touches, wherever they lie over a thumb zone or the scene. */
private val BlockingParts = listOf(HudPart.Controls, HudPart.Results, HudPart.Guide, HudPart.Confirm, HudPart.Tool)

/**
 * Tells the [router] where the HUD is. The HUD reports window pixels; the router's touches
 * are in the 3D view's own pixels.
 */
private class TouchLayout(private val router: BenchTouchRouter) {
  private val placed = arrayOfNulls<Rect>(HudPart.entries.size)

  fun place(part: HudPart, bounds: Rect) {
    if (placed[part.ordinal] == bounds) return
    placed[part.ordinal] = bounds
    val origin = placed[HudPart.Scene.ordinal]?.topLeft ?: Offset.Zero
    fun local(part: HudPart): TouchRect? = placed[part.ordinal]?.let {
      TouchRect(it.left - origin.x, it.top - origin.y, it.right - origin.x, it.bottom - origin.y)
    }
    router.wrenchBounds = local(HudPart.Wrench) ?: TouchRect.Empty
    router.pickBounds = local(HudPart.Pick) ?: TouchRect.Empty
    router.blocked = BlockingParts.mapNotNull(::local)
  }
}

/**
 * Hears where this node lands, in window pixels, after every layout that moves it. Not
 * debounced: the touch router has to know where a thumb zone is the moment the hands swap.
 */
fun Modifier.reportBounds(onBounds: (Rect) -> Unit): Modifier =
  onLayoutRectChanged(throttleMillis = 0, debounceMillis = 0) { onBounds(it.boundsInWindow.toRect()) }

/**
 * The bench, wired to its [LockBenchViewModel]: the sandbox's bench with its drawer and guide,
 * or, while a game is on, the game's with nothing on it but the round, or the first lesson's.
 * [onHome] leaves the sandbox; a game is left by giving it up and the lesson by leaving it,
 * which the view model hears. The lesson's last card can send the player on to the sandbox
 * ([onSandbox]) or the game's board ([onGameBoard]).
 */
@Composable
fun LockBenchRoute(
  onHome: () -> Unit,
  viewModel: LockBenchViewModel = koinViewModel(),
  onSandbox: () -> Unit = {},
  onGameBoard: () -> Unit = {},
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  // Snapshot state, read only in the draw phase of the canvases that follow it.
  val motionTick = viewModel.motionTick

  val context = LocalContext.current
  val haptics = remember(context) { LockHaptics(context.applicationContext) }
  val sounds = remember(context) { LockSoundEngine(context) }
  DisposableEffect(sounds) { onDispose { sounds.release() } }
  val feel = remember(haptics, sounds) {
    { feedback: LockFeedback ->
      val cue = cueFor(feedback.event, feedback.torque)
      cue.haptic?.let { haptics.play(it, cue.strength) }
      cue.sound?.let { sounds.play(it, cue.strength) }
    }
  }
  // The HUD reacts to the same events, from this one collector: the channel has one reader.
  val juice = rememberBenchJuice()
  val currentState by rememberUpdatedState(state)
  LaunchedEffect(viewModel, feel, juice) {
    viewModel.events.collect {
      feel(it)
      juice.onEvent(it.event, currentState.juiceRules())
    }
  }
  LaunchedEffect(viewModel, feel) { viewModel.textures.collect { feel(it) } }

  val density = LocalDensity.current
  val touch = remember(viewModel) {
    BenchTouchHandler(BenchTouchRouter(viewModel, viewModel, ViewConfiguration.get(context).scaledTouchSlop.toFloat()))
  }
  val layout = remember(touch) { TouchLayout(touch.router) }
  SideEffect(touch, density) {
    with(density) {
      touch.router.dragRangePx = PickLiftRange.toPx()
      // The thumb and the pick drawn on the pad move together.
      touch.router.depthRangePx = (PickPadWidth - PickPadInset * 2).toPx()
      touch.router.wrenchThrowPx = WrenchThrowLength.toPx()
    }
  }
  // Behind another app there is no hand on the wrench, and the round's clock stops.
  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
    touch.router.onCancel()
    viewModel.onPaused()
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }
  // Picking blind, the camera stays on the keyway: orbiting would show the cut side.
  val blind = state.blind
  SideEffect(touch, blind) { touch.router.cameraLocked = blind }
  val meter = remember { FrameMeter() }

  var drawerOpen by rememberSaveable { mutableStateOf(false) }
  var guideOpen by rememberSaveable { mutableStateOf(false) }
  var confirmQuit by rememberSaveable { mutableStateOf(false) }
  val game = state.game
  val lesson = state.lesson
  val leaveLesson = { nextLock: LockModel?, then: () -> Unit ->
    touch.router.letGo()
    // Where to go first: the bench only stays on screen while it is borrowed or the sandbox's.
    then()
    viewModel.onLessonQuit(nextLock)
  }
  val quitGame = {
    touch.router.letGo()
    confirmQuit = false
    viewModel.onGameQuit()
  }
  val swapHands = {
    // The zones are about to change places under whatever thumbs are down.
    touch.router.letGo()
    viewModel.onHandsSwapped()
  }
  // The thumb zones lie along the edges a back swipe starts from, so a round is never thrown
  // away by one: back asks first. The guide, when open, takes back for itself.
  BackHandler {
    when {
      lesson != null -> leaveLesson(null, onHome)
      game == null -> onHome()
      confirmQuit -> confirmQuit = false
      game.result != null -> quitGame()
      else -> confirmQuit = true
    }
  }

  BenchFrame(
    state = state,
    motionTick = motionTick,
    pins = viewModel.readout,
    torque = { viewModel.pose?.torque ?: 0f },
    plugDegrees = { viewModel.pose?.plugDegrees ?: 0f },
    pickZ = { viewModel.pose?.pickZ ?: Float.NaN },
    pickY = { viewModel.pose?.pickY ?: 0f },
    onTool = { tool ->
      // The pick comes out of the lock; the thumb on the wrench stays where it is.
      touch.router.letGoOfPick()
      viewModel.onToolSelected(tool)
    },
    juice = juice,
    onPlaced = layout::place,
    topBar = {
      if (lesson != null) {
        LessonTopBar(state = state, lesson = lesson, onSwapHands = swapHands, onLeave = { leaveLesson(null, onHome) })
      } else if (game != null) {
        GameTopBar(
          state = state,
          game = game,
          elapsedMillis = viewModel::gameElapsedMillis,
          onSwapHands = swapHands,
          onGiveUp = { confirmQuit = true },
        )
      } else {
        SandboxTopBar(
          state = state,
          meter = meter,
          telemetry = viewModel::telemetry,
          guideOpen = guideOpen,
          drawerOpen = drawerOpen,
          onGuideToggle = {
            if (!guideOpen) {
              drawerOpen = false
              // The guide covers the thumb zones: nothing stays held under it.
              touch.router.letGo()
            }
            guideOpen = !guideOpen
          },
          onDrawerToggle = {
            drawerOpen = !drawerOpen
            if (drawerOpen) guideOpen = false
          },
        )
      }
    },
    overlays = {
      if (lesson != null) {
        LessonOverlays(
          lesson = lesson,
          onTrainer = { leaveLesson(LockModel.Trainer, onSandbox) },
          onGame = { leaveLesson(null, onGameBoard) },
          onDone = { leaveLesson(null, onHome) },
          onPlaced = layout::place,
        )
      } else if (game != null) {
        GameOverlays(
          game = game,
          confirmQuit = confirmQuit,
          onNextLock = {
            touch.router.letGo()
            viewModel.onNextLock()
          },
          onQuit = quitGame,
          onKeepPicking = { confirmQuit = false },
          onShare = { context.shareDaily(it) },
          onPlaced = layout::place,
        )
      } else {
        SandboxOverlays(
          state = state,
          drawerOpen = drawerOpen,
          guideOpen = guideOpen,
          onGuideClose = { guideOpen = false },
          controls = SandboxControls(
            onExplodeChange = viewModel::onExplodeChanged,
            onExplodedToggle = viewModel::onExplodedToggled,
            onHintsToggle = viewModel::onHintsToggled,
            onGhostToggle = viewModel::onGhostToggled,
            onReset = {
              touch.router.letGo()
              viewModel.onReset()
            },
            onSwapHands = swapHands,
            onPreset = viewModel::onPresetSelected,
            onLock = { lock ->
              // The lock under the thumbs is about to be taken off the bench.
              touch.router.letGo()
              viewModel.onLockSelected(lock)
            },
            onHome = onHome,
          ),
          onPlaced = layout::place,
        )
      }
    },
  ) { contentPadding ->
    // Until the saved lock is known the splash screen is still up: load nothing.
    if (state.restored) BenchScene(
      host = viewModel,
      lock = state.lock,
      modelInfo = state.modelInfo,
      preset = state.camera,
      presetResetKey = state.presetResetKey,
      contentPadding = contentPadding,
      meter = meter,
      touch = touch,
      juice = juice,
      modifier = Modifier.fillMaxSize().reportBounds { layout.place(HudPart.Scene, it) },
    )
  }
}

/**
 * The bench both modes share, for a phone held in landscape in two hands: the 3D [scene]
 * full-bleed, the tension zone under one thumb and the pick pad under the other. What goes
 * along the top ([topBar]) and over the bench ([overlays]) is the mode's own. Stateless;
 * [scene] gets the padding that frames the lock between the two zones, and [onPlaced] hears
 * where the thumb zones have been laid out, in window pixels.
 */
@Composable
fun BenchFrame(
  state: BenchUiState,
  motionTick: IntState,
  pins: LockReadout?,
  torque: () -> Float,
  plugDegrees: () -> Float,
  pickZ: () -> Float,
  pickY: () -> Float,
  onTool: (PickTool) -> Unit,
  topBar: @Composable RowScope.() -> Unit,
  overlays: @Composable BoxScope.() -> Unit,
  modifier: Modifier = Modifier,
  juice: BenchJuice = rememberBenchJuice(),
  onPlaced: (HudPart, Rect) -> Unit = { _, _ -> },
  scene: @Composable (contentPadding: PaddingValues) -> Unit,
) {
  val direction = LocalLayoutDirection.current
  val insets = WindowInsets.safeDrawing.asPaddingValues()
  // Tension is the left hand's job unless the hands are swapped.
  val wrenchOnLeft = !state.swapHands
  val leftZone = if (wrenchOnLeft) TensionZoneWidth else PickPadWidth
  val rightZone = if (wrenchOnLeft) PickPadWidth else TensionZoneWidth
  val sceneInsets = PaddingValues(
    start = insets.calculateStartPadding(direction) + HudMargin + leftZone,
    top = insets.calculateTopPadding() + HudTopBand,
    end = insets.calculateEndPadding(direction) + HudMargin + rightZone,
    bottom = insets.calculateBottomPadding(),
  )
  val display = state.display()
  val focus = state.lesson?.focus
  val density = LocalDensity.current
  // A top bar that wraps (a long line on a narrow phone) pushes the thumb zones down rather than covering them.
  var topBarHeight by remember { mutableStateOf(0.dp) }
  val zoneTop: Dp = max(HudTopBand, topBarHeight + TopBarGap)

  Box(modifier.fillMaxSize().background(BenchColors.Ink)) {
    scene(sceneInsets)
    Vignette()
    Box(
      Modifier
        .fillMaxSize()
        .padding(insets)
        .padding(horizontal = HudMargin, vertical = 8.dp),
    ) {
      Row(
        Modifier
          .fillMaxWidth()
          .align(Alignment.TopStart)
          .onSizeChanged { topBarHeight = with(density) { it.height.toDp() } }
          .juiceShake(juice),
        verticalAlignment = Alignment.Top,
        content = topBar,
      )
      state.loadError?.let {
        Text(
          stringResource(R.string.model_load_failed, it),
          style = BenchType.Readout,
          color = BenchColors.Fault,
          modifier = Modifier.align(Alignment.Center),
        )
      }
      val geometry = state.geometry
      if (geometry != null && pins != null) {
        val zone = Modifier.padding(top = zoneTop).fillMaxHeight()
        TensionLever(
          band = state.band,
          motionTick = motionTick,
          torque = torque,
          plugDegrees = plugDegrees,
          showZones = display.showWrenchZones,
          seizeAt = display.seizeAt,
          waistBlockAt = display.waistBlockAt,
          showSetTicks = display.showSetCount,
          modifier = zone
            .align(if (wrenchOnLeft) Alignment.BottomStart else Alignment.BottomEnd)
            .width(TensionZoneWidth)
            .reportBounds { onPlaced(HudPart.Wrench, it) }
            // Inside the reported bounds: the shake never moves the zone under a thumb.
            .juiceShake(juice)
            .focusPulse(focus == HudPart.Wrench),
        )
        PickPad(
          geometry = geometry,
          pins = pins,
          motionTick = motionTick,
          setPulse = state.setPulse,
          setCount = state.setCount,
          opened = state.opened,
          bindingPin = display.bindingPin,
          selectedPin = state.selectedPin,
          pickZ = pickZ,
          pickY = pickY,
          blind = display.blind,
          showSetCount = display.showSetCount,
          tool = state.tool,
          // The lesson is hook only: no switch to a pick it will not take.
          onTool = onTool.takeIf { state.hasRake && state.lesson == null },
          onToolSwitchPlaced = { onPlaced(HudPart.Tool, it) },
          juice = juice,
          modifier = zone
            .align(if (wrenchOnLeft) Alignment.BottomEnd else Alignment.BottomStart)
            .width(PickPadWidth)
            .reportBounds { onPlaced(HudPart.Pick, it) }
            .juiceShake(juice)
            .focusPulse(focus == HudPart.Pick),
        )
      }
      // With no lock on the bench there is no pad, and no switch on it to keep touches off.
      DisposableEffect(geometry != null) { onDispose { onPlaced(HudPart.Tool, Rect.Zero) } }
      overlays()
    }
    // Over everything, and takes no touches: flashes, confetti, and in the sandbox the banner on release.
    JuiceOverlay(juice, sceneInsets, showBanner = state.game == null)
  }
}

/** What the HUD may celebrate: only what the bench already shows. */
private fun BenchUiState.juiceRules() = display().let { JuiceRules(showSets = it.showSetCount, showPins = !it.blind) }
