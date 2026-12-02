package com.lockpicking.bench.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockpicking.bench.R
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchShapes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Which mechanical concept a blueprint diagram in [GuidePanel] illustrates. */
enum class GuideDiagram {
  Parts,
  Shear,
  Binding,
  Tension,
  Spool,
  Mushroom,
  Serrated,
  Rake,
}

private val CalloutStyle = TextStyle(
  fontFamily = FontFamily.Monospace,
  fontSize = 8.5.sp,
  letterSpacing = 0.8.sp,
  fontWeight = FontWeight.Bold,
)

private val HousingFill = Color(0xFF13171F)
private val PlugFill = Color(0xFF1B212B)
private val BoreBrush = Brush.verticalGradient(listOf(Color(0xFF0A0C0F), Color(0xFF10141A)))

private const val SHEEN_ALPHA = 0.30f
private const val SHEEN_LEFT = 0.18f
private const val SHEEN_WIDTH = 0.16f
private const val SPRING_TURNS = 5
private const val SPRING_HALF_WIDTH = 0.34f
private const val KEY_TIP_HALF_WIDTH = 0.18f
private const val KEY_TIP_TAPER = 0.24f
private const val KEY_TIP_MAX_TAPER = 0.65f
private const val SPOOL_FLANGE_RATIO = 0.24f
private const val SPOOL_WAIST_INSET = 0.24f
private const val MUSHROOM_CAP_RATIO = 0.2f
private const val MUSHROOM_HEAD_RATIO = 0.1f
private const val MUSHROOM_REST_SHIFT = 0.35f
private const val MUSHROOM_CREEP_LIFT = 0.35f
private const val SERRATION_NICK = 0.22f
private const val SERRATION_COUNT = 3
private const val SERRATION_PITCH = 0.16f
private const val SHEAR_GLOW_ALPHA = 0.28f
private const val SHEAR_DASH_BRASS = 0.35f
private const val ARROW_HEAD_SPREAD = 0.6f

private const val SHEAR_LOOP_MS = 4600
private const val TENSION_LOOP_MS = 4800
private const val SPOOL_LOOP_MS = 5200
private const val SERRATED_LOOP_MS = 4800
private const val RAKE_LOOP_MS = 4000

/**
 * Framed mechanical blueprint diagram rendered in Compose Canvas with the exact same visual
 * language as [PickPad]: bronze coil springs, brushed nickel drivers (standard, spool, mushroom, serrated),
 * tapered brass key pins, and a dashed shear line that turns emerald when clear.
 */
@Composable
fun GuideBlueprint(diagram: GuideDiagram, modifier: Modifier = Modifier) {
  Box(
    modifier
      .clip(BenchShapes.Control)
      .background(BenchColors.Ink)
      .border(1.dp, BenchColors.Hairline, BenchShapes.Control),
  ) {
    when (diagram) {
      GuideDiagram.Parts -> PartsBlueprint(Modifier.fillMaxSize())
      GuideDiagram.Shear -> ShearBlueprint(Modifier.fillMaxSize())
      GuideDiagram.Binding -> BindingBlueprint(Modifier.fillMaxSize())
      GuideDiagram.Tension -> TensionBlueprint(Modifier.fillMaxSize())
      GuideDiagram.Spool -> SpoolBlueprint(DriverProfile.Spool, Modifier.fillMaxSize())
      GuideDiagram.Mushroom -> SpoolBlueprint(DriverProfile.Mushroom, Modifier.fillMaxSize())
      GuideDiagram.Serrated -> SerratedBlueprint(Modifier.fillMaxSize())
      GuideDiagram.Rake -> RakeBlueprint(Modifier.fillMaxSize())
    }
  }
}

@Composable
private fun rememberLoopPhase(durationMillis: Int, label: String): Float {
  val transition = rememberInfiniteTransition(label = label)
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = durationMillis, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "${label}Phase",
  )
  return phase
}

