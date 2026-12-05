package com.lockpicking.bench.ui.game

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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.game.DailyShare
import com.lockpicking.bench.ui.bench.BenchUiState
import com.lockpicking.bench.ui.bench.GameUiState
import com.lockpicking.bench.ui.bench.HudPart
import com.lockpicking.bench.ui.bench.reportBounds
import com.lockpicking.bench.ui.components.BenchButton
import com.lockpicking.bench.ui.components.BenchToggle
import com.lockpicking.bench.ui.components.GameStatusBlock
import com.lockpicking.bench.ui.components.Panel
import com.lockpicking.bench.ui.components.ResultsCard
import com.lockpicking.bench.ui.components.arrive
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchType

private val ResultsWidth = 280.dp

/** The day's counted try has a third key, SHARE, and is widened for it before it can appear. */
private val DailyResultsWidth = 340.dp
private val ConfirmWidth = 300.dp
private val SwapWidth = 132.dp
private val GiveUpWidth = 96.dp

/**
 * The top of a game: the round's clock and tally, which hand does what, and the way out. None
 * of the sandbox's aids are here, switched off or otherwise.
 */
@Composable
fun RowScope.GameTopBar(
  state: BenchUiState,
  game: GameUiState,
  elapsedMillis: () -> Long,
  onSwapHands: () -> Unit,
  onGiveUp: () -> Unit,
) {
  GameStatusBlock(game, state.lock, state.setCount, state.pinCount, elapsedMillis, Modifier.weight(1f).padding(end = 12.dp))
  Row(Modifier.padding(start = 8.dp).width(SwapWidth)) {
    BenchToggle(stringResource(R.string.control_swap), state.swapHands, icon = R.drawable.ic_control_swap, onClick = onSwapHands)
  }
  // Once the lock is open there is nothing to give up: the results card has the way on.
  Row(Modifier.padding(start = 8.dp).width(GiveUpWidth)) {
    BenchButton(stringResource(R.string.control_give_up), enabled = game.result == null, onClick = onGiveUp)
  }
}

/** Over the bench in a game: the results once the lock is open, or the question before giving one up. */
@Composable
fun BoxScope.GameOverlays(
  game: GameUiState,
  confirmQuit: Boolean,
  onNextLock: () -> Unit,
  onQuit: () -> Unit,
  onKeepPicking: () -> Unit,
  onShare: (DailyShare) -> Unit,
  onPlaced: (HudPart, Rect) -> Unit,
) {
  val result = game.result
  if (result != null) {
    ResultsCard(
      result = result,
      unlocked = game.unlocked,
      daily = game.daily != null,
      dailyCounted = game.dailyCounted,
      keptMillis = game.bestMillis,
      onShare = game.dailyShare?.let { share -> { onShare(share) } },
      onNext = onNextLock,
      onQuit = onQuit,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .width(if (game.daily != null && game.dailyCounted == true) DailyResultsWidth else ResultsWidth)
        .reportBounds { onPlaced(HudPart.Results, it) },
    )
  }
  DisposableEffect(result != null) { onDispose { onPlaced(HudPart.Results, Rect.Zero) } }
  val asking = confirmQuit && result == null
  if (asking) {
    GiveUpCard(
      daily = game.daily != null && game.dailyCounted == true,
      onQuit = onQuit,
      onKeepPicking = onKeepPicking,
      modifier = Modifier
        .align(Alignment.Center)
        .width(ConfirmWidth)
        .reportBounds { onPlaced(HudPart.Confirm, it) },
    )
  }
  DisposableEffect(asking) { onDispose { onPlaced(HudPart.Confirm, Rect.Zero) } }
}

/**
 * Asked before a round is thrown away, and with it the day's one try if it is a [daily] lock's.
 * The clock runs on under it.
 */
@Composable
private fun GiveUpCard(daily: Boolean, onQuit: () -> Unit, onKeepPicking: () -> Unit, modifier: Modifier = Modifier) {
  Panel(modifier.arrive()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(stringResource(R.string.game_give_up_title), style = BenchType.Headline, color = BenchColors.Text)
      Text(
        stringResource(if (daily) R.string.game_give_up_daily_body else R.string.game_give_up_body),
        style = BenchType.Readout,
        color = BenchColors.Dim,
      )
      Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BenchButton(stringResource(R.string.game_keep_picking), selected = true, onClick = onKeepPicking)
        BenchButton(stringResource(R.string.control_give_up), onClick = onQuit)
      }
    }
  }
}
