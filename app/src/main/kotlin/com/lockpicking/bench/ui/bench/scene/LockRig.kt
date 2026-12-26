package com.lockpicking.bench.ui.bench.scene

import android.util.Log
import com.google.android.filament.MaterialInstance
import com.lockpicking.bench.data.glb.GlbInfo
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.bench.RakeProfile
import com.lockpicking.bench.domain.lock.LockReadout
import com.lockpicking.bench.domain.lock.PinSpec
import com.lockpicking.bench.domain.model.LockGeometry
import com.lockpicking.bench.domain.motion.RigPose
import com.lockpicking.bench.ui.bench.input.WorldBox
import dev.romainguy.kotlin.math.Float4
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.RenderableNode
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sign

/**
 * Binds the named nodes of a lock's .glb and poses them. Every lock on the bench is built to the
 * same node contract (see `tools/build_padlock.py`); they differ in how many stacks they have.
 *
 * The .glb is the source of truth for geometry: rest positions are captured from the nodes, and
 * the travel each part needs comes from the glTF `extras` the Blender script wrote. Nothing
 * here knows a dimension of the lock: what the rest of the app needs is handed out as [geometry].
 *
 * Lives and dies with the scene's Filament engine, so only the composition holds one.
 */
class LockRig(modelNode: ModelNode, glb: GlbInfo) {

  private val instance = modelNode.modelInstance

  /** The housing is authored twice over: solid, and as a blended ghost that can fade. */
  private val hasGhost = instance.materialVariantNames.size > GHOST_VARIANT

  init {
    // The ghost's materials are the ones that fade, so they are the ones captured below.
    if (hasGhost) instance.applyMaterialVariant(GHOST_VARIANT)
  }

  /** A node plus the local position it was authored at, so offsets never accumulate. */
  private class Part(val node: Node) {
    init {
      // SceneView keeps position / rotation / scale in a Kotlin-side cache that starts at
      // identity for a node wrapped around an existing glTF entity; only `transform` reads
      // Filament. Round-tripping the matrix seeds the cache, so the per-component setters
      // below compose with the authored pose instead of replacing it.
      node.transform = node.transform
    }

    // Copied component-wise: Float3 is mutable, and this must not alias the node's own state.
    val rest: Position = node.position.let { Position(it.x, it.y, it.z) }
    private val restRotation: Rotation = node.rotation.let { Rotation(it.x, it.y, it.z) }
    private var roll = 0f
    private var dx = 0f
    private var dy = 0f
    private var dz = 0f

    /**
     * Writes only on change: every transform write wakes SceneView's on-demand render loop,
     * and a settled lock should let it park.
     */
    fun offset(x: Float = 0f, y: Float = 0f, z: Float = 0f) {
      if (abs(x - dx) < EPS && abs(y - dy) < EPS && abs(z - dz) < EPS) return
      dx = x
      dy = y
      dz = z
      node.position = Position(rest.x + x, rest.y + y, rest.z + z)
    }

    /** Turns the part about its own Z by [degrees] from how it was authored. Writes only on change. */
    fun roll(degrees: Float) {
      if (abs(degrees - roll) < ROLL_EPS) return
      roll = degrees
      node.rotation = Rotation(restRotation.x, restRotation.y, restRotation.z + degrees)
    }
  }

  private val byName: Map<String, Node> =
    modelNode.nodes.mapNotNull { node -> node.name?.let { it to node } }.toMap()

  private val nodeNames: List<String> = byName.keys.sorted()

  /** The model has as many stacks as it has key pins, numbered from 1 with no gaps. */
  private val pinCount: Int = generateSequence(1) { it + 1 }.takeWhile { "KeyPin_$it" in byName }.count()

  init {
    require(pinCount > 0) { "the lock model has no pin stacks (found: $nodeNames)" }
  }

  private val body = part("Body_Cutaway")
  private val shackle = part("Shackle")
  private val plug = part("Core_Plug")
  private val wrench = part("TensionWrench")
  private val pick = part("HookPick")

