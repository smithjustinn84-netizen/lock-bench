package com.lockpicking.bench.ui.bench.scene

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.google.android.filament.Colors
import com.google.android.filament.IndirectLight
import com.google.android.filament.MaterialInstance
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.node.LightNode
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import io.github.sceneview.math.Color as LinearColor

/** The key light, lux and kelvin: warm, against the cool strips in the studio. */
private const val KEY_LUX = 36_000f
private const val KEY_KELVIN = 4_600f

/** High, from the cutaway side, so the pins throw shadows down their chambers. */
private val KeyDirection = Direction(-0.62f, -1.0f, -0.48f)

/** The studio's brightness, lux. */
private const val STUDIO_LUX = 34_000f

// Putting a lock on the bench: the studio swings round into place while its lights come up.
private const val ARRIVE_FROM_DEGREES = -80f
private const val ARRIVE_FROM_LEVEL = 0.12f
private const val ARRIVE_MILLIS = 1_700
private const val LIGHTS_UP_MILLIS = 900
private val ArriveEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

// Opening one: a full turn of the studio, so every highlight runs right round the metal, and a flare.
private const val FULL_TURN = 360f
private const val OPEN_TURN_MILLIS = 2_600
private const val OPEN_FLARE_MILLIS = 1_500
private const val OPEN_FLARE = 60_000f

private const val SET_GLINT_MILLIS = 620
private const val SET_GLINT = 14_000f

/** How brightly the brass ring glows, against a white of 1, at a full flash and while a lock stands open. */
private const val RING_FLASH = 3.2f
private const val RING_OPEN = 0.9f

/**
 * Everything about the light that moves. It is most of what makes the metal look like metal: a
 * highlight sliding across a surface says polished in a way no still can.
 *
 * Nothing here runs by itself. Each animation is started by something happening on the bench and
 * ends, so the scene still parks; and each write goes straight into Filament, which SceneView
 * cannot see, so it asks for the frame that shows it through [requestRender].
 */
internal class BenchLights(private val key: LightNode, private val requestRender: () -> Unit) {
  private val turn = Animatable(ARRIVE_FROM_DEGREES)
  private val level = Animatable(ARRIVE_FROM_LEVEL)
  private val flare = Animatable(0f)
  private val rotation = FloatArray(ROTATION_SIZE)

  /** The studio environment's light, once it has loaded. */
  var studio: IndirectLight? = null
    set(value) {
      field = value
      applyStudio()
    }

  /** The small lamp that lights up a pin as it sets, and the lock from inside as it opens. */
  var lamp: LightNode? = null

  /** The bench ring's material. */
  var ring: MaterialInstance? = null

  /** How far the phone's tilt has turned the studio, degrees. */
  var tilt = 0f
    set(value) {
      field = value
      applyStudio()
    }

  private var ringFlash = Color.Black
  private var ringFlashLevel = 0f
  private var openGlow = 0f

  init {
    key.lightDirection = KeyDirection
    val warm = Colors.cct(KEY_KELVIN, null)
    key.color = LinearColor(warm[0], warm[1], warm[2], 1f)
  }

  /** A lock is about to land on the bench: the studio goes to where [arrive] swings it from. */
  suspend fun poise() {
    turn.snapTo(ARRIVE_FROM_DEGREES)
    applyStudio()
  }

  /** A lock has landed on the bench. */
  suspend fun arrive() = coroutineScope {
    launch {
      turn.animateTo(0f, tween(ARRIVE_MILLIS, easing = ArriveEasing)) { applyStudio() }
    }
    launch { level.animateTo(1f, tween(LIGHTS_UP_MILLIS, easing = FastOutSlowInEasing)) { applyStudio() } }
  }

  /** The lock came open: a flare of [color] at [position], inside it, and the lights go round once. */
  suspend fun celebrate(position: Position, color: Color) = coroutineScope {
    launch { glint(position, color, OPEN_FLARE, OPEN_FLARE_MILLIS) }
    launch {
      turn.animateTo(FULL_TURN, tween(OPEN_TURN_MILLIS, easing = FastOutSlowInEasing)) { applyStudio() }
      // The same place, a turn on.
      turn.snapTo(0f)
    }
  }

  /** A pin set at [position]. */
  suspend fun glint(position: Position, color: Color) = glint(position, color, SET_GLINT, SET_GLINT_MILLIS)

  private suspend fun glint(position: Position, color: Color, strength: Float, millis: Int) {
    val lamp = lamp ?: return
    lamp.position = position
    lamp.color = color.linear()
    flare.snapTo(1f)
    try {
      flare.animateTo(0f, tween(millis, easing = LinearOutSlowInEasing)) { lamp.intensity = strength * value }
    } finally {
      lamp.intensity = 0f
    }
  }

  /** The HUD's edge flash, [color] at [strength] 0..1, picked up by the ring in the bench. */
  fun onFlash(color: Color, strength: Float) {
    ringFlash = color
    ringFlashLevel = strength
    applyRing()
  }

  /** The ring stays lit while a lock stands open: [amount] is 0 shut, 1 with the shackle clear. */
  fun onOpenness(amount: Float, color: Color) {
    if (amount == openGlow) return
    openGlow = amount
    openColor = color
    applyRing()
  }

  private var openColor = Color.Black

  fun applyRing() {
    val ring = ring ?: return
    val flash = ringFlash.linear()
    val open = openColor.linear()
    val f = RING_FLASH * ringFlashLevel
    val o = RING_OPEN * openGlow
    ring.setParameter("emissiveFactor", max(flash.x * f, open.x * o), max(flash.y * f, open.y * o), max(flash.z * f, open.z * o))
    requestRender()
  }

  private fun applyStudio() {
    key.intensity = KEY_LUX * level.value
    studio?.let {
      it.intensity = STUDIO_LUX * level.value
      yaw(turn.value + tilt, rotation)
      it.setRotation(rotation)
    }
    requestRender()
  }

  companion object {
    private const val ROTATION_SIZE = 9

    /** A column-major turn about Y by [degrees], into [out]. */
    @Suppress("MagicNumber")
    private fun yaw(degrees: Float, out: FloatArray) {
      val a = Math.toRadians(degrees.toDouble())
      val c = cos(a).toFloat()
      val s = sin(a).toFloat()
      out.fill(0f)
      out[0] = c
      out[2] = -s
      out[4] = 1f
      out[6] = s
      out[8] = c
    }

    private fun Color.linear(): LinearColor = convert(ColorSpaces.LinearSrgb).let { LinearColor(it.red, it.green, it.blue, 1f) }
  }
}
