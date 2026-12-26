package com.lockpicking.bench.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.ui.components.BenchButton
import com.lockpicking.bench.ui.components.Panel
import com.lockpicking.bench.ui.components.Vignette
import com.lockpicking.bench.ui.components.arrive
import com.lockpicking.bench.ui.components.crest
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchShapes
import com.lockpicking.bench.ui.theme.BenchType

private val CrestSize = 40.dp
private val LearnAgainWidth = 150.dp

/** Until the lesson is done its card is the widest: it is where a new player should start. */
private const val LEARN_WEIGHT = 1.2f

/** How far the camera seems to push in on a card's art while a finger is on it. */
private const val PRESSED_ZOOM = 1.05f

/** Dark enough behind a card's words to read them over any art, and gone by the middle of the card. */
private val WordsShade = Brush.verticalGradient(0f to Color(0xE60A0C10), 0.34f to Color(0xB30A0C10), 0.62f to Color.Transparent)

/** On a wide card the words keep to the left and the locks stand to the right, in full light. */
private val WideWordsShade = Brush.horizontalGradient(0f to Color(0xE60A0C10), 0.3f to Color(0xB30A0C10), 0.6f to Color.Transparent)
private val WideWordsWidth = 196.dp

/**
 * Where the app opens: the things there are to do. The lesson opens a first lock one step at a
 * time; the sandbox is the open bench, for learning with everything on show; the game is
 * picking blind against the clock. Until the lesson is done ([lessonDone]) it comes first, as
 * a card of its own; after that it is a key by the title.
 */
@Composable
fun HomeScreen(
  onSandbox: () -> Unit,
  onGame: () -> Unit,
  onLearn: () -> Unit,
  lessonDone: Boolean,
  modifier: Modifier = Modifier,
) {
  Box(modifier.fillMaxSize().background(BenchColors.Ink)) {
    Vignette()
    Column(
      Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.bench_title), style = BenchType.Label, color = BenchColors.Dim, modifier = Modifier.weight(1f))
        if (lessonDone) {
          Row(Modifier.width(LearnAgainWidth)) {
            BenchButton(stringResource(R.string.home_learn_again), onClick = onLearn)
          }
        }
      }
      Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!lessonDone) {
          ModeCard(
            title = stringResource(R.string.home_learn),
            blurb = stringResource(R.string.home_learn_blurb),
            art = R.drawable.home_learn,
            onClick = onLearn,
            modifier = Modifier.weight(LEARN_WEIGHT).fillMaxHeight(),
          )
        }
        ModeCard(
          title = stringResource(R.string.home_sandbox),
          blurb = stringResource(R.string.home_sandbox_blurb),
          art = if (lessonDone) R.drawable.home_sandbox_wide else R.drawable.home_sandbox,
          wide = lessonDone,
          onClick = onSandbox,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        ModeCard(
          title = stringResource(R.string.home_game),
          blurb = stringResource(R.string.home_game_blurb),
          art = if (lessonDone) R.drawable.home_game_wide else R.drawable.home_game,
          wide = lessonDone,
          crests = GameTier.entries.map { it.crest },
          onClick = onGame,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
    }
  }
}

/** One of the ways in: a window on the bench, and the whole of it is the button. */
@Composable
private fun ModeCard(
  title: String,
  blurb: String,
  @DrawableRes art: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  wide: Boolean = false,
  @DrawableRes crests: List<Int> = emptyList(),
) {
  val touch = remember { MutableInteractionSource() }
  val pressed by touch.collectIsPressedAsState()
  val zoom by animateFloatAsState(if (pressed) PRESSED_ZOOM else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "zoom")
  Panel(
    modifier
      .arrive()
      .clip(BenchShapes.Panel)
      .clickable(interactionSource = touch, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
  ) {
    Image(
      painterResource(art),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      alignment = Alignment.BottomEnd,
      modifier = Modifier.fillMaxSize().graphicsLayer {
        scaleX = zoom
        scaleY = zoom
      },
    )
    Spacer(Modifier.fillMaxSize().background(if (wide) WideWordsShade else WordsShade))
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = BenchType.Clock, color = BenchColors.Brass)
      Text(
        blurb,
        style = BenchType.Readout,
        color = BenchColors.Text,
        modifier = if (wide) Modifier.width(WideWordsWidth) else Modifier,
      )
      Row(
        Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        crests.forEach {
          Image(painterResource(it), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(CrestSize))
        }
      }
    }
  }
}