/** 1. Single chamber cross-section with crisp callouts for spring, driver, shear line, and key pin. */
@Composable
private fun PartsBlueprint(modifier: Modifier) {
  val measurer = rememberTextMeasurer()
  val springText = stringResource(R.string.diagram_spring)
  val driverText = stringResource(R.string.diagram_driver)
  val shearText = stringResource(R.string.diagram_shear)
  val keyPinText = stringResource(R.string.diagram_key_pin)
  val labels = remember(measurer, springText, driverText, shearText, keyPinText) {
    PartsLabels(
      spring = measurer.measure(springText, CalloutStyle.copy(color = BenchColors.Bronze)),
      driver = measurer.measure(driverText, CalloutStyle.copy(color = BenchColors.NickelLight)),
      shear = measurer.measure(shearText, CalloutStyle.copy(color = BenchColors.Brass)),
      keyPin = measurer.measure(keyPinText, CalloutStyle.copy(color = BenchColors.BrassLight)),
    )
  }

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val shearY = h * 0.54f
    val topY = h * 0.08f
    val bottomY = h * 0.90f
    val cx = w * 0.27f
    val pinW = w * 0.115f
    val boreW = pinW + 6.dp.toPx()

    // Housing (upper) and plug (lower) blocks around the chamber.
    drawHousingAndPlug(left = w * 0.06f, right = w * 0.48f, topY = topY, shearY = shearY, bottomY = bottomY)
    drawBore(cx = cx, boreW = boreW, topY = topY + 2.dp.toPx(), bottomY = bottomY - 2.dp.toPx())

    val springTop = topY + 3.dp.toPx()
    val driverTop = h * 0.36f
    val driverBottom = h * 0.63f
    val keyTop = driverBottom + 1.5.dp.toPx()
    val keyBottom = h * 0.87f

    drawBlueprintSpring(cx = cx, top = springTop, bottom = driverTop, pinW = pinW)
    drawBlueprintDriver(
      left = cx - pinW / 2f,
      top = driverTop,
      bottom = driverBottom,
      pinW = pinW,
      color = BenchColors.Nickel,
    )
    drawBlueprintKeyPin(cx = cx, top = keyTop, bottom = keyBottom, pinW = pinW, color = BenchColors.Brass)
    drawBlueprintShearLine(startX = w * 0.04f, endX = w * 0.50f, y = shearY, cleared = false)

    // Leader lines & callouts on the right half.
    // Keep the driver's label a full label clear of the shear label just below it, while still pointing at the driver.
    val driverLabelY = (shearY - (labels.shear.size.height + labels.driver.size.height) / 2f - 4.dp.toPx())
      .coerceIn(driverTop + 2.dp.toPx(), driverTop + (driverBottom - driverTop) * 0.30f)
    val column = CalloutColumn(leaderEndX = w * 0.56f, textX = w * 0.60f)
    drawCallout(
      anchorX = cx + pinW * 0.48f,
      y = (springTop + driverTop) * 0.5f,
      column = column,
      dotColor = BenchColors.Bronze,
      label = labels.spring,
    )
    drawCallout(
      anchorX = cx + pinW * 0.56f,
      y = driverLabelY,
      column = column,
      dotColor = BenchColors.NickelLight,
      label = labels.driver,
    )
    drawCallout(
      anchorX = w * 0.50f,
      y = shearY,
      column = column,
      dotColor = BenchColors.Brass,
      label = labels.shear,
    )
    drawCallout(
      anchorX = cx + pinW * 0.56f,
      y = (keyTop + keyBottom) * 0.5f,
      column = column,
      dotColor = BenchColors.BrassLight,
      label = labels.keyPin,
    )
  }
}

private class PartsLabels(
  val spring: TextLayoutResult,
  val driver: TextLayoutResult,
  val shear: TextLayoutResult,
  val keyPin: TextLayoutResult,
)

/** 2. Four pin stacks lifted cleanly so every key/driver split aligns on the glowing emerald shear line. */
@Composable
private fun ShearBlueprint(modifier: Modifier) {
  val phase = rememberLoopPhase(SHEAR_LOOP_MS, "shear")
  val measurer = rememberTextMeasurer()
  val setText = stringResource(R.string.diagram_set)
  val setLabel = remember(measurer, setText) {
    measurer.measure(setText, CalloutStyle.copy(color = BenchColors.Set))
  }

  // Smooth lift: rest -> raise evenly to shear -> hold aligned -> ease back.
  val lift = when {
    phase < 0.14f -> 0f
    phase < 0.50f -> smoothStep((phase - 0.14f) / 0.36f)
    phase < 0.86f -> 1f
    else -> 1f - smoothStep((phase - 0.86f) / 0.14f)
  }
  val cleared = lift > 0.96f
  val keyRatios = remember { floatArrayOf(0.24f, 0.33f, 0.19f, 0.28f) }

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val topY = h * 0.09f
    val shearY = h * 0.51f
    val restY = h * 0.86f
    val driverH = h * 0.21f
    val pinW = w * 0.082f
    val boreW = pinW + 4.dp.toPx()

    drawHousingAndPlug(left = w * 0.05f, right = w * 0.82f, topY = topY, shearY = shearY, bottomY = h * 0.90f)

    for (i in keyRatios.indices) {
      val cx = w * (0.16f + i * 0.185f)
      drawBore(cx = cx, boreW = boreW, topY = topY + 2.dp.toPx(), bottomY = h * 0.88f)

      val keyLen = h * keyRatios[i]
      val targetBase = shearY + keyLen
      val travel = (restY - targetBase).coerceAtLeast(0f)
      val keyBottom = restY - travel * lift
      val keyTop = keyBottom - keyLen
      val driverBottom = keyTop - 1.5.dp.toPx()
      val driverTop = driverBottom - driverH

      drawBlueprintSpring(cx = cx, top = topY + 3.dp.toPx(), bottom = driverTop, pinW = pinW)
      drawBlueprintDriver(
        left = cx - pinW / 2f,
        top = driverTop,
        bottom = driverBottom,
        pinW = pinW,
        color = if (cleared) BenchColors.Set else BenchColors.Nickel,
      )
      drawBlueprintKeyPin(cx = cx, top = keyTop, bottom = keyBottom, pinW = pinW, color = BenchColors.Brass)
    }

    // Subtle bitted key outline rising to lift the pins.
    if (lift > 0.02f) {
      val bladePath = Path().apply {
        val baseY = h * 0.93f
        moveTo(w * 0.03f, baseY)
        for (i in keyRatios.indices) {
          val cx = w * (0.16f + i * 0.185f)
          val keyLen = h * keyRatios[i]
          val targetBase = shearY + keyLen
          val travel = (restY - targetBase).coerceAtLeast(0f)
          val tipY = restY - travel * lift + 1.dp.toPx()
          lineTo(cx - pinW * 0.7f, (tipY + baseY) * 0.5f)
          lineTo(cx, tipY)
          lineTo(cx + pinW * 0.7f, (tipY + baseY) * 0.5f)
        }
        lineTo(w * 0.80f, baseY)
      }
      drawPath(
        bladePath,
        color = BenchColors.BrassDeep.copy(alpha = 0.65f * lift),
        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }

    drawBlueprintShearLine(startX = w * 0.04f, endX = w * 0.83f, y = shearY, cleared = cleared)

    // Plug-turn arc indicator on the right when all pins align.
    val arcCenter = Offset(w * 0.91f, h * 0.56f)
    val arcR = h * 0.18f
    val arcColor = if (cleared) BenchColors.Set else BenchColors.Hairline
    drawArc(
      color = arcColor,
      startAngle = -75f,
      sweepAngle = 125f,
      useCenter = false,
      topLeft = Offset(arcCenter.x - arcR, arcCenter.y - arcR),
      size = Size(arcR * 2f, arcR * 2f),
      style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
    )
    // Arrowhead at the bottom-right end of the arc (angle = 50 deg).
    val endRad = (50.0 * PI / 180.0)
    val tip = Offset(arcCenter.x + (cos(endRad) * arcR).toFloat(), arcCenter.y + (sin(endRad) * arcR).toFloat())
    drawArrowHead(tip = tip, dirX = -0.76f, dirY = 0.65f, headLen = 4.5.dp.toPx(), color = arcColor)

    if (cleared) {
      drawText(
        setLabel,
        topLeft = Offset(w * 0.91f - setLabel.size.width / 2f, h * 0.22f),
      )
    }
  }
}

