package com.lockpicking.bench.ui.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockpicking.bench.R
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.components.BenchButton
import com.lockpicking.bench.ui.components.Panel
import com.lockpicking.bench.ui.components.Vignette
import com.lockpicking.bench.ui.components.arrive
import com.lockpicking.bench.ui.components.crest
import com.lockpicking.bench.ui.components.formatGameTime
import com.lockpicking.bench.ui.components.label
import com.lockpicking.bench.ui.components.thumbnail
import com.lockpicking.bench.ui.theme.BenchBrushes
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchShapes
import com.lockpicking.bench.ui.theme.BenchType
import org.koin.compose.viewmodel.koinViewModel

private const val MAX_STARS = 3
private val BackWidth = 96.dp
private val TierRowHeight = 52.dp

/** The game's setup screen, wired to the records it shows. */
@Composable
fun GameSetupRoute(
  onPlay: (LockModel, GameTier) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: GameSetupViewModel = koinViewModel(),
) {
  val board by viewModel.board.collectAsStateWithLifecycle()
  // Every time the screen comes up: the round just played may have beaten something.
  LaunchedEffect(viewModel) { viewModel.refresh() }
  GameSetupScreen(board, onPlay, onBack, modifier)
}

/**
 * Before a game: every lock at every tier, with its par and what has been done on it so far.
 * Tapping one starts a game there.
 */
@Composable
fun GameSetupScreen(
  board: Map<Pair<LockModel, GameTier>, GameRecord>,
  onPlay: (LockModel, GameTier) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier.fillMaxSize().background(BenchColors.Ink)) {
    Vignette()
    Column(
      Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.setup_title), style = BenchType.Headline, color = BenchColors.Text)
          Text(stringResource(R.string.setup_hint), style = BenchType.Small, color = BenchColors.Dim)
        }
        Row(Modifier.width(BackWidth)) { BenchButton(stringResource(R.string.control_back), onClick = onBack) }
      }
      Row(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LockModel.entries.forEach { lock ->
          LockColumn(lock, board, onPlay, Modifier.weight(1f))
        }
      }
    }
  }
}

/** One lock and its three tiers. */
@Composable
private fun LockColumn(
  lock: LockModel,
  board: Map<Pair<LockModel, GameTier>, GameRecord>,
  onPlay: (LockModel, GameTier) -> Unit,
  modifier: Modifier = Modifier,
) {
  Panel(modifier.arrive()) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(
          painterResource(lock.thumbnail),
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(40.dp),
        )
        Text(stringResource(lock.label), style = BenchType.Headline, color = BenchColors.Brass)
      }
      GameTier.entries.forEach { tier ->
        TierRow(lock, tier, board[lock to tier] ?: GameRecord()) { onPlay(lock, tier) }
      }
    }
  }
}

/** One tier of one lock: its par, the stars and times kept for it, and the way into a game there. */
@Composable
private fun TierRow(lock: LockModel, tier: GameTier, record: GameRecord, onClick: () -> Unit) {
  val tierName = stringResource(tier.label)
  val description = stringResource(R.string.cd_setup_play, stringResource(lock.label), tierName)
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = TierRowHeight)
      .clip(BenchShapes.Control)
      .background(BenchBrushes.Key)
      .border(1.dp, BenchBrushes.PanelEdge, BenchShapes.Control)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { contentDescription = description }
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Image(painterResource(tier.crest), contentDescription = null, modifier = Modifier.size(22.dp))
    Column(Modifier.weight(1f)) {
      Text(tierName, style = BenchType.Button, color = BenchColors.Text)
      Text(stringResource(R.string.setup_par, tier.parSecondsOn(lock)), style = BenchType.Small, color = BenchColors.Dim)
    }
    Column(horizontalAlignment = Alignment.End) {
      Row {
        Text("★".repeat(record.stars), style = BenchType.Button, color = BenchColors.Brass)
        Text("☆".repeat(MAX_STARS - record.stars), style = BenchType.Button, color = BenchColors.Dim)
      }
      Text(
        record.hookMillis?.let { formatGameTime(it) } ?: stringResource(R.string.setup_no_time),
        style = BenchType.Small,
        color = if (record.hookMillis != null) BenchColors.Text else BenchColors.Dim,
      )
      record.rakeMillis?.let {
        Text(stringResource(R.string.setup_raked, formatGameTime(it)), style = BenchType.Small, color = BenchColors.Dim)
      }
    }
  }
}
