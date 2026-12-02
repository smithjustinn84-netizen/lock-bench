package com.lockpicking.bench.ui.game

import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.bench.PickTool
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
  }

  @Before
  fun setUp() = Dispatchers.setMain(dispatcher)

  @After
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `the board is empty until it is read, and read again on every refresh`() = runTest(dispatcher) {
    val records = FakeRecords()
    val vm = GameSetupViewModel(records)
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
}