/** 3. Top-down schematic of 4 slightly misaligned bores showing one driver pin binding under torque. */
@Composable
private fun BindingBlueprint(modifier: Modifier) {
  val measurer = rememberTextMeasurer()
  val torqueText = stringResource(R.string.diagram_torque)
  val bindText = stringResource(R.string.diagram_bind)
  val torqueLabel = remember(measurer, torqueText) {
    measurer.measure(torqueText, CalloutStyle.copy(color = BenchColors.Brass))
  }
  val bindLabel = remember(measurer, bindText) {
    measurer.measure(bindText, CalloutStyle.copy(color = BenchColors.Fault))
  }

  // Microscopic bore offsets (vertical) — Pin 2 sits highest so it catches first under downward torque.
  val boreOffsets = remember { floatArrayOf(0.014f, -0.028f, 0.010f, 0.022f) }

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val cy = h * 0.48f
    val boreR = w * 0.068f
    val pinR = boreR * 0.66f

    // Top-down housing strip.
    drawRoundRect(
      color = HousingFill,
      topLeft = Offset(w * 0.20f, h * 0.16f),
      size = Size(w * 0.74f, h * 0.64f),
      cornerRadius = CornerRadius(8.dp.toPx()),
    )
    drawRoundRect(
      color = BenchColors.Hairline,
      topLeft = Offset(w * 0.20f, h * 0.16f),
      size = Size(w * 0.74f, h * 0.64f),
      cornerRadius = CornerRadius(8.dp.toPx()),
      style = Stroke(width = 1.dp.toPx()),
    )

    // Torque arrow on the left pushing the plug downward.
    val arrowX = w * 0.10f
    drawArrow(
      start = Offset(arrowX, h * 0.24f),
      end = Offset(arrowX, h * 0.72f),
      color = BenchColors.Brass,
      strokeWidth = 1.8.dp.toPx(),
    )
    drawText(
      torqueLabel,
      topLeft = Offset((arrowX - torqueLabel.size.width / 2f).coerceAtLeast(3.dp.toPx()), h * 0.08f),
    )

    val plugShiftY = h * 0.055f
    for (i in boreOffsets.indices) {
      val cx = w * (0.30f + i * 0.18f)
      val boreCy = cy + h * boreOffsets[i]
      val isBinding = i == 1

      // Bore hole.
      drawCircle(color = BenchColors.Ink, radius = boreR, center = Offset(cx, boreCy))
      drawCircle(
        color = if (isBinding) BenchColors.Brass else BenchColors.Hairline,
        radius = boreR,
        center = Offset(cx, boreCy),
        style = Stroke(width = if (isBinding) 1.5.dp.toPx() else 1.dp.toPx()),
      )

      // Driver pin inside bore (pushed down by plug torque; binding pin touches bottom wall hard).
      val maxDrop = boreR - pinR
      val pinCy = if (isBinding) boreCy + maxDrop else (cy + plugShiftY).coerceIn(boreCy - maxDrop, boreCy + maxDrop - 2.dp.toPx())
      drawCircle(
        color = if (isBinding) BenchColors.Brass else BenchColors.Nickel.copy(alpha = 0.65f),
        radius = pinR,
        center = Offset(cx, pinCy),
      )

      if (isBinding) {
        // Highlight the contact arc where the binding pin wedges against the chamber wall.
        drawArc(
          color = BenchColors.Fault,
          startAngle = 52f,
          sweepAngle = 76f,
          useCenter = false,
          topLeft = Offset(cx - boreR, boreCy - boreR),
          size = Size(boreR * 2f, boreR * 2f),
          style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )
        drawText(
          bindLabel,
          topLeft = Offset(cx - bindLabel.size.width / 2f, h * 0.83f),
        )
      }
    }
  }
}

