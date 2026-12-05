package com.lockpicking.bench.ui.game

import com.lockpicking.bench.data.DailyRecord
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.domain.game.DailyShare
import com.lockpicking.bench.domain.game.DailyStreak
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameSetupViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  private class FakeRecords : GameRecords {
    var kept = mapOf<Pair<LockModel, GameTier>, GameRecord>()
    override suspend fun bestMillis(lock: LockModel, tier: GameTier, tool: PickTool): Long? = null
    override suspend fun saveBest(lock: LockModel, tier: GameTier, millis: Long, tool: PickTool) = Unit
    override suspend fun saveStars(lock: LockModel, tier: GameTier, stars: Int) = Unit
    override suspend fun board() = kept

    val dailies = mutableMapOf<Long, DailyRecord>()
    override suspend fun daily(day: Long): DailyRecord? = dailies[day]
    override suspend fun claimDaily(day: Long): Boolean {
      if (day in dailies) return false
      dailies[day] = DailyRecord.unopened(day)
      return true
    }
    override suspend fun completeDaily(record: DailyRecord) {
      if (dailies[record.day]?.opened != true) dailies[record.day] = record
    }
    override suspend fun dailyHistory(): List<DailyRecord> = dailies.values.sortedByDescending { it.day }
  }

  @Before
  fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `the board is empty until it is read, and read again on every refresh`() = runTest(dispatcher) {
    val records = FakeRecords()
    val vm = GameSetupViewModel(records) { 20_000L }
    assertNull(vm.board.value)

    val first = GameRecord(hookMillis = 31_000L, stars = 2)
    records.kept = mapOf((LockModel.Trainer to GameTier.Apprentice) to first)
    vm.refresh()
    advanceUntilIdle()
    assertEquals(first, vm.board.value?.get(LockModel.Trainer to GameTier.Apprentice))

    // A round was played in between: the screen comes back up and shows what it kept.
    val better = first.copy(hookMillis = 24_000L, rakeMillis = 9_000L, stars = 3)
    records.kept = mapOf((LockModel.Trainer to GameTier.Apprentice) to better)
    vm.refresh()
    advanceUntilIdle()
    assertEquals(better, vm.board.value?.get(LockModel.Trainer to GameTier.Apprentice))
  }

  @Test
  fun `a day given up is in the history and not in the streak`() = runTest(dispatcher) {
    val records = FakeRecords()
    records.dailies[19_999L] = DailyRecord(19_999L, 30_000L, stars = 2, raked = false)
    records.dailies[20_000L] = DailyRecord.unopened(20_000L)
    val vm = GameSetupViewModel(records) { 20_000L }
    vm.refresh()
    advanceUntilIdle()
    val entry = vm.daily.value!!
    assertEquals(DailyRecord.unopened(20_000L), entry.kept)
    assertEquals(2, entry.history.size)
    assertEquals(DailyStreak(current = 1, longest = 1), entry.streak)
  }

  @Test
  fun `today's lock is read with the board, and changes at midnight`() = runTest(dispatcher) {
    var today = 20_000L
    val records = FakeRecords()
    val kept = DailyRecord(20_000L, 30_000L, stars = 2, raked = false)
    records.dailies[20_000L] = kept
    val vm = GameSetupViewModel(records) { today }
    vm.refresh()
    advanceUntilIdle()
    assertEquals(DailyEntry(DailyLock.of(20_000L), listOf(kept), DailyStreak(1, 1)), vm.daily.value)
    assertEquals(kept, vm.daily.value!!.kept)

    today++
    vm.refresh()
    advanceUntilIdle()
    assertEquals(DailyEntry(DailyLock.of(20_001L), listOf(kept), DailyStreak(1, 1)), vm.daily.value)
    assertNull("today's is not opened yet, but the streak is not broken", vm.daily.value!!.kept)
  }

  @Test
  fun `today's open can be shared, and a given-up or untried day cannot`() {
    val streak = DailyStreak(current = 4, longest = 6)
    val lock = DailyLock.of(20_000L)
    val opened = DailyRecord(20_000L, 30_000L, stars = 2, raked = true)
    assertEquals(DailyShare(lock, 30_000L, stars = 2, raked = true, streak = 4), DailyEntry(lock, listOf(opened), streak).share)
    assertNull(DailyEntry(lock, listOf(DailyRecord.unopened(20_000L)), streak).share)
    assertNull(DailyEntry(DailyLock.of(20_001L), listOf(opened), streak).share)
  }
}
