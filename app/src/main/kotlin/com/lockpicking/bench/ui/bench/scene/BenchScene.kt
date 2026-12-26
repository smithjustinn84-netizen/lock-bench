package com.lockpicking.bench.ui.bench.scene

import android.util.Log
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.android.filament.LightManager
import com.lockpicking.bench.data.AssetPaths
import com.lockpicking.bench.data.glb.GlbInfo
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.bench.CameraPreset
import com.lockpicking.bench.ui.bench.FrameMeter
import com.lockpicking.bench.ui.bench.input.BenchTouchHandler
import com.lockpicking.bench.ui.bench.input.screenRectAround
import com.lockpicking.bench.ui.bench.juice.BenchJuice
import com.lockpicking.bench.ui.theme.BenchColors
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.ExperimentalSceneViewApi
import io.github.sceneview.SceneView
import io.github.sceneview.environment.rememberHDREnvironment
import io.github.sceneview.math.Position
import io.github.sceneview.math.Scale
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberCollisionSystem
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironment
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberRenderInvalidator
import io.github.sceneview.rememberRenderer
import io.github.sceneview.rememberView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private const val TAG = "BenchScene"

/** Slack around the shackle that still counts as a tap on it: it is a thin bar, and a fingertip is not. */
private val SHACKLE_TAP_PAD = 16.dp

/** The dark under and behind everything, linear RGBA. The studio HDR lights the room but is not drawn. */
private val CLEAR_COLOR = doubleArrayOf(0.014, 0.016, 0.020, 1.0)

/** The bench top, `BENCH_Y` in `tools/build_padlock.py`: the plane the lock is reflected in. */
private const val BENCH_TOP_Y = -0.1106f

/** Where the lamp that marks a set stands: just clear of the cut face, and how far it reaches. */
private const val LAMP_X = 0.075f
private const val LAMP_REACH = 0.7f

/** Frames to see on screen before a lock makes its entrance: the driver takes a few on credit. */
private const val WARM_FRAMES = 5

/** Blended surfaces draw in priority order, 0 first: a ghosted reflection, the top, a ghosted lock. */
private const val REFLECTION_PRIORITY = 2

/**
 * The 3D bench: [lock]'s model on a polished top, under a key light and the studio environment, an
 * orbit camera. Choosing another lock swaps the model: the old rig goes and a new one binds. The
 * light answers what [juice] makes a show of.
 * Every touch on the screen arrives here, the ones on the HUD's tension zone and pick pad
 * included; [touch] decides which are the bench's and which move the camera.
 *
 * Everything Filament owns lives here and dies with the composition. Once the model binds,
 * [host] gets the lock's geometry and drives the rig through its frame loop.
 */