/** 4. Animated tension & overset recovery: key pin crosses shear line (OVERSET) -> EASE OFF -> SET. */
@Composable
private fun TensionBlueprint(modifier: Modifier) {
  val phase = rememberLoopPhase(TENSION_LOOP_MS, "tension")
  val measurer = rememberTextMeasurer()
  val oversetText = stringResource(R.string.diagram_overset)
  val easeText = stringResource(R.string.diagram_ease_off)
  val setText = stringResource(R.string.diagram_set)
  val labels = remember(measurer, oversetText, easeText, setText) {
    TensionLabels(
      overset = measurer.measure(oversetText, CalloutStyle.copy(color = BenchColors.Fault)),
      easeOff = measurer.measure(easeText, CalloutStyle.copy(color = BenchColors.Brass)),
      set = measurer.measure(setText, CalloutStyle.copy(color = BenchColors.Set)),
    )
  }

  // 0.00..0.34: Overset (key pin pushed past shear line under heavy tension).
  // 0.34..0.64: Ease off (tension lightens, key pin slips cleanly back down below shear line).
  // 0.64..0.90: Set (driver stays caught above shear, key pin clear below).
  // 0.90..1.00: Smooth return.
  val oversetAmount: Float
  val torqueLevel: Float
  val isOverset: Boolean
  val isEasing: Boolean
  val isSet: Boolean
  when {
    phase < 0.34f -> {
      oversetAmount = 1f
      torqueLevel = 0.86f
      isOverset = true
      isEasing = false
      isSet = false
    }

    phase < 0.64f -> {
      val t = smoothStep((phase - 0.34f) / 0.30f)
      oversetAmount = 1f - t
      torqueLevel = 0.86f - 0.52f * t
      isOverset = false
      isEasing = true
      isSet = false
    }

    phase < 0.90f -> {
      oversetAmount = 0f
      torqueLevel = 0.34f
      isOverset = false
      isEasing = false
      isSet = true
    }

    else -> {
      val t = smoothStep((phase - 0.90f) / 0.10f)
      oversetAmount = t
      torqueLevel = 0.34f + 0.52f * t
      isOverset = t > 0.5f
      isEasing = false
      isSet = false
    }
  }

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val topY = h * 0.08f
    val shearY = h * 0.52f
    val bottomY = h * 0.91f
    val cx = w * 0.30f
    val pinW = w * 0.135f
    val boreW = pinW + 6.dp.toPx()

    drawHousingAndPlug(left = w * 0.06f, right = w * 0.54f, topY = topY, shearY = shearY, bottomY = bottomY)
    drawBore(cx = cx, boreW = boreW, topY = topY + 2.dp.toPx(), bottomY = bottomY - 2.dp.toPx())

    val driverH = h * 0.24f
    val keyH = h * 0.28f
    val extraRise = h * 0.13f * oversetAmount
    // When overset, key pin's top crosses above shearY; when eased, it drops back cleanly below shearY.
    val keyTop = shearY + 2.dp.toPx() - extraRise
    val keyBottom = (keyTop + keyH).coerceAtMost(bottomY - 2.dp.toPx())
    val driverBottom = (shearY - 1.5.dp.toPx() - extraRise).coerceAtLeast(topY + driverH + 8.dp.toPx())
    val driverTop = driverBottom - driverH

    val driverColor = when {
      isOverset -> BenchColors.Fault
      isSet -> BenchColors.Set
      else -> BenchColors.Nickel
    }
    val keyColor = if (isOverset) BenchColors.Fault else BenchColors.Brass

    drawBlueprintSpring(cx = cx, top = topY + 3.dp.toPx(), bottom = driverTop, pinW = pinW)
    drawBlueprintDriver(left = cx - pinW / 2f, top = driverTop, bottom = driverBottom, pinW = pinW, color = driverColor)
    drawBlueprintKeyPin(cx = cx, top = keyTop, bottom = keyBottom, pinW = pinW, color = keyColor)
    drawBlueprintShearLine(startX = w * 0.04f, endX = w * 0.56f, y = shearY, cleared = isSet)

    // Mini wrench tension gauge on the right illustrating easing off from heavy -> light.
    val barX = w * 0.62f
    val barW = 10.dp.toPx()
    val barTop = h * 0.22f
    val barH = h * 0.62f
    drawRoundRect(BenchColors.Hairline.copy(alpha = 0.35f), Offset(barX, barTop), Size(barW, barH), CornerRadius(3.dp.toPx()))
    drawRect(BenchColors.Set.copy(alpha = 0.30f), Offset(barX, barTop + barH * 0.18f), Size(barW, barH * 0.26f))
    drawRect(BenchColors.Fault.copy(alpha = 0.32f), Offset(barX, barTop + barH * 0.72f), Size(barW, barH * 0.28f))
    val thumbY = barTop + barH * torqueLevel
    val thumbColor = when {
      isOverset -> BenchColors.Fault
      isSet -> BenchColors.Set
      else -> BenchColors.Brass
    }
    drawRoundRect(
      thumbColor,
      Offset(barX - 1.dp.toPx(), thumbY - 3.dp.toPx()),
      Size(barW + 2.dp.toPx(), 6.dp.toPx()),
      CornerRadius(2.dp.toPx()),
    )

    val labelX = barX + barW + 8.dp.toPx()
    val activeLabel = when {
      isOverset -> labels.overset
      isEasing -> labels.easeOff
      else -> labels.set
    }
    drawText(activeLabel, topLeft = Offset(labelX, h * 0.34f))
    if (isEasing) {
      drawArrow(
        start = Offset(labelX + 12.dp.toPx(), h * 0.76f),
        end = Offset(labelX + 12.dp.toPx(), h * 0.54f),
        color = BenchColors.Set,
        strokeWidth = 1.8.dp.toPx(),
      )
    }
  }
}

private class TensionLabels(
  val overset: TextLayoutResult,
  val easeOff: TextLayoutResult,
  val set: TextLayoutResult,
)

/**
 * 5. Animated spool or mushroom driver pin: false set -> pick lift + plug counter-rotation -> set.
 * A spool's plug is in as far as it goes at once; a mushroom's creeps in as the pin is lifted.
 */
