package com.lockpicking.bench.ui.game

import com.lockpicking.bench.data.DailyRecord
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.domain.game.DailyShare
import com.lockpicking.bench.domain.game.GameClock
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.lock.LockEvent
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.bench.CameraPreset
import com.lockpicking.bench.ui.bench.GameUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The game's rules on their own, without the bench. Records can be made to hold their reads,
 * to play out a lock that opens, or a round that moves on, before its best time is back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GameSessionTest {
  private class FakeRecords : GameRecords {
    val hook = mutableMapOf<Pair<LockModel, GameTier>, Long>()
    val rake = mutableMapOf<Pair<LockModel, GameTier>, Long>()
    val stars = mutableMapOf<Pair<LockModel, GameTier>, Int>()

    /** While set, every read waits for it. */
    var gate: CompletableDeferred<Unit>? = null

    private fun times(tool: PickTool) = if (tool == PickTool.Rake) rake else hook

    override suspend fun bestMillis(lock: LockModel, tier: GameTier, tool: PickTool): Long? {
      gate?.await()
      return times(tool)[lock to tier]
    }

    override suspend fun saveBest(lock: LockModel, tier: GameTier, millis: Long, tool: PickTool) {
      val kept = times(tool)[lock to tier]
      if (kept == null || millis < kept) times(tool)[lock to tier] = millis
    }

    override suspend fun saveStars(lock: LockModel, tier: GameTier, stars: Int) {
      this.stars[lock to tier] = maxOf(stars, this.stars[lock to tier] ?: 0)
    }

    override suspend fun board(): Map<Pair<LockModel, GameTier>, GameRecord> = LockModel.entries
      .flatMap { lock -> GameTier.entries.map { lock to it } }
      .associateWith { GameRecord(hook[it], rake[it], stars[it] ?: 0) }

    val dailies = mutableMapOf<Long, DailyRecord>()
    override suspend fun daily(day: Long): DailyRecord? {
      gate?.await()
      return dailies[day]
    }
    override suspend fun claimDaily(day: Long): Boolean {
      gate?.await()
      if (day in dailies) return false
      dailies[day] = DailyRecord.unopened(day)
      return true
    }
    override suspend fun completeDaily(record: DailyRecord) {
      if (dailies[record.day]?.opened != true) dailies[record.day] = record
    }
    override suspend fun dailyHistory(): List<DailyRecord> = dailies.values.sortedByDescending { it.day }
  }

  private val records = FakeRecords()

  /** What the HUD shows, as the session's updates leave it. */
  private var ui = GameUiState(tier = GameTier.Apprentice, lockNumber = 1, bestMillis = null)

  private fun TestScope.session() = GameSession(
    records = records,
    clock = GameClock { testScheduler.currentTime },
    scope = backgroundScope,
    random = Random(7),
    update = { transform -> ui = transform(ui) },
  )

  /** Starts the clock, lets [millis] pass, and opens the lock. */
  private fun TestScope.pickOpen(session: GameSession, millis: Long) {
    session.start()
    advanceTimeBy(millis)
    session.score(LockEvent.Opened)
  }

  @Test
  fun `a round shows the best time kept for its lock and tier`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Journeyman] = 40_000L
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    session().deal(LockModel.Trainer, GameTier.Journeyman, pinCount = 4)
    runCurrent()
    assertEquals(40_000L, ui.bestMillis)
  }

  @Test
  fun `a slower open keeps the old best and still earns its stars`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    pickOpen(session, 30_000L)
    runCurrent()

    val result = ui.result!!
    assertEquals(30_000L, result.timeMillis)
    assertEquals(20_000L, result.previousBestMillis)
    assertFalse(result.newBest)
    assertEquals(3, result.stars)
    assertEquals(20_000L, ui.bestMillis)
    assertEquals(CameraPreset.ShearSide, ui.camera)
    assertEquals(20_000L, records.hook[LockModel.Trainer to GameTier.Apprentice])
    assertEquals(3, records.stars[LockModel.Trainer to GameTier.Apprentice])
  }

  @Test
  fun `a faster open is kept as the new best`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    pickOpen(session, 12_000L)
    runCurrent()

    assertTrue(ui.result!!.newBest)
    assertEquals(12_000L, ui.bestMillis)
    assertEquals(12_000L, records.hook[LockModel.Trainer to GameTier.Apprentice])
  }

  @Test
  fun `a lock that opens before its best time is read is still scored against it`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    val gate = CompletableDeferred<Unit>().also { records.gate = it }
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    pickOpen(session, 30_000L)
    gate.complete(Unit)
    runCurrent()

    val result = ui.result!!
    assertEquals(20_000L, result.previousBestMillis)
    assertFalse("a slower open is not a new best", result.newBest)
    assertEquals(20_000L, ui.bestMillis)
  }

  @Test
  fun `a round dealt while the last one's result is pending keeps its own best`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    records.hook[LockModel.Laminated to GameTier.Master] = 50_000L
    val gate = CompletableDeferred<Unit>().also { records.gate = it }
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    pickOpen(session, 15_000L)
    session.deal(LockModel.Laminated, GameTier.Master, pinCount = 4)
    ui = ui.copy(tier = GameTier.Master, result = null)
    gate.complete(Unit)
    runCurrent()

    // The trainer's faster time is kept on the trainer; the new round shows only its own record.
    assertEquals(15_000L, records.hook[LockModel.Trainer to GameTier.Apprentice])
    assertEquals(50_000L, records.hook[LockModel.Laminated to GameTier.Master])
    assertNull(ui.result)
    assertEquals(50_000L, ui.bestMillis)
  }

  @Test
  fun `a best time read for the last round is not shown on the next`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    val gate = CompletableDeferred<Unit>().also { records.gate = it }
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    // The player moves up a tier before the first read is back. That tier has no record.
    session.deal(LockModel.Trainer, GameTier.Master, pinCount = 4)
    gate.complete(Unit)
    runCurrent()

    assertNull(ui.bestMillis)
  }

  @Test
  fun `raking while the hook time is being read shows only the rake time`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    records.rake[LockModel.Trainer to GameTier.Apprentice] = 8_000L
    val gate = CompletableDeferred<Unit>().also { records.gate = it }
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    session.start()
    session.markRaked()
    assertTrue(ui.raked)
    gate.complete(Unit)
    runCurrent()

    assertEquals(8_000L, ui.bestMillis)
  }

  @Test
  fun `a raked open is kept as a rake time and leaves the hook time alone`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Apprentice] = 20_000L
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()

    session.start()
    session.markRaked()
    runCurrent()
    advanceTimeBy(5_000L)
    session.score(LockEvent.Opened)
    runCurrent()

    assertTrue(ui.result!!.raked)
    assertEquals(5_000L, records.rake[LockModel.Trainer to GameTier.Apprentice])
    assertEquals(20_000L, records.hook[LockModel.Trainer to GameTier.Apprentice])
  }

  @Test
  fun `the rake cannot turn a finished round into a rake round`() = runTest {
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()
    pickOpen(session, 10_000L)
    runCurrent()

    session.markRaked()
    runCurrent()

    assertFalse(ui.raked)
    assertFalse(session.current!!.raked)
    assertEquals(10_000L, ui.bestMillis)
  }

  @Test
  fun `mistakes are counted as they happen and cost stars`() = runTest {
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()
    session.start()

    session.score(LockEvent.PinOverset(pin = 1))
    session.score(LockEvent.TensionBite(heavy = false))
    session.score(LockEvent.TensionBite(heavy = true))
    session.score(LockEvent.Dropped)
    assertEquals(3, ui.mistakes)

    session.score(LockEvent.Opened)
    runCurrent()
    assertEquals(1, ui.result!!.stars)
    assertEquals(1, records.stars[LockModel.Trainer to GameTier.Apprentice])
  }

  @Test
  fun `nothing is scored once the lock is open or the game is over`() = runTest {
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    runCurrent()
    pickOpen(session, 10_000L)
    runCurrent()

    session.score(LockEvent.Dropped)
    assertEquals(0, ui.mistakes)

    session.end()
    assertNull(session.current)
    session.score(LockEvent.Dropped)
    assertEquals(0, ui.mistakes)
    assertEquals(0L, session.elapsedMillis())
  }

  @Test
  fun `the clock waits for the first pull and stops while paused`() = runTest {
    val session = session()
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    advanceTimeBy(3_000L)
    assertEquals(0L, session.elapsedMillis())

    session.start()
    advanceTimeBy(2_000L)
    session.pause()
    advanceTimeBy(60_000L)
    session.resume()
    advanceTimeBy(1_000L)
    assertEquals(3_000L, session.elapsedMillis())
  }

  @Test
  fun `each lock sets its own par`() = runTest {
    val session = session()
    val round = session.deal(LockModel.Laminated, GameTier.Apprentice, pinCount = 4)
    assertEquals(GameTier.Apprentice.parSecondsOn(LockModel.Laminated), round.parSeconds)
  }

  /** Deals [tier] on [lock], makes [mistakes] drops, and opens it after ten seconds. */
  private fun TestScope.play(session: GameSession, lock: LockModel, tier: GameTier, mistakes: Int) {
    session.deal(lock, tier, pinCount = 4)
    runCurrent()
    session.start()
    repeat(mistakes) { session.score(LockEvent.Dropped) }
    advanceTimeBy(10_000L)
    session.score(LockEvent.Opened)
    runCurrent()
  }

  @Test
  fun `two stars on apprentice announce journeyman, once`() = runTest {
    val session = session()
    play(session, LockModel.Trainer, GameTier.Apprentice, mistakes = 1)
    assertEquals(2, ui.result!!.stars)
    assertEquals(GameTier.Journeyman, ui.unlocked)

    ui = GameUiState(tier = GameTier.Apprentice, lockNumber = 2, bestMillis = null)
    play(session, LockModel.Trainer, GameTier.Apprentice, mistakes = 0)
    assertNull(ui.unlocked)
  }

  @Test
  fun `one star opens nothing`() = runTest {
    val session = session()
    play(session, LockModel.Trainer, GameTier.Apprentice, mistakes = 3)
    assertEquals(1, ui.result!!.stars)
    assertNull(ui.unlocked)
  }

  private val daily = DailyLock(day = 20_000L, lock = LockModel.Trainer, tier = GameTier.Journeyman)

  private fun TestScope.playDaily(session: GameSession, millis: Long, of: DailyLock = daily) {
    ui = GameUiState(tier = of.tier, lockNumber = 1, bestMillis = null, daily = of)
    session.deal(of.lock, of.tier, pinCount = 4, daily = of)
    runCurrent()
    takeUp(session)
    pickOpen(session, millis)
    runCurrent()
  }

  /** The wrench is pulled and the plug takes up on the first pin. */
  private fun takeUp(session: GameSession) {
    session.start()
    session.score(LockEvent.TensionBite(heavy = false))
  }

  @Test
  fun `a daily lock given up is used up, and opening it after is practice`() = runTest {
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    takeUp(session)
    runCurrent()
    assertEquals(true, ui.dailyCounted)
    session.end()
    assertEquals(DailyRecord.unopened(20_000L), records.dailies[20_000L])

    playDaily(session, 10_000L)
    assertEquals(false, ui.dailyCounted)
    assertNull(ui.bestMillis)
    assertEquals(DailyRecord.unopened(20_000L), records.dailies[20_000L])
  }

  @Test
  fun `a daily lock given up before the plug takes up costs nothing`() = runTest {
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    session.start()
    runCurrent()
    session.end()
    assertTrue(records.dailies.isEmpty())

    playDaily(session, 10_000L)
    assertEquals(true, ui.dailyCounted)
  }

  @Test
  fun `a try the app was closed on is used up`() = runTest {
    val closed = session()
    closed.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    takeUp(closed)
    runCurrent()

    playDaily(session(), 10_000L)
    assertEquals(false, ui.dailyCounted)
    assertFalse(records.dailies[20_000L]!!.opened)
  }

  @Test
  fun `letting the wrench go and pulling again is the same try`() = runTest {
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    takeUp(session)
    runCurrent()
    takeUp(session)
    pickOpen(session, 10_000L)
    runCurrent()
    assertEquals(true, ui.dailyCounted)
    assertEquals(10_000L, records.dailies[20_000L]!!.millis)
  }

  @Test
  fun `a daily lock opened before its claim is kept still counts`() = runTest {
    val gate = CompletableDeferred<Unit>().also { records.gate = it }
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    takeUp(session)
    pickOpen(session, 10_000L)
    runCurrent()
    gate.complete(Unit)
    runCurrent()
    assertEquals(true, ui.dailyCounted)
    assertEquals(10_000L, records.dailies[20_000L]!!.millis)
    assertEquals(10_000L, ui.bestMillis)
  }

  @Test
  fun `a try dealt before midnight does not use up the next day`() = runTest {
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    takeUp(session)
    runCurrent()
    playDaily(session, 10_000L, of = daily.copy(day = 20_001L))
    assertEquals(true, ui.dailyCounted)
    assertEquals(10_000L, records.dailies[20_001L]!!.millis)
  }

  @Test
  fun `the first open of the daily lock counts and later ones are practice`() = runTest {
    val session = session()
    playDaily(session, 30_000L)
    assertEquals(true, ui.dailyCounted)
    assertEquals(DailyRecord(20_000L, 30_000L, stars = 3, raked = false), records.dailies[20_000L])

    playDaily(session, 10_000L)
    assertEquals(false, ui.dailyCounted)
    assertEquals(30_000L, ui.bestMillis)
    assertEquals(30_000L, records.dailies[20_000L]!!.millis)
  }

  @Test
  fun `the day's one try can be shared, with the streak it makes`() = runTest {
    records.dailies[19_998L] = DailyRecord(19_998L, 20_000L, stars = 3, raked = false)
    records.dailies[19_999L] = DailyRecord(19_999L, 25_000L, stars = 2, raked = true)
    playDaily(session(), 30_000L)
    assertEquals(DailyShare(daily, millis = 30_000L, stars = 3, raked = false, streak = 3), ui.dailyShare)
  }

  @Test
  fun `practice on the daily lock has nothing to share`() = runTest {
    val session = session()
    playDaily(session, 30_000L)
    playDaily(session, 10_000L)
    assertEquals(false, ui.dailyCounted)
    assertNull(ui.dailyShare)
  }

  @Test
  fun `a try opened after its day was given up has nothing to share`() = runTest {
    records.dailies[20_000L] = DailyRecord.unopened(20_000L)
    playDaily(session(), 10_000L)
    assertNull(ui.dailyShare)
  }

  @Test
  fun `a share that comes back after the next round is dealt is not shown on it`() = runTest {
    val session = session()
    ui = GameUiState(tier = daily.tier, lockNumber = 1, bestMillis = null, daily = daily)
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    runCurrent()
    takeUp(session)
    runCurrent()
    val gate = CompletableDeferred<Unit>()
    records.gate = gate
    pickOpen(session, 10_000L)
    runCurrent()

    ui = GameUiState(tier = daily.tier, lockNumber = 2, bestMillis = null, daily = daily)
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    gate.complete(Unit)
    runCurrent()
    assertNull(ui.dailyShare)
    assertEquals(10_000L, records.dailies[20_000L]!!.millis)
  }

  @Test
  fun `the daily lock leaves the board alone and opens nothing`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Journeyman] = 50_000L
    playDaily(session(), 10_000L)
    assertEquals(mapOf((LockModel.Trainer to GameTier.Journeyman) to 50_000L), records.hook)
    assertTrue(records.stars.isEmpty())
    assertNull(ui.unlocked)
  }

  @Test
  fun `a raked daily is kept as raked and off the rake board`() = runTest {
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    session.start()
    session.markRaked()
    assertTrue(ui.raked)
    advanceTimeBy(5_000L)
    session.score(LockEvent.Opened)
    runCurrent()
    assertTrue(records.dailies[20_000L]!!.raked)
    assertTrue(records.rake.isEmpty())
  }

  @Test
  fun `the daily order is the day's own, dealt twice running and after any other round`() = runTest {
    val session = session()
    val order = daily.bindingOrder(4)
    repeat(3) { assertEquals(order, session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily).bindingOrder) }
    session.deal(LockModel.Trainer, GameTier.Apprentice, pinCount = 4)
    assertEquals(order, session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily).bindingOrder)
  }

  @Test
  fun `yesterday's time is not shown on today's lock`() = runTest {
    records.dailies[19_999L] = DailyRecord(19_999L, 8_000L, stars = 3, raked = false)
    session().deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    runCurrent()
    assertNull(ui.bestMillis)
  }

  @Test
  fun `a daily lock opened before its record is read is still practice`() = runTest {
    records.dailies[20_000L] = DailyRecord(20_000L, 30_000L, stars = 3, raked = false)
    val gate = CompletableDeferred<Unit>().also { records.gate = it }
    val session = session()
    session.deal(daily.lock, daily.tier, pinCount = 4, daily = daily)
    runCurrent()
    pickOpen(session, 10_000L)
    gate.complete(Unit)
    runCurrent()
    assertEquals(false, ui.dailyCounted)
    assertEquals(30_000L, ui.bestMillis)
  }

  @Test
  fun `a tier played before stars were kept is not announced`() = runTest {
    records.hook[LockModel.Trainer to GameTier.Journeyman] = 70_000L
    val session = session()
    play(session, LockModel.Trainer, GameTier.Apprentice, mistakes = 0)
    assertNull(ui.unlocked)
  }

  @Test
  fun `journeyman opens master, and master opens nothing`() = runTest {
    val session = session()
    play(session, LockModel.Alloy5, GameTier.Journeyman, mistakes = 0)
    assertEquals(GameTier.Master, ui.unlocked)

    ui = GameUiState(tier = GameTier.Master, lockNumber = 1, bestMillis = null)
    play(session, LockModel.Alloy5, GameTier.Master, mistakes = 0)
    assertNull(ui.unlocked)
  }
}
