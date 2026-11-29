package com.lockpicking.bench.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.components.Panel
import com.lockpicking.bench.ui.components.Vignette
import com.lockpicking.bench.ui.components.arrive
import com.lockpicking.bench.ui.components.crest
import com.lockpicking.bench.ui.components.thumbnail
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchShapes
import com.lockpicking.bench.ui.theme.BenchType

private val LockArtSize = 64.dp
private val CrestArtSize = 48.dp

/**
 * Where the app opens: the two things there are to do. The sandbox is the open bench, for
 * learning with everything on show; the game is picking blind against the clock.
 */
@Composable
fun HomeScreen(onSandbox: () -> Unit, onGame: () -> Unit, modifier: Modifier = Modifier) {
  Box(modifier.fillMaxSize().background(BenchColors.Ink)) {
    Vignette()
    Column(
      Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(stringResource(R.string.bench_title), style = BenchType.Label, color = BenchColors.Dim)
      Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ModeCard(
          title = stringResource(R.string.home_sandbox),
          blurb = stringResource(R.string.home_sandbox_blurb),
          art = LockModel.entries.map { it.thumbnail },
          artSize = LockArtSize,
          onClick = onSandbox,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        ModeCard(
          title = stringResource(R.string.home_game),
          blurb = stringResource(R.string.home_game_blurb),
          art = GameTier.entries.map { it.crest },
          artSize = CrestArtSize,
          onClick = onGame,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
    }
  }
}

/** One of the two ways in: the whole panel is the button. */
@Composable
private fun ModeCard(
  title: String,
  blurb: String,
  @DrawableRes art: List<Int>,
  artSize: Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Panel(
    modifier
      .arrive()
      .clip(BenchShapes.Panel)
      .clickable(role = Role.Button, onClick = onClick),
  ) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = BenchType.Clock, color = BenchColors.Brass)
      Text(blurb, style = BenchType.Readout, color = BenchColors.Text)
      Row(
        Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        art.forEach {
          Image(painterResource(it), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(artSize))
        }
      }
    }
  }
}