@Composable
private fun SpoolBlueprint(profile: DriverProfile, modifier: Modifier) {
  val creeps = profile == DriverProfile.Mushroom
  val restShift = if (creeps) MUSHROOM_REST_SHIFT else 1f
  val creepLift = if (creeps) MUSHROOM_CREEP_LIFT else 0f
  val phase = rememberLoopPhase(SPOOL_LOOP_MS, "spool")
  val measurer = rememberTextMeasurer()
  val falseSetText = stringResource(R.string.diagram_false_set)
  val counterText = stringResource(R.string.diagram_counter_rotate)
  val setText = stringResource(R.string.diagram_set)
  val labels = remember(measurer, falseSetText, counterText, setText) {
    SpoolLabels(
      falseSet = measurer.measure(falseSetText, CalloutStyle.copy(color = BenchColors.Brass)),
      counter = measurer.measure(counterText, CalloutStyle.copy(color = BenchColors.Set)),
      set = measurer.measure(setText, CalloutStyle.copy(color = BenchColors.Set)),
    )
  }

  // Phase segments:
  // 0.00..0.28: False set (plug shifted right, spool waist caught on shear line).
  // 0.28..0.68: Hook lifts key pin -> plug counter-rotates left until bottom lip clears shear.
  // 0.68..0.90: Set (driver snaps emerald above shear line, plug creeps right).
  // 0.90..1.00: Smooth return.
  val liftProgress: Float
  val plugShift: Float
  val isCounterRotating: Boolean
  val isSet: Boolean
  when {
    phase < 0.28f -> {
      val t = smoothStep(phase / 0.28f)
      liftProgress = creepLift * t
      plugShift = restShift + (1f - restShift) * t
      isCounterRotating = false
      isSet = false
    }

    phase < 0.68f -> {
      val t = smoothStep((phase - 0.28f) / 0.40f)
      liftProgress = creepLift + (1f - creepLift) * t
      plugShift = 1f - t
      isCounterRotating = true
      isSet = false
    }

    phase < 0.90f -> {
      liftProgress = 1f
      plugShift = 0.28f
      isCounterRotating = false
      isSet = true
    }

    else -> {
      val t = smoothStep((phase - 0.90f) / 0.10f)
      liftProgress = 1f - t
      plugShift = 0.28f + (restShift - 0.28f) * t
      isCounterRotating = false
      isSet = false
    }
  }

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val topY = h * 0.08f
    val shearY = h * 0.52f
    val bottomY = h * 0.91f
    val cx = w * 0.29f
    val pinW = w * 0.135f
    val boreW = pinW + 6.dp.toPx()
    val shiftPx = plugShift * pinW * 0.26f

    // Upper housing (stationary) + lower plug (shifts right in false set, left on counter-rotation).
    drawRoundRect(HousingFill, Offset(w * 0.06f, topY), Size(w * 0.46f, shearY - topY - 1.dp.toPx()), CornerRadius(4.dp.toPx()))
    drawRoundRect(
      PlugFill,
      Offset(w * 0.06f + shiftPx, shearY + 1.dp.toPx()),
      Size(w * 0.46f, bottomY - shearY - 1.dp.toPx()),
      CornerRadius(4.dp.toPx()),
    )

    // Upper and lower bores offset by plugShift.
    drawBore(cx = cx, boreW = boreW, topY = topY + 2.dp.toPx(), bottomY = shearY)
    drawBore(cx = cx + shiftPx, boreW = boreW, topY = shearY, bottomY = bottomY - 2.dp.toPx())

    val driverH = h * 0.30f
    // In false set, the waist straddles shearY; lifting pushes the bottom flange cleanly above shearY.
    val falseSetBottom = shearY + driverH * 0.48f
    val setBottom = shearY - 1.5.dp.toPx()
    val driverBottom = falseSetBottom + (setBottom - falseSetBottom) * liftProgress
    val driverTop = driverBottom - driverH
    val keyH = h * 0.25f
    val keyTop = if (isSet) shearY + 4.dp.toPx() else driverBottom + 1.5.dp.toPx()
    val keyBottom = (keyTop + keyH).coerceAtMost(bottomY - 2.dp.toPx())

    drawBlueprintSpring(cx = cx, top = topY + 3.dp.toPx(), bottom = driverTop, pinW = pinW)
    drawBlueprintDriver(
      left = cx - pinW / 2f + shiftPx * 0.35f,
      top = driverTop,
      bottom = driverBottom,
      pinW = pinW,
      color = if (isSet) BenchColors.Set else BenchColors.Nickel,
      profile = profile,
    )
    drawBlueprintKeyPin(cx = cx + shiftPx, top = keyTop, bottom = keyBottom, pinW = pinW, color = BenchColors.Brass)
    drawBlueprintShearLine(startX = w * 0.04f, endX = w * 0.56f, y = shearY, cleared = isSet)

    // Right-hand status readout + directional plug arrow.
    val infoX = w * 0.60f
    val activeLabel = when {
      isSet -> labels.set
      isCounterRotating -> labels.counter
      else -> labels.falseSet
    }
    drawText(activeLabel, topLeft = Offset(infoX, h * 0.24f))

    val arrowY = h * 0.64f
    val arrowStart = Offset(infoX, arrowY)
    val arrowEnd = Offset(w * 0.92f, arrowY)
    if (isCounterRotating) {
      // Counter-rotation: plug turns back LEFT.
      drawArrow(start = arrowEnd, end = arrowStart, color = BenchColors.Set, strokeWidth = 2.dp.toPx())
      // Small upward lift arrow beside the key pin.
      drawArrow(
        start = Offset(w * 0.11f, h * 0.84f),
        end = Offset(w * 0.11f, h * 0.60f),
        color = BenchColors.Brass,
        strokeWidth = 1.6.dp.toPx(),
      )
    } else if (!isSet) {
      // False set: plug hangs RIGHT under torque.
      drawArrow(start = arrowStart, end = arrowEnd, color = BenchColors.Brass, strokeWidth = 1.8.dp.toPx())
    } else {
      drawArrow(start = arrowStart, end = arrowEnd, color = BenchColors.Set, strokeWidth = 1.8.dp.toPx())
    }
  }
}