  /** The rake, if the model has one. It is authored put away at the same spot as the hook. */
  private val rake: Part? = byName["RakePick"]?.let { Part(it) }
  private val keyPins = (1..pinCount).map { part("KeyPin_$it") }
  private val driverPins = (1..pinCount).map { part("DriverPin_$it") }
  private val springs = (1..pinCount).map { part("Spring_$it") }

  private val plugExtras = extras(plug.node)

  /** Height of the key pin tips at rest. */
  private val pinRestY: Float = plugExtras.optDouble("pin_rest_y", plug.rest.y.toDouble()).toFloat()
  private val pickFulcrumZ: Float = plugExtras.optDouble("pick_fulcrum_z", 0.135).toFloat()

  /** The lock's dimensions as the .glb authors them. */
  val geometry: LockGeometry = LockGeometry(
    pinSpecs = (0 until pinCount).map { i ->
      val driver = extras(driverPins[i].node)
      PinSpec(
        number = i + 1,
        liftToShear = extras(keyPins[i].node).getDouble("lift_to_shear").toFloat(),
        springRest = extras(springs[i].node).getDouble("rest_length").toFloat(),
        spool = driver.optBoolean("spool", false),
        serrated = driver.optBoolean("serrated", false),
        mushroom = driver.optBoolean("mushroom", false),
      )
    },
    // The plug sits at the origin, so plug-local Z is world Z.
    pinZ = keyPins.map { it.rest.z },
    pinNodeNames = (1..pinCount).map { "KeyPin_$it" },
    pinRestY = pinRestY,
    shearY = plugExtras.optDouble("shear_y", 0.07).toFloat(),
    chamberTop = plugExtras.optDouble("chamber_top", 0.25).toFloat(),
    driverLength = plugExtras.optDouble("driver_length", 0.06).toFloat(),
    openDegrees = plugExtras.optDouble("open_degrees", -90.0).toFloat(),
    shackleTravel = extras(shackle.node).optDouble("toe_engagement", 0.055).toFloat() + SHACKLE_CLEARANCE,
    // Where the pick waits when no pin is selected, as authored.
    pickParkedZ = pick.rest.z,
    pickParkedY = pick.rest.y,
    pickFulcrumZ = pickFulcrumZ,
    rake = rake?.let { extras(it.node) }?.let { profile ->
      val standard = RakeProfile.Standard
      RakeProfile(
        pitch = profile.optDouble("pitch", standard.pitch.toDouble()).toFloat(),
        depth = profile.optDouble("depth", standard.depth.toDouble()).toFloat(),
        peaks = profile.optInt("peaks", standard.peaks),
        shankDrop = profile.optDouble("shank_drop", standard.shankDrop.toDouble()).toFloat(),
      )
    },
  )

  /** Which way the plug turns to open. */
  private val plugSign = sign(geometry.openDegrees)

  private val bodyMaterials: List<Pair<MaterialInstance, FloatArray>> =
    (body.node as? RenderableNode)?.materialInstances.orEmpty().map { instance ->
      instance to (glb.baseColors[instance.name] ?: floatArrayOf(0.5f, 0.5f, 0.5f, 1f))
    }
  private var appliedAlpha = Float.NaN
  private var appliedPlug = Float.NaN
  private var appliedSwing = Float.NaN
  private var appliedPickPitch = Float.NaN
  private var appliedTool: Part? = null
  private val appliedSpring = FloatArray(pinCount) { Float.NaN }

  init {
    Log.i(TAG, "bound ${byName.size} nodes, $pinCount pin stacks: $nodeNames")
  }

