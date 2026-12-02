package com.lockpicking.bench.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The records on a real file, opened again for each launch of the app. */
class DataStoreGameRecordsTest {
  @get:Rule
  val folder = TemporaryFolder()

  private val first = DailyRecord(day = 20_000L, millis = 30_000L, stars = 2, raked = true)

  /** One run of the app: the store is closed at the end, as a second one on an open file throws. */
  private suspend fun <T> launch(block: suspend (GameRecords) -> T): T {
    val job = Job()
    val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
      File(folder.root, "game_records.preferences_pb")
    }
    return try {
      block(DataStoreGameRecords(store))
    } finally {
      job.cancelAndJoin()
    }
  }

  @Test
  fun `there is no daily record before the first open`() = runTest {
    assertNull(launch { it.daily(first.day) })
  }

  @Test
  fun `the daily record is there on the next launch, every part of it`() = runTest {
    assertEquals(first, launch { it.saveDaily(first) })
    assertEquals(first, launch { it.daily(first.day) })
  }

  @Test
  fun `a later open the same day leaves the first one kept`() = runTest {
    launch { it.saveDaily(first) }
    val later = DailyRecord(first.day, millis = 5_000L, stars = 3, raked = false)
    assertEquals("it answers with what is kept", first, launch { it.saveDaily(later) })
    assertEquals(first, launch { it.daily(first.day) })
  }

  @Test
  fun `a new day replaces the last one, every part of it`() = runTest {
    launch { it.saveDaily(first) }
    val next = DailyRecord(first.day + 1, millis = 45_000L, stars = 1, raked = false)
    assertNull("nothing yet on the new day", launch { it.daily(next.day) })
    assertEquals(next, launch { it.saveDaily(next) })
    assertEquals(next, launch { it.daily(next.day) })
    assertNull("only the last day is kept", launch { it.daily(first.day) })
  }

  @Test
  fun `the daily record and the board do not touch each other`() = runTest {
    launch {
      it.saveBest(LockModel.Trainer, GameTier.Apprentice, 20_000L)
      it.saveStars(LockModel.Trainer, GameTier.Apprentice, 3)
    }
    val board = launch { it.board() }
    launch { it.saveDaily(first) }
    assertEquals(board, launch { it.board() })

    launch { it.saveBest(LockModel.Trainer, GameTier.Apprentice, 10_000L) }
    assertEquals(first, launch { it.daily(first.day) })
  }
}