private class SpoolLabels(
  val falseSet: TextLayoutResult,
  val counter: TextLayoutResult,
  val set: TextLayoutResult,
)

/** 5. Animated serrated driver pin: catches on lower grooves ("CLICK") before clearing to "SET". */
@Composable
private fun SerratedBlueprint(modifier: Modifier) {
  val phase = rememberLoopPhase(SERRATED_LOOP_MS, "serrated")
  val measurer = rememberTextMeasurer()
  val clickText = stringResource(R.string.diagram_click)
  val setText = stringResource(R.string.diagram_set)
  val clickLabel = remember(measurer, clickText) {
    measurer.measure(clickText, CalloutStyle.copy(color = BenchColors.Fault))
  }
  val setLabel = remember(measurer, setText) {
    measurer.measure(setText, CalloutStyle.copy(color = BenchColors.Set))
  }

  // Step through 2 serration catches, then lift to true shear line set.
  val liftProgress: Float
  val caught: Boolean
  val isSet: Boolean
  when {
    phase < 0.28f -> {
      liftProgress = 0.25f
      caught = true
      isSet = false
    }

    phase < 0.38f -> {
      val t = smoothStep((phase - 0.28f) / 0.10f)
      liftProgress = 0.25f + 0.30f * t
      caught = false
      isSet = false
    }

    phase < 0.62f -> {
      liftProgress = 0.55f
      caught = true
      isSet = false
    }

    phase < 0.72f -> {
      val t = smoothStep((phase - 0.62f) / 0.10f)
      liftProgress = 0.55f + 0.45f * t
      caught = false
      isSet = false
    }

    phase < 0.92f -> {
      liftProgress = 1f
      caught = false
      isSet = true
    }

    else -> {
      val t = smoothStep((phase - 0.92f) / 0.08f)
      liftProgress = 1f - 0.75f * t
      caught = false
      isSet = false
    }
  }

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val topY = h * 0.08f
    val shearY = h * 0.52f
    val bottomY = h * 0.91f
    val cx = w * 0.30f
    val pinW = w * 0.135f
    val boreW = pinW + 6.dp.toPx()

    drawHousingAndPlug(left = w * 0.06f, right = w * 0.54f, topY = topY, shearY = shearY, bottomY = bottomY)
    drawBore(cx = cx, boreW = boreW, topY = topY + 2.dp.toPx(), bottomY = bottomY - 2.dp.toPx())

    val driverH = h * 0.30f
    val startBottom = shearY + driverH * 0.58f
    val endBottom = shearY - 1.5.dp.toPx()
    val driverBottom = startBottom + (endBottom - startBottom) * liftProgress
    val driverTop = driverBottom - driverH
    val keyH = h * 0.24f
    val keyTop = if (isSet) shearY + 3.dp.toPx() else driverBottom + 1.5.dp.toPx()
    val keyBottom = (keyTop + keyH).coerceAtMost(bottomY - 2.dp.toPx())

    drawBlueprintSpring(cx = cx, top = topY + 3.dp.toPx(), bottom = driverTop, pinW = pinW)
    drawBlueprintDriver(
      left = cx - pinW / 2f,
      top = driverTop,
      bottom = driverBottom,
      pinW = pinW,
      color = if (isSet) BenchColors.Set else BenchColors.Nickel,
      profile = DriverProfile.Serrated,
    )
    drawBlueprintKeyPin(cx = cx, top = keyTop, bottom = keyBottom, pinW = pinW, color = BenchColors.Brass)
    drawBlueprintShearLine(startX = w * 0.04f, endX = w * 0.56f, y = shearY, cleared = isSet)

    val infoX = w * 0.62f
    if (caught) {
      // Coral catch dot right on the shear-line lip where the serration hooks.
      drawCircle(color = BenchColors.Fault.copy(alpha = 0.28f), radius = 6.dp.toPx(), center = Offset(cx + pinW / 2f, shearY))
      drawCircle(color = BenchColors.Fault, radius = 2.6.dp.toPx(), center = Offset(cx + pinW / 2f, shearY))
      drawText(clickLabel, topLeft = Offset(infoX, shearY - clickLabel.size.height / 2f))
    } else if (isSet) {
      drawText(setLabel, topLeft = Offset(infoX, shearY - setLabel.size.height / 2f))
    }

    // Subtle upward lift arrow on the left showing light continuous lifting.
    drawArrow(
      start = Offset(w * 0.12f, h * 0.80f),
      end = Offset(w * 0.12f, h * 0.58f),
      color = BenchColors.Brass.copy(alpha = if (isSet) 0.35f else 0.9f),
      strokeWidth = 1.6.dp.toPx(),
    )
  }
}