  /**
   * Poses every part. Returns true if the housing material changed — a write straight into a
   * Filament MaterialInstance, which SceneView cannot see and the caller must invalidate for.
   */
  fun apply(pose: RigPose, pins: LockReadout): Boolean {
    val e = pose.explode
    // The shackle clears first, then the housing slides off sideways.
    val shackleOut = smooth(e / SHACKLE_OUT_BY)
    val bodyOut = smooth((e - BODY_OUT_FROM) / BODY_OUT_SPAN)

    body.offset(x = -0.42f * bodyOut)

    shackle.offset(y = pose.shackleLift + 0.20f * shackleOut)
    if (differs(appliedSwing, pose.shackleSwingDegrees)) {
      appliedSwing = pose.shackleSwingDegrees
      shackle.node.rotation = Rotation(y = pose.shackleSwingDegrees)
    }

    if (differs(appliedPlug, pose.plugDegrees)) {
      appliedPlug = pose.plugDegrees
      plug.node.rotation = Rotation(z = pose.plugDegrees)
    }

    for (i in 0 until pinCount) {
      // Key pins are children of the plug: their Y is the plug's, and they turn with it.
      val driverLift = pins.driverLift(i)
      keyPins[i].offset(y = pins.keyLift(i) + 0.05f * e)
      driverPins[i].offset(y = driverLift + 0.15f * e)
      // In a false set the plug carries the foot of a spool round with it and cocks it over.
      driverPins[i].roll(-plugSign * pins.driverTilt(i) * SPOOL_TILT_DEGREES)
      springs[i].offset(y = 0.24f * e)
      // The spring hangs from the top of the bible, so scaling Y squeezes it against the roof.
      val rest = pins.pin(i).springRest
      val squeeze = ((rest - driverLift) / rest).coerceIn(MIN_SPRING_SQUEEZE, 1f)
      if (differs(appliedSpring[i], squeeze)) {
        appliedSpring[i] = squeeze
        springs[i].node.scale = Scale(1f, squeeze, 1f)
      }
    }

    val wrenchVisible = pose.wrenchSeat > WRENCH_SHOWN_AT
    if (wrench.node.isVisible != wrenchVisible) wrench.node.isVisible = wrenchVisible
    wrench.offset(z = (1f - pose.wrenchSeat) * 0.10f + 0.14f * e)
    // The wrench is the plug's child and turns with it; under torque its handle springs on ahead.
    wrench.roll(pose.wrenchFlexDegrees)

    // Only the pick in hand is on the bench; a model with no rake keeps showing its hook.
    val inHand = if (pose.tool == PickTool.Rake && rake != null) rake else pick
    showIfInHand(pick, inHand)
    rake?.let { showIfInHand(it, inHand) }
    if (inHand !== appliedTool) {
      appliedTool = inHand
      appliedPickPitch = Float.NaN
    }
    val pickOut = PICK_EXPLODE * e
    inHand.offset(y = pose.pickY - inHand.rest.y, z = pose.pickZ - inHand.rest.z + pickOut)
    // The pick levers on the mouth of the keyway: as the tip rises the handle drops. The rake's
    // blade is the same lever, measured from where its lead peak just touches a pin at rest.
    val reach = pickFulcrumZ - pose.pickZ
    val rise = if (inHand === rake) pose.pickY - (pinRestY - RAKE_GAP) else pose.pickY - pinRestY
    val pitch = if (reach > MIN_LEVER_REACH) Math.toDegrees(atan2(rise, reach).toDouble()).toFloat() else 0f
    if (differs(appliedPickPitch, pitch)) {
      appliedPickPitch = pitch
      inHand.node.rotation = Rotation(x = pitch)
    }

    return applyBodyAlpha(pose.bodyAlpha)
  }

  /**
   * The part of the shackle a finger can reach, as a box in world space: the bow above the
   * housing, wherever it has lifted and swung to. Its legs run down inside the housing, and a
   * tap on the housing is not a tap on the shackle. Null if the nodes carry no bounds.
   */
  fun shackleTapBox(): WorldBox? {
    val shackleBox = worldBounds(shackle.node) ?: return null
    val housingTop = worldBounds(body.node)?.max?.get(1) ?: return shackleBox
    return shackleBox.above(housingTop)
  }

