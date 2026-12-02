package com.lockpicking.bench.ui.game

import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.data.isOpen
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.GameClock
import com.lockpicking.bench.domain.game.GameRound
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.game.Progression
import com.lockpicking.bench.domain.game.above
import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.bench.CameraPreset
import com.lockpicking.bench.ui.bench.GameUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * The blind game, apart from the bench it is played on: it deals each [GameRound], times it on
 * [clock], scores what the lock reports, and keeps best times and stars in [records].
 *
 * It never touches the lock. The bench asks it for a round and sets the lock up from that; what
 * the HUD should show comes back through [update], which changes the game's state if a game is
 * still on.
 */
class GameSession(
  private val records: GameRecords,
  private val clock: GameClock,
  private val scope: CoroutineScope,
  private val random: Random = Random.Default,
  private val update: (transform: (GameUiState) -> GameUiState) -> Unit,
) {
  private var round: GameRound? = null
  private var lock: LockModel = LockModel.Trainer

  /** The time to beat this round, once it has been read: the hook's, or the rake's after [markRaked]. */
  private var best: Long? = null

  /** The read of [best], while it is under way. A lock that opens first reads the record for itself. */
  private var bestRead: Job? = null

  /** The round being played or just finished, or null between games. */
  val current: GameRound? get() = round

  /**
   * Deals a lock of [tier] with [pinCount] pins: a new binding order, never the last one again,
   * and a stopped clock. The best time to beat is read a moment later.
   */
  fun deal(lock: LockModel, tier: GameTier, pinCount: Int): GameRound {
    val next = GameRound(tier, pinCount, random, previousOrder = round?.bindingOrder, parSeconds = tier.parSecondsOn(lock))
    this.lock = lock
    round = next
    best = null
    showBest(next, PickTool.Hook)
    return next
  }

  /** The game is over: nothing is timed or scored until the next [deal]. */
  fun end() {
    round = null
  }

  /** The clock starts with the first pull of the wrench. Later calls do nothing. */
  fun start() {
    round?.start(clock.nowMillis())
  }

  fun pause() {
    round?.pause(clock.nowMillis())
  }

  fun resume() {
    round?.resume(clock.nowMillis())
  }

  /** Time on the round's clock. Zero outside a game. */
  fun elapsedMillis(): Long = round?.elapsed(clock.nowMillis()) ?: 0L

  /**
   * The rake has gone to work on the lock: from here the round is timed against raked rounds.
   * Until that best time is read, there is none to show or to beat.
   */
  fun markRaked() {
    val current = round ?: return
    if (current.raked || current.finished) return
    current.markRaked()
    best = null
    update { it.copy(raked = true, bestMillis = null) }
    showBest(current, PickTool.Rake)
  }

  /**
   * Scores [event]. When it opens the lock the result is shown and the records are kept. If the
   * best time to beat is still being read, the result waits for it, so a slower open is never
   * called a new best just because the record was not back yet.
   */
  fun score(event: LockEvent) {
    val current = round ?: return
    val before = current.mistakes
    if (!current.onEvent(event, clock.nowMillis())) {
      if (current.mistakes != before) update { it.copy(mistakes = current.mistakes) }
      return
    }
    val pending = bestRead?.takeIf { it.isActive }
    if (pending == null) {
      finish(current, lock, best)
    } else {
      // Read the record this round is scored against here, where nothing dealt since can change it.
      pending.cancel()
      val opened = lock
      val tool = if (current.raked) PickTool.Rake else PickTool.Hook
      scope.launch { finish(current, opened, records.bestMillis(opened, current.tier, tool)) }
    }
  }

  /**
   * Scores [finished] against [previousBest], keeps its records on [lock], and shows its result
   * unless another round has been dealt since. If its stars open the next tier on [lock], that
   * is shown as well, once the records say it was not open already.
   */
  private fun finish(finished: GameRound, lock: LockModel, previousBest: Long?) {
    val result = finished.result(previousBest)
    val tool = if (finished.raked) PickTool.Rake else PickTool.Hook
    scope.launch {
      // Read before anything is saved: what was open is what the setup board showed.
      val above = finished.tier.above
      val opens = above != null && result.stars >= Progression.UNLOCK_STARS && !records.board().isOpen(lock, above)
      if (result.newBest) records.saveBest(lock, finished.tier, result.timeMillis, tool)
      records.saveStars(lock, finished.tier, result.stars)
      if (opens && round === finished) update { it.copy(unlocked = above) }
    }
    if (round !== finished) return
    best = if (result.newBest) result.timeMillis else previousBest
    val shownBest = best
    update {
      // The reveal: round to the cut side, to see what you felt.
      it.copy(result = result, mistakes = result.mistakes, bestMillis = shownBest, camera = CameraPreset.ShearSide)
    }
  }

  /** Reads the best time for [of] with [tool] and shows it, unless the round has moved on. */
  private fun showBest(of: GameRound, tool: PickTool) {
    val lock = lock
    bestRead = scope.launch {
      val kept = records.bestMillis(lock, of.tier, tool) ?: return@launch
      if (round !== of || of.finished || of.raked != (tool == PickTool.Rake)) return@launch
      best = kept
      update { it.copy(bestMillis = kept) }
    }
  }
}
