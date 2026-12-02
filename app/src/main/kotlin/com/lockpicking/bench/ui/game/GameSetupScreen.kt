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
import androidx.compose.ui.draw.alpha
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
import com.lockpicking.bench.data.isOpen
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.game.Progression
import com.lockpicking.bench.domain.game.below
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

/** How faint a locked tier is drawn. */
private const val LOCKED_ALPHA = 0.45f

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
 * Tapping an open tier starts a game there; a locked one says what opens it. Until [board] has
 * been read the locks show without their tiers, so nothing flashes locked.
 */
@Composable
fun GameSetupScreen(
  board: Map<Pair<LockModel, GameTier>, GameRecord>?,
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
      Row(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LockModel.entries.forEach { lock ->
          LockColumn(lock, board, onPlay, Modifier.weight(1f))
        }
      }
    }
  }
}

/** One lock and its three tiers, the one to play next marked out. */
@Composable
private fun LockColumn(
  lock: LockModel,
  board: Map<Pair<LockModel, GameTier>, GameRecord>?,
  onPlay: (LockModel, GameTier) -> Unit,
  modifier: Modifier = Modifier,
) {
  Panel(modifier.arrive()) {
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(
          painterResource(lock.thumbnail),
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(36.dp),
        )
        Text(stringResource(lock.label), style = BenchType.Headline, color = BenchColors.Brass, maxLines = 1)
      }
      if (board != null) {
        // Where the climb is: the highest open tier that has not earned every star yet, so the
        // mark moves up to a tier as soon as it opens.
        val next = GameTier.entries.lastOrNull { board.isOpen(lock, it) && (board[lock to it]?.stars ?: 0) < MAX_STARS }
        GameTier.entries.forEach { tier ->
          TierRow(lock, tier, board[lock to tier] ?: GameRecord(), open = board.isOpen(lock, tier), next = tier == next) {
            onPlay(lock, tier)
          }
        }
      }
    }
  }
}

/**
 * One tier of one lock: its par, the stars and times kept for it, and the way into a game there.
 * A locked tier cannot be played and says what opens it instead. The [next] one to play is edged
 * in brass.
 */
@Composable
private fun TierRow(lock: LockModel, tier: GameTier, record: GameRecord, open: Boolean, next: Boolean, onClick: () -> Unit) {
  val tierName = stringResource(tier.label)
  val lockName = stringResource(lock.label)
  val below = tier.below
  val description = if (open || below == null) {
    stringResource(R.string.cd_setup_play, lockName, tierName)
  } else {
    stringResource(R.string.cd_setup_locked, lockName, tierName, Progression.UNLOCK_STARS, stringResource(below.label))
  }
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = TierRowHeight)
      .alpha(if (open) 1f else LOCKED_ALPHA)
      .clip(BenchShapes.Control)
      .background(if (next) BenchBrushes.BrassWash else BenchBrushes.Key)
      .border(1.dp, if (next) BenchBrushes.BrassEdge else BenchBrushes.PanelEdge, BenchShapes.Control)
      .then(if (open) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
      .semantics { contentDescription = description }
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Image(painterResource(tier.crest), contentDescription = null, modifier = Modifier.size(20.dp))
    Column(Modifier.weight(1f)) {
      Row {
        Text(tierName, Modifier.weight(1f), style = BenchType.Button, color = BenchColors.Text, maxLines = 1)
        if (open) Stars(record.stars)
      }
      Row {
        Text(
          stringResource(R.string.setup_par, tier.parSecondsOn(lock)),
          Modifier.weight(1f),
          style = BenchType.Small,
          color = BenchColors.Dim,
          maxLines = 1,
        )
        if (open) {
          Text(
            record.hookMillis?.let { formatGameTime(it) } ?: stringResource(R.string.setup_no_time),
            style = BenchType.Small,
            color = if (record.hookMillis != null) BenchColors.Text else BenchColors.Dim,
          )
        }
      }
      if (!open && below != null) {
        Text(
          stringResource(R.string.setup_locked, Progression.UNLOCK_STARS, stringResource(below.label)),
          style = BenchType.Small,
          color = BenchColors.Dim,
        )
      } else {
        record.rakeMillis?.let {
          Text(stringResource(R.string.setup_raked, formatGameTime(it)), style = BenchType.Small, color = BenchColors.Dim)
        }
      }
    }
  }
}

/** The most stars a round on this tier has earned, out of [MAX_STARS]. */
@Composable
private fun Stars(earned: Int) {
  Row {
    Text("★".repeat(earned), style = BenchType.Button, color = BenchColors.Brass)
    Text("☆".repeat(MAX_STARS - earned), style = BenchType.Button, color = BenchColors.Dim)
  }
}
