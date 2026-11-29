package com.lockpicking.bench.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.ui.theme.BenchBrushes
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchShapes
import kotlinx.coroutines.launch

/** How far a panel rises as it arrives, and how long its fade takes. */
private val ArriveRise = 18.dp
private const val ARRIVE_FADE_MILLIS = 180
private const val BRUSHED_GRAIN_ALPHA = 0.055f
private const val BOTTOM_LIP_ALPHA = 0.45f

/**
 * A bevelled brushed-gunmetal panel: lit from above, a gradient edge, ultra-subtle horizontal
 * anodized micro-grain, and machined top/bottom chamfer lips.
 */
@Composable
fun Panel(
  modifier: Modifier = Modifier,
  contentAlignment: Alignment = Alignment.TopStart,
  content: @Composable () -> Unit,
) {
  val grainBitmap = ImageBitmap.imageResource(R.drawable.tex_brushed_metal)
  val grainBrush = remember(grainBitmap) {
    ShaderBrush(ImageShader(grainBitmap, TileMode.Repeated, TileMode.Repeated))
  }
  Box(
    modifier
      .clip(BenchShapes.Panel)
      .background(BenchBrushes.Panel)
      .drawBehind {
        drawRect(brush = grainBrush, alpha = BRUSHED_GRAIN_ALPHA)
      }
      .border(1.dp, BenchBrushes.PanelEdge, BenchShapes.Panel)
      .drawWithContent {
        drawContent()
        val inset = 14.dp.toPx()
        val hair = 1.dp.toPx()
        val topY = 1.5.dp.toPx()
        val bottomY = size.height - 1.5.dp.toPx()
        drawLine(BenchColors.Bevel, Offset(inset, topY), Offset(size.width - inset, topY), strokeWidth = hair)
        drawLine(
          Color.Black.copy(alpha = BOTTOM_LIP_ALPHA),
          Offset(inset, bottomY),
          Offset(size.width - inset, bottomY),
          strokeWidth = hair,
        )
      },
    contentAlignment = contentAlignment,
  ) { content() }
}

/**
 * Springs the node up into place and fades it in the first time it is composed: an entrance,
 * with no exit, so the node is laid out where it lands from the first frame and anything that
 * measures it sees its final bounds. The rise is a layer transform inside this modifier.
 */
fun Modifier.arrive(rise: Dp = ArriveRise): Modifier = composed {
  val progress = remember { Animatable(0f) }
  val fade = remember { Animatable(0f) }
  LaunchedEffect(Unit) {
    launch { fade.animateTo(1f, tween(ARRIVE_FADE_MILLIS)) }
    progress.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
  }
  graphicsLayer {
    alpha = fade.value
    translationY = (1f - progress.value) * rise.toPx()
    val s = ARRIVE_SCALE + (1f - ARRIVE_SCALE) * progress.value
    scaleX = s
    scaleY = s
  }
}

private const val ARRIVE_SCALE = 0.94f
