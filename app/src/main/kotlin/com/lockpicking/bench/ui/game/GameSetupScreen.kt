package com.lockpicking.bench.ui.game

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockpicking.bench.R
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.isOpen
import com.lockpicking.bench.domain.game.DailyLock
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
private val HeaderKeyWidth = 96.dp
private val DailyWidth = 300.dp
private val TierRowHeight = 52.dp

/** How faint a locked tier is drawn. */
private const val LOCKED_ALPHA = 0.45f

/** The game's setup screen, wired to the records it shows. */
@Composable
fun GameSetupRoute(
  onPlay: (LockModel, GameTier) -> Unit,
  onDaily: (DailyLock) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: GameSetupViewModel = koinViewModel(),
) {
  val board by viewModel.board.collectAsStateWithLifecycle()
  val daily by viewModel.daily.collectAsStateWithLifecycle()
  // Every time the screen comes up: the round just played may have beaten something, or it may be another day.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
  GameSetupScreen(board, daily, onPlay, onDaily, onBack, modifier)
}

/**
 * Before a game: every lock at every tier, with its par and what has been done on it so far.
 * Tapping an open tier starts a game there; a locked one says what opens it. Until [board] has
 * been read the locks show without their tiers, so nothing flashes locked. The daily lock's past
 * days open over the board.
 */
@Composable
fun GameSetupScreen(
  board: Map<Pair<LockModel, GameTier>, GameRecord>?,
  daily: DailyEntry?,
  onPlay: (LockModel, GameTier) -> Unit,
  onDaily: (DailyLock) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var historyOpen by rememberSaveable { mutableStateOf(false) }
  val history = daily?.takeIf { historyOpen && it.history.isNotEmpty() }
  BackHandler(enabled = history != null) { historyOpen = false }
  val context = LocalContext.current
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
          Text(
            stringResource(if (history == null) R.string.setup_title else R.string.history_title),
            style = BenchType.Headline,
            color = BenchColors.Text,
          )
          Text(
            if (history == null) {
              stringResource(R.string.setup_hint)
            } else {
              stringResource(R.string.history_hint, history.streak.current, history.streak.longest, history.history.count { it.opened })
            },
            style = BenchType.Small,
            color = BenchColors.Dim,
          )
        }
        if (daily != null && history == null) {
          DailyKey(daily, onClick = { onDaily(daily.lock) }, Modifier.padding(end = 10.dp).width(DailyWidth))
          if (daily.history.isNotEmpty()) {
            Row(Modifier.padding(end = 10.dp).width(HeaderKeyWidth)) {
              BenchButton(stringResource(R.string.control_history)) { historyOpen = true }
            }
          }
        }
        history?.share?.let { share ->
          Row(Modifier.padding(end = 10.dp).width(HeaderKeyWidth)) {
            BenchButton(stringResource(R.string.control_share)) { context.shareDaily(share) }
          }
        }
        Row(Modifier.width(HeaderKeyWidth)) {
          BenchButton(stringResource(R.string.control_back), onClick = { if (history != null) historyOpen = false else onBack() })
        }
      }
      if (history != null) {
        DailyHistory(history.history, Modifier.weight(1f))
        return@Column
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

/** The lock of the day, edged in brass until it has been tried, and then how that went. */
@Composable
private fun DailyKey(daily: DailyEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val lockName = stringResource(daily.lock.lock.label)
  val tierName = stringResource(daily.lock.tier.label)
  val kept = daily.kept
  val streak = daily.streak.current
  val time = kept?.millis?.let { formatGameTime(it) }
  val opened = when {
    kept == null -> stringResource(R.string.cd_setup_daily, lockName, tierName)
    time == null -> stringResource(R.string.cd_setup_daily_given_up, lockName, tierName)
    else -> stringResource(R.string.cd_setup_daily_kept, lockName, tierName, time, kept.stars)
  }
  val description = if (streak > 0) stringResource(R.string.cd_setup_daily_streak, opened, streak) else opened
  Row(
    modifier
      .heightIn(min = TierRowHeight)
      .clip(BenchShapes.Control)
      .background(if (kept == null) BenchBrushes.BrassWash else BenchBrushes.Key)
      .border(1.dp, if (kept == null) BenchBrushes.BrassEdge else BenchBrushes.PanelEdge, BenchShapes.Control)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { contentDescription = description }
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Image(painterResource(daily.lock.lock.thumbnail), contentDescription = null, modifier = Modifier.size(28.dp))
    Column(Modifier.weight(1f)) {
      Row {
        Text(
          if (streak > 0) stringResource(R.string.setup_daily_streak, streak) else stringResource(R.string.setup_daily),
          Modifier.weight(1f),
          style = BenchType.Button,
          color = BenchColors.Brass,
          maxLines = 1,
        )
        if (kept != null) Stars(kept.stars)
      }
      Row {
        Text(
          stringResource(R.string.setup_daily_lock, lockName, tierName),
          Modifier.weight(1f),
          style = BenchType.Small,
          color = BenchColors.Dim,
          maxLines = 1,
        )
        if (kept != null) Text(time ?: stringResource(R.string.daily_given_up), style = BenchType.Small, color = BenchColors.Text)
      }
    }
  }
}

/** The most stars a round on this tier has earned, out of [MAX_STARS]. */
@Composable
internal fun Stars(earned: Int) {
  Row {
    Text("★".repeat(earned), style = BenchType.Button, color = BenchColors.Brass)
    Text("☆".repeat(MAX_STARS - earned), style = BenchType.Button, color = BenchColors.Dim)
  }
}