@OptIn(ExperimentalSceneViewApi::class)
@Composable
fun BenchScene(
  host: BenchSceneHost,
  lock: LockModel,
  modelInfo: GlbInfo?,
  preset: CameraPreset,
  presetResetKey: Int,
  contentPadding: PaddingValues,
  meter: FrameMeter,
  touch: BenchTouchHandler,
  juice: BenchJuice,
  modifier: Modifier = Modifier,
) {
  val engine = rememberEngine()
  val modelLoader = rememberModelLoader(engine)
  val environmentLoader = rememberEnvironmentLoader(engine)
  val view = rememberView(engine)
  val renderer = rememberRenderer(engine)
  val collisionSystem = rememberCollisionSystem(view)
  val invalidator = rememberRenderInvalidator()

  val cameraNode = rememberCameraNode(engine) {
    position = preset.eye
    lookAt(preset.target)
    near = 0.02f
    far = 40f
  }
  // Configured once, not in rememberMainLightNode's `apply`: that block re-runs on every
  // recomposition and each light write asks SceneView for a frame, which would keep an
  // otherwise parked scene rendering.
  val keyLight = rememberMainLightNode(engine)
  LaunchedEffect(keyLight) {
    keyLight.updateShadowOptions {
      mapSize = 2048
      // The lock is under two units across: keep the shadow map on it.
      shadowFar = 6f
      shadowNearHint = 0.2f
      shadowFarHint = 6f
    }
  }
  val lights = remember(keyLight, invalidator) { BenchLights(keyLight) { invalidator.requestRender() } }
  val studio = rememberHDREnvironment(environmentLoader, AssetPaths.STUDIO_ENVIRONMENT, createSkybox = false)
  val neutral = rememberEnvironment(environmentLoader)

  val manipulator = rememberCameraManipulator(
    orbitHomePosition = preset.eye,
    targetPosition = preset.target,
    key = presetResetKey,
  )

  // The rig is bound to one model's nodes: a new lock starts without one.
  var rig by remember(lock) { mutableStateOf<LockRig?>(null) }
  // The same lock again, upside down under the bench top: the polished top is blended over it, so
  // it shows through as a reflection. It takes every pose the real one does.
  var mirrorRig by remember(lock) { mutableStateOf<LockRig?>(null) }
  var reflection by remember(lock) { mutableStateOf<ModelNode?>(null) }
  // Fresh from its file a model shows its solid and its ghosted housing at once: it stays out of
  // sight until the rig has posed it.
  var posed by remember(lock) { mutableStateOf(false) }

  // A tap on the 3D view that is not a thumb zone's: if it lands on the shackle, tell the host.
  val tapPadPx = with(LocalDensity.current) { SHACKLE_TAP_PAD.toPx() }
  LaunchedEffect(touch, cameraNode, tapPadPx) {
    touch.router.onSceneTap = tap@{ x, y ->
      val box = rig?.shackleTapBox() ?: return@tap
      val viewport = cameraNode.viewport ?: return@tap
      // A corner behind the camera has no place on screen.
      val corners = box.corners().mapNotNull { c -> cameraNode.worldToView(Float3(c[0], c[1], c[2]))?.let { it.x to it.y } }
      if (corners.isEmpty()) return@tap
      val rect = screenRectAround(corners, viewport.width.toFloat(), viewport.height.toFloat(), tapPadPx)
      if (rect.contains(x, y)) host.onShackleTapped()
    }
  }

  val governor = remember { FrameGovernor() }
  var tier by remember { mutableStateOf(governor.tier) }
  // Frames that reached the screen since the lock bound, up to WARM_FRAMES.
  val shown = remember { mutableIntStateOf(0) }

  SceneView(
    modifier = modifier,
    engine = engine,
    modelLoader = modelLoader,
    environmentLoader = environmentLoader,
    view = view,
    renderer = renderer,
    renderInvalidator = invalidator,
    // The model is authored around the plug axis and the rig poses it in those coordinates.
    autoCenterContent = false,
    // Frame the lock in what the HUD leaves visible, without resizing the surface.
    contentPadding = contentPadding,
    environment = studio ?: neutral,
    mainLightNode = keyLight,
    fillLightNode = null,
    cameraNode = cameraNode,
    collisionSystem = collisionSystem,
    cameraManipulator = manipulator,
    onTouchEvent = { event, _ -> touch.handle(event) },
    onFrame = { nanos ->
      meter.onFrame()
      if (shown.intValue < WARM_FRAMES) shown.intValue++
      if (governor.onFrame(nanos)) tier = governor.tier
      // From under the bench there is no top to see it in.
      reflection?.let { node ->
        val seen = posed && cameraNode.worldPosition.y > BENCH_TOP_Y
        if (node.isVisible != seen) node.isVisible = seen
      }
    },
  ) {
    BenchStage(modelLoader, AssetPaths.STAGE, onRing = {
      lights.ring = it
      lights.applyRing()
    })
    LightNode(
      type = LightManager.Type.POINT,
      apply = {
        intensity(0f)
        falloff(LAMP_REACH)
      },
      nodeApply = { lights.lamp = this },
    )
    // Keyed, so nothing of one lock's model is carried over into the next one's.
    key(lock) {
      val pair = rememberModelInstances(modelLoader, AssetPaths.model(lock), count = 2)
      if (pair.size == 2) {
        val (instance, reflected) = pair
        val holder = remember(instance) { arrayOfNulls<ModelNode>(2) }
        ModelNode(modelInstance = instance, autoAnimate = false, isVisible = posed, apply = { holder[0] = this })
        ModelNode(
          modelInstance = reflected,
          autoAnimate = false,
          isVisible = posed,
          position = Position(y = 2f * BENCH_TOP_Y),
          scale = Scale(1f, -1f, 1f),
          apply = {
            // It does take shadows: that keeps it on the shaders the real lock compiles anyway, and
            // compiling is most of what a cold start waits for.
            isShadowCaster = false
            setPriority(REFLECTION_PRIORITY)
            holder[1] = this
            reflection = this
          },
        )
        modelInfo?.let { info ->
          LaunchedEffect(instance, info) {
            val node = holder[0] ?: return@LaunchedEffect
            val mirror = holder[1] ?: return@LaunchedEffect
            runCatching { LockRig(node, info) to LockRig(mirror, info) }
              .onSuccess { (real, reflected) ->
                rig = real
                mirrorRig = reflected
                host.onModelBound(real.geometry)
              }
              .onFailure {
                Log.e(TAG, "could not bind the lock model", it)
                posed = true
                host.onModelFailed(it.message ?: it.toString())
              }
          }
        }
      }
    }
  }

  rig?.let { live ->
    LaunchedEffect(live, host) {
      host.runFrameLoop({ withFrameNanos { it } }) { pose, pins ->
        // A material write goes straight into Filament, where SceneView cannot see it.
        val changed = live.apply(pose, pins)
        val mirrored = mirrorRig?.apply(pose, pins) == true
        if (changed || mirrored) invalidator.requestRender()
        posed = true
        lights.onOpenness((pose.shackleLift / live.geometry.shackleTravel).coerceIn(0f, 1f), BenchColors.Brass)
      }
    }
  }

  LaunchedEffect(lights, studio) { lights.studio = studio?.indirectLight }
  LaunchedEffect(lights, rig) {
    // As the last lock leaves, so the next is never seen in the light it left behind.
    lights.poise()
    if (rig == null) return@LaunchedEffect
    // A cold start binds the lock long before the driver has its shaders ready, and the entrance
    // would play to a black screen. SceneView reports a frame only once it has been presented.
    shown.intValue = 0
    while (shown.intValue < WARM_FRAMES) {
      invalidator.requestRender()
      withFrameNanos { }
    }
    lights.arrive()
  }
  // The room answers what the HUD shows and nothing else: the juice has already left out whatever
  // a blind tier or hints-off hides.
  LaunchedEffect(lights, juice, rig) {
    val geometry = rig?.geometry ?: return@LaunchedEffect
    launch { snapshotFlow { juice.flash.value }.collect { lights.onFlash(juice.flashColor, it) } }
    launch {
      snapshotFlow { juice.padBurst.intValue }.drop(1).collectLatest {
        geometry.pinZ.getOrNull(juice.burstPin)?.let { z -> lights.glint(Position(LAMP_X, geometry.shearY, z), BenchColors.Set) }
      }
    }
    launch {
      snapshotFlow { juice.opened.intValue }.drop(1).collectLatest {
        lights.celebrate(Position(LAMP_X, geometry.shearY, 0f), BenchColors.Brass)
      }
    }
  }
  PhoneTiltEffect { lights.tilt = it }

  // View and renderer tweaks go after the SceneView call: it writes its own from effects of its
  // own, and later effects win.
  LaunchedEffect(view, renderer, tier) {
    view.applyBenchLook(tier)
    renderer.clearOptions = renderer.clearOptions.apply {
      clear = true
      clearColor = CLEAR_COLOR
    }
    invalidator.requestRender()
  }
  DisposableEffect(engine, view) {
    val stock = view.colorGrading
    val grading = benchGrading(engine)
    view.colorGrading = grading
    onDispose {
      view.colorGrading = stock
      engine.destroyColorGrading(grading)
    }
  }
}
