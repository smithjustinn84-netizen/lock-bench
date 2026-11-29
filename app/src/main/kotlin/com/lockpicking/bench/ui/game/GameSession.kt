package com.lockpicking.bench.ui.game

import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.GameClock
import com.lockpicking.bench.domain.game.GameRound
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.bench.CameraPreset
import com.lockpicking.bench.ui.bench.GameUiState
import kotlinx.coroutines.CoroutineScope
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

  /** Scores [event]. When it opens the lock the result is shown and the records are kept. */
  fun score(event: LockEvent) {
    val current = round ?: return
    val before = current.mistakes
    if (!current.onEvent(event, clock.nowMillis())) {
      if (current.mistakes != before) update { it.copy(mistakes = current.mistakes) }
      return
    }
    val result = current.result(best)
    val tool = if (current.raked) PickTool.Rake else PickTool.Hook
    val lock = lock
    scope.launch {
      if (result.newBest) records.saveBest(lock, current.tier, result.timeMillis, tool)
      records.saveStars(lock, current.tier, result.stars)
    }
    if (result.newBest) best = result.timeMillis
    val shownBest = best
    update {
      // The reveal: round to the cut side, to see what you felt.
      it.copy(result = result, mistakes = result.mistakes, bestMillis = shownBest, camera = CameraPreset.ShearSide)
    }
  }

  /** Reads the best time for [of] with [tool] and shows it, unless the round has moved on. */
  private fun showBest(of: GameRound, tool: PickTool) {
    val lock = lock
    scope.launch {
      val kept = records.bestMillis(lock, of.tier, tool) ?: return@launch
      if (round !== of || of.finished || of.raked != (tool == PickTool.Rake)) return@launch
      best = kept
      update { it.copy(bestMillis = kept) }
    }
  }
}