  private fun worldBounds(node: Node): WorldBox? {
    val box = (node as? RenderableNode)?.axisAlignedBoundingBox ?: return null
    val c = box.center
    val h = box.halfExtent
    val world = node.worldTransform
    val local = WorldBox(floatArrayOf(c[0] - h[0], c[1] - h[1], c[2] - h[2]), floatArrayOf(c[0] + h[0], c[1] + h[1], c[2] + h[2]))
    return WorldBox.around(
      local.corners().map { (world * Float4(it[0], it[1], it[2], 1f)).let { p -> floatArrayOf(p.x, p.y, p.z) } },
    )
  }

  private fun showIfInHand(tool: Part, inHand: Part) {
    val shown = tool === inHand
    if (tool.node.isVisible != shown) tool.node.isVisible = shown
  }

  private fun applyBodyAlpha(alpha: Float): Boolean {
    if (!differs(appliedAlpha, alpha)) return false
    appliedAlpha = alpha
    val solid = alpha > SOLID_ALPHA
    if (hasGhost) instance.applyMaterialVariant(if (solid) SOLID_VARIANT else GHOST_VARIANT)
    for ((instance, rgba) in bodyMaterials) {
      instance.setParameter("baseColorFactor", rgba[0], rgba[1], rgba[2], rgba[ALPHA_CHANNEL] * alpha)
      // The housing is authored as a blended material so it can fade. While it is solid it
      // must still write depth, or its own far faces would draw over its near ones.
      instance.setDepthWrite(solid)
    }
    return true
  }

  private fun part(name: String): Part =
    Part(byName[name] ?: error("the lock model has no node named '$name' (found: $nodeNames)"))

  private fun extras(node: Node): JSONObject =
    (node as? ModelNode.ChildNode)?.extras?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()

  companion object {
    private const val TAG = "LockRig"

    // The housing's material variants, in the order `tools/build_padlock.py` writes them.
    private const val SOLID_VARIANT = 0
    private const val GHOST_VARIANT = 1
    private const val EPS = 1e-5f
    private const val ROLL_EPS = 0.01f

    /** Daylight between the rake's lead peak and a pin at rest: PickMotion's PICK_GAP. */
    private const val RAKE_GAP = 0.002f

    /** How far a spool driver leans when the plug has turned fully into its waist. */
    private const val SPOOL_TILT_DEGREES = 5f

    /** Extra rise beyond the toe's engagement so the swing visibly clears the housing. */
    private const val SHACKLE_CLEARANCE = 0.022f

    // Exploded view, over explode 0..1: the shackle is out by SHACKLE_OUT_BY, and the housing
    // starts after BODY_OUT_FROM and takes the remaining BODY_OUT_SPAN.
    private const val SHACKLE_OUT_BY = 0.6f
    private const val BODY_OUT_FROM = 0.15f
    private const val BODY_OUT_SPAN = 0.85f

    /** How far the pick backs out of the keyway, fully exploded. */
    private const val PICK_EXPLODE = 0.20f

    /** A spring never draws shorter than this share of its rest length. */
    private const val MIN_SPRING_SQUEEZE = 0.25f

    /** The wrench is drawn once it is this far into the keyway. */
    private const val WRENCH_SHOWN_AT = 0.02f

    /** Closer to the fulcrum than this the pick's pitch is not worth solving for. */
    private const val MIN_LEVER_REACH = 0.02f

    /** Above this the housing is drawn as solid and writes depth. */
    private const val SOLID_ALPHA = 0.995f
    private const val ALPHA_CHANNEL = 3

    private fun differs(a: Float, b: Float) = a.isNaN() || abs(a - b) > EPS

    // Smoothstep, 3x² − 2x³: the coefficients are the curve, not tuning.
    @Suppress("MagicNumber")
    private fun smooth(t: Float): Float {
      val x = t.coerceIn(0f, 1f)
      return x * x * (3f - 2f * x)
    }
  }
}
