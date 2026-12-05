package com.lockpicking.bench.ui.lesson

import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.lesson.LessonSnag
import com.lockpicking.bench.domain.lesson.LessonStep
import com.lockpicking.bench.ui.bench.BenchUiState
import com.lockpicking.bench.ui.bench.HudPart
import com.lockpicking.bench.ui.bench.LessonUiState
import com.lockpicking.bench.ui.bench.reportBounds
import com.lockpicking.bench.ui.components.BenchButton
import com.lockpicking.bench.ui.components.BenchToggle
import com.lockpicking.bench.ui.components.Panel
import com.lockpicking.bench.ui.components.arrive
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchShapes
import com.lockpicking.bench.ui.theme.BenchType

private val SwapWidth = 132.dp
private val LeaveWidth = 96.dp
private val EndCardWidth = 480.dp
private const val PULSE_MILLIS = 700
private const val PULSE_LOW = 0.2f
private const val PULSE_HIGH = 0.9f

/** The thumb zone the lesson is talking about, to draw the eye there, or null for neither. */
val LessonUiState.focus: HudPart?
  get() = when {
    finished -> null

    // Every snag is put right with the wrench.
    snag != null -> HudPart.Wrench

    step == LessonStep.Tension -> HudPart.Wrench

    step == LessonStep.Finish -> null

    else -> HudPart.Pick
  }

/** What the coach card says: what has gone wrong if anything has, otherwise what to do next. */
@StringRes
internal fun LessonUiState.line(): Int = when (snag) {
  LessonSnag.Overset -> R.string.lesson_snag_overset

  LessonSnag.Dropped -> R.string.lesson_snag_dropped

  LessonSnag.Seized -> R.string.lesson_snag_seized

  null -> when (step) {
    LessonStep.Tension -> R.string.lesson_step_tension
    LessonStep.Probe -> R.string.lesson_step_probe
    LessonStep.FindBinding -> R.string.lesson_step_find
    LessonStep.SetPin -> R.string.lesson_step_set
    LessonStep.Finish -> R.string.lesson_step_finish
  }
}

/** What a step says instead once it has gone a while with nothing happening, or null. */
@StringRes
internal fun LessonUiState.nudge(): Int? = if (!stuck || snag != null) {
  null
} else {
  when (step) {
    LessonStep.Tension -> R.string.lesson_stuck_tension
    LessonStep.Probe -> R.string.lesson_stuck_probe
    LessonStep.FindBinding -> R.string.lesson_stuck_find
    LessonStep.SetPin -> R.string.lesson_stuck_set
    LessonStep.Finish -> R.string.lesson_stuck_finish
  }
}

/**
 * The top of the lesson: the coach card, which hand does what, and the way out. The card
 * names the zones, never a thumb, because the hands can be swapped.
 */
@Composable
fun RowScope.LessonTopBar(state: BenchUiState, lesson: LessonUiState, onSwapHands: () -> Unit, onLeave: () -> Unit) {
  CoachCard(lesson, Modifier.weight(1f).padding(end = 12.dp))
  Row(Modifier.padding(start = 8.dp).width(SwapWidth)) {
    BenchToggle(stringResource(R.string.control_swap), state.swapHands, icon = R.drawable.ic_control_swap, onClick = onSwapHands)
  }
  Row(Modifier.padding(start = 8.dp).width(LeaveWidth)) {
    BenchButton(stringResource(R.string.lesson_leave), onClick = onLeave)
  }
}

/**
 * One line where it fits: the step's number, then what to do. A step gone quiet for a while says
 * its second line instead of the first, so the card never grows down over the thumb zones.
 */
@Composable
private fun CoachCard(lesson: LessonUiState, modifier: Modifier = Modifier) {
  Panel(modifier) {
    Row(
      Modifier.padding(horizontal = 14.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val number = if (lesson.finished) LessonStep.entries.size else lesson.step.ordinal + 1
      Text(
        stringResource(R.string.lesson_progress, number, LessonStep.entries.size),
        style = BenchType.Label,
        color = BenchColors.Brass,
        modifier = Modifier.padding(top = 2.dp),
      )
      val line = when {
        lesson.finished -> R.string.lesson_done_short
        else -> lesson.nudge() ?: lesson.line()
      }
      Text(
        stringResource(line),
        style = BenchType.Readout,
        color = if (lesson.snag != null && !lesson.finished) BenchColors.Fault else BenchColors.Text,
      )
    }
  }
}

/** Over the bench once the lesson's lock is open: where to go from here. */
@Composable
fun BoxScope.LessonOverlays(
  lesson: LessonUiState,
  onTrainer: () -> Unit,
  onGame: () -> Unit,
  onDone: () -> Unit,
  onPlaced: (HudPart, Rect) -> Unit,
) {
  if (lesson.finished) {
    Panel(
      Modifier
        .align(Alignment.BottomCenter)
        .width(EndCardWidth)
        .arrive()
        .reportBounds { onPlaced(HudPart.Results, it) },
    ) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.lesson_done_title), style = BenchType.Headline, color = BenchColors.Brass)
        Text(stringResource(R.string.lesson_done_body), style = BenchType.Readout, color = BenchColors.Text)
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BenchButton(stringResource(R.string.lesson_try_trainer), selected = true, onClick = onTrainer)
          BenchButton(stringResource(R.string.lesson_play_game), onClick = onGame)
          BenchButton(stringResource(R.string.lesson_done), onClick = onDone)
        }
      }
    }
  }
  DisposableEffect(lesson.finished) { onDispose { onPlaced(HudPart.Results, Rect.Zero) } }
}

/** A brass outline that breathes around a thumb zone the lesson wants looked at. Draw phase only. */
fun Modifier.focusPulse(on: Boolean): Modifier = if (!on) {
  this
} else {
  composed {
    val pulse = rememberInfiniteTransition(label = "focus").animateFloat(
      initialValue = PULSE_LOW,
      targetValue = PULSE_HIGH,
      animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
      label = "focus",
    )
    drawWithContent {
      drawContent()
      val outline = BenchShapes.Panel.createOutline(size, layoutDirection, this)
      drawOutline(outline, BenchColors.Brass.copy(alpha = pulse.value), style = Stroke(2.dp.toPx()))
    }
  }
}