/** 6. Animated Bogota wave rake scrubbing horizontally under 4 pin stacks. */
@Composable
private fun RakeBlueprint(modifier: Modifier) {
  val phase = rememberLoopPhase(RAKE_LOOP_MS, "rake")
  val keyRatios = remember { floatArrayOf(0.22f, 0.28f, 0.20f, 0.26f) }

  // Scrub back and forth smoothly twice per cycle.
  val scrub = sin(phase * 2f * PI.toFloat())
  val rakeLeadX = 0.72f + scrub * 0.13f

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val topY = h * 0.08f
    val shearY = h * 0.48f
    val restY = h * 0.77f
    val driverH = h * 0.19f
    val pinW = w * 0.082f
    val boreW = pinW + 4.dp.toPx()

    drawHousingAndPlug(left = w * 0.06f, right = w * 0.94f, topY = topY, shearY = shearY, bottomY = h * 0.81f)

    // True 3-peak Bogota wave profile: height(xNorm) in [0..1].
    fun waveHeight(xNorm: Float): Float {
      val pitch = 0.17f
      var peak = 0f
      for (k in 0..2) {
        val center = rakeLeadX - k * pitch
        val dist = (xNorm - center) / (pitch * 0.36f)
        peak = maxOf(peak, exp(-dist * dist))
      }
      return peak
    }

    for (i in keyRatios.indices) {
      val cxNorm = 0.21f + i * 0.195f
      val cx = w * cxNorm
      drawBore(cx = cx, boreW = boreW, topY = topY + 2.dp.toPx(), bottomY = h * 0.79f)

      val keyLen = h * keyRatios[i]
      val targetBase = shearY + keyLen
      val maxLift = (restY - targetBase).coerceAtLeast(0f)
      val bump = waveHeight(cxNorm)
      // Plain pins bounce up as humps pass; pins 1 & 3 latch near shear once passed.
      val pinSet = (i == 0 || i == 2) && phase in 0.22f..0.88f
      val liftFraction = if (pinSet) 1f else (bump * 0.92f).coerceIn(0f, 1f)

      val keyBottom = restY - maxLift * liftFraction
      val keyTop = keyBottom - keyLen
      val driverBottom = if (pinSet) shearY - 1.5.dp.toPx() else keyTop - 1.5.dp.toPx()
      val driverTop = driverBottom - driverH

      drawBlueprintSpring(cx = cx, top = topY + 3.dp.toPx(), bottom = driverTop, pinW = pinW)
      drawBlueprintDriver(
        left = cx - pinW / 2f,
        top = driverTop,
        bottom = driverBottom,
        pinW = pinW,
        color = if (pinSet) BenchColors.Set else BenchColors.Nickel,
      )
      drawBlueprintKeyPin(cx = cx, top = keyTop, bottom = keyBottom, pinW = pinW, color = BenchColors.Brass)
    }

    drawBlueprintShearLine(startX = w * 0.04f, endX = w * 0.96f, y = shearY, cleared = false)

    // Draw the Bogota wave rake blade smoothly underneath the key pins.
    val bladeY = h * 0.83f
    val amp = h * 0.11f
    val rakePath = Path().apply {
      val startX = 0.04f
      val endX = (rakeLeadX + 0.06f).coerceAtMost(0.95f)
      val steps = 48
      moveTo(w * startX, bladeY)
      for (s in 0..steps) {
        val xNorm = startX + (endX - startX) * (s.toFloat() / steps)
        val y = bladeY - amp * waveHeight(xNorm)
        lineTo(w * xNorm, y)
      }
    }
    drawPath(
      rakePath,
      color = BenchColors.NickelLight,
      style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    // Double-headed horizontal scrub motion arrow along the bottom.
    val scrubY = h * 0.92f
    drawLine(BenchColors.Brass, Offset(w * 0.34f, scrubY), Offset(w * 0.66f, scrubY), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
    drawArrowHead(tip = Offset(w * 0.33f, scrubY), dirX = -1f, dirY = 0f, headLen = 4.dp.toPx(), color = BenchColors.Brass)
    drawArrowHead(tip = Offset(w * 0.67f, scrubY), dirX = 1f, dirY = 0f, headLen = 4.dp.toPx(), color = BenchColors.Brass)
  }
}

// ----------------------------------------------------------------------------- Shared Blueprint Primitives

private fun DrawScope.drawHousingAndPlug(left: Float, right: Float, topY: Float, shearY: Float, bottomY: Float) {
  val width = right - left
  val r = CornerRadius(4.dp.toPx())
  drawRoundRect(HousingFill, Offset(left, topY), Size(width, shearY - topY - 1.dp.toPx()), r)
  drawRoundRect(PlugFill, Offset(left, shearY + 1.dp.toPx()), Size(width, bottomY - shearY - 1.dp.toPx()), r)
}

private fun DrawScope.drawBore(cx: Float, boreW: Float, topY: Float, bottomY: Float) {
  drawRoundRect(
    brush = BoreBrush,
    topLeft = Offset(cx - boreW / 2f, topY),
    size = Size(boreW, (bottomY - topY).coerceAtLeast(1f)),
    cornerRadius = CornerRadius(2.dp.toPx()),
  )
}

private fun DrawScope.drawBlueprintSpring(cx: Float, top: Float, bottom: Float, pinW: Float) {
  if (bottom <= top + 2f) return
  val halfW = pinW * SPRING_HALF_WIDTH
  val step = (bottom - top) / (SPRING_TURNS * 2)
  val path = Path().apply {
    moveTo(cx, top)
    for (k in 1..SPRING_TURNS * 2) {
      val x = cx + if (k % 2 == 1) halfW else -halfW
      lineTo(x, top + step * k - step / 2f)
    }
    lineTo(cx, bottom)
  }
  drawPath(
    path,
    color = BenchColors.Bronze,
    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}

/** The silhouette of a driver pin: plain, spool-waisted, mushroom-capped or serrated. */
private enum class DriverProfile { Standard, Spool, Mushroom, Serrated }

// A pin is a box (left, top, bottom, width) plus how it looks; splitting that up reads worse.
@Suppress("LongParameterList")
private fun DrawScope.drawBlueprintDriver(
  left: Float,
  top: Float,
  bottom: Float,
  pinW: Float,
  color: Color,
  profile: DriverProfile = DriverProfile.Standard,
) {
  val height = (bottom - top).coerceAtLeast(1f)
  drawRoundRect(color, Offset(left, top), Size(pinW, height), CornerRadius(1.5.dp.toPx()))
  drawCylinderSheen(left = left, top = top, height = height, pinW = pinW)

  if (profile == DriverProfile.Spool) {
    val flange = height * SPOOL_FLANGE_RATIO
    val inset = pinW * SPOOL_WAIST_INSET
    val waist = (height - 2f * flange).coerceAtLeast(1f)
    drawRect(BenchColors.Ink, Offset(left, top + flange), Size(inset, waist))
    drawRect(BenchColors.Ink, Offset(left + pinW - inset, top + flange), Size(inset, waist))
  }
  if (profile == DriverProfile.Mushroom) {
    val inset = pinW * SPOOL_WAIST_INSET
    val neck = bottom - height * MUSHROOM_CAP_RATIO
    val head = top + height * MUSHROOM_HEAD_RATIO
    val cut = Path()
    fun wedge(edge: Float, inward: Float) {
      cut.moveTo(edge, neck)
      cut.lineTo(edge + inward, neck)
      cut.lineTo(edge, head)
      cut.close()
    }
    wedge(left, inset)
    wedge(left + pinW, -inset)
    drawPath(cut, BenchColors.Ink)
  }
  if (profile == DriverProfile.Serrated) {
    val nick = pinW * SERRATION_NICK
    val stroke = 1.6.dp.toPx()
    val pitch = height * SERRATION_PITCH
    for (k in 1..SERRATION_COUNT) {
      val y = bottom - k * pitch
      drawLine(BenchColors.Ink, Offset(left, y), Offset(left + nick, y), strokeWidth = stroke)
      drawLine(BenchColors.Ink, Offset(left + pinW - nick, y), Offset(left + pinW, y), strokeWidth = stroke)
    }
  }
}

private fun DrawScope.drawBlueprintKeyPin(cx: Float, top: Float, bottom: Float, pinW: Float, color: Color) {
  val left = cx - pinW / 2f
  val height = (bottom - top).coerceAtLeast(2f)
  val taper = (height * KEY_TIP_TAPER).coerceAtMost(pinW * KEY_TIP_MAX_TAPER)
  val path = Path().apply {
    moveTo(cx - pinW * KEY_TIP_HALF_WIDTH, bottom)
    lineTo(cx + pinW * KEY_TIP_HALF_WIDTH, bottom)
    lineTo(left + pinW, bottom - taper)
    lineTo(left + pinW, top)
    lineTo(left, top)
    lineTo(left, bottom - taper)
    close()
  }
  drawPath(path, color)
  drawCylinderSheen(left = left, top = top, height = (height - taper).coerceAtLeast(1f), pinW = pinW)
}

private fun DrawScope.drawCylinderSheen(left: Float, top: Float, height: Float, pinW: Float) {
  if (height <= 2f) return
  drawRect(
    color = Color.White.copy(alpha = SHEEN_ALPHA),
    topLeft = Offset(left + pinW * SHEEN_LEFT, top + 1f),
    size = Size(pinW * SHEEN_WIDTH, height - 2f),
  )
}

private fun DrawScope.drawBlueprintShearLine(startX: Float, endX: Float, y: Float, cleared: Boolean) {
  if (cleared) {
    drawLine(
      color = BenchColors.Set.copy(alpha = SHEAR_GLOW_ALPHA),
      start = Offset(startX, y),
      end = Offset(endX, y),
      strokeWidth = 5.dp.toPx(),
      cap = StrokeCap.Round,
    )
  }
  drawLine(
    color = if (cleared) BenchColors.Set else lerp(BenchColors.Text, BenchColors.Brass, SHEAR_DASH_BRASS),
    start = Offset(startX, y),
    end = Offset(endX, y),
    strokeWidth = 1.4.dp.toPx(),
    pathEffect = if (cleared) null else PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
  )
}

/** Where callout leaders end and their labels start, shared by every callout in a diagram. */
private class CalloutColumn(val leaderEndX: Float, val textX: Float)

private fun DrawScope.drawCallout(
  anchorX: Float,
  y: Float,
  column: CalloutColumn,
  dotColor: Color,
  label: TextLayoutResult,
) {
  drawLine(BenchColors.Hairline, Offset(anchorX, y), Offset(column.leaderEndX, y), strokeWidth = 1.dp.toPx())
  drawCircle(dotColor, radius = 2.dp.toPx(), center = Offset(column.leaderEndX, y))
  drawText(label, topLeft = Offset(column.textX, y - label.size.height / 2f))
}

private fun DrawScope.drawArrow(start: Offset, end: Offset, color: Color, strokeWidth: Float) {
  drawLine(color, start, end, strokeWidth = strokeWidth, cap = StrokeCap.Round)
  val dx = end.x - start.x
  val dy = end.y - start.y
  val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
  drawArrowHead(tip = end, dirX = dx / len, dirY = dy / len, headLen = 5.dp.toPx(), color = color)
}

private fun DrawScope.drawArrowHead(tip: Offset, dirX: Float, dirY: Float, headLen: Float, color: Color) {
  val backX = tip.x - dirX * headLen
  val backY = tip.y - dirY * headLen
  val perpX = -dirY * headLen * ARROW_HEAD_SPREAD
  val perpY = dirX * headLen * ARROW_HEAD_SPREAD
  val path = Path().apply {
    moveTo(backX + perpX, backY + perpY)
    lineTo(tip.x, tip.y)
    lineTo(backX - perpX, backY - perpY)
  }
  drawPath(path, color = color, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Hermite ease, 3t² − 2t³: its coefficients are the curve, not tunables. */
@Suppress("MagicNumber")
private fun smoothStep(t: Float): Float {
  val c = t.coerceIn(0f, 1f)
  return c * c * (3f - 2f * c)
}
