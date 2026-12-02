package com.lockpicking.bench.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
  private suspend fun <T> launch(block: suspend (GameRecords) -> T): T = open { block(DataStoreGameRecords(it)) }

  /** Changes the file itself, as another build of the app might have left it. */
  private suspend fun edit(block: (MutablePreferences) -> Unit) = open { store -> store.edit { block(it) } }

  private suspend fun <T> open(block: suspend (DataStore<Preferences>) -> T): T {
    val job = Job()
    val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
      File(folder.root, "game_records.preferences_pb")
    }
    return try {
      block(store)
    } finally {
      job.cancelAndJoin()
    }
  }

  /** A try that opens its lock, as a round that counts does it. */
  private suspend fun GameRecords.play(record: DailyRecord) {
    assertTrue(claimDaily(record.day))
    completeDaily(record)
  }

  @Test
  fun `a try that was never opened is still used up on the next launch`() = runTest {
    assertTrue(launch { it.claimDaily(first.day) })
    assertEquals(DailyRecord.unopened(first.day), launch { it.daily(first.day) })
    assertFalse(launch { it.claimDaily(first.day) })
    assertTrue("the next day is another try", launch { it.claimDaily(first.day + 1) })
    assertEquals(2, launch { it.dailyHistory() }.size)
  }

  @Test
  fun `there is no daily record before the first open`() = runTest {
    assertNull(launch { it.daily(first.day) })
  }

  @Test
  fun `the daily record is there on the next launch, every part of it`() = runTest {
    launch { it.play(first) }
    assertEquals(first, launch { it.daily(first.day) })
  }

  @Test
  fun `a later open the same day leaves the first one kept`() = runTest {
    launch { it.play(first) }
    val later = DailyRecord(first.day, millis = 5_000L, stars = 3, raked = false)
    assertFalse(launch { it.claimDaily(first.day) })
    launch { it.completeDaily(later) }
    assertEquals(first, launch { it.daily(first.day) })
  }

  @Test
  fun `a new day is added and the earlier one is still there`() = runTest {
    launch { it.play(first) }
    val next = DailyRecord(first.day + 1, millis = 45_000L, stars = 1, raked = false)
    assertNull("nothing yet on the new day", launch { it.daily(next.day) })
    launch { it.play(next) }
    assertEquals(next, launch { it.daily(next.day) })
    assertEquals(first, launch { it.daily(first.day) })
    assertEquals("the latest first", listOf(next, first), launch { it.dailyHistory() })
  }

  @Test
  fun `the one day an earlier build kept is carried into the history`() = runTest {
    edit { prefs ->
      prefs[longPreferencesKey("daily_day")] = first.day
      prefs[longPreferencesKey("daily_millis")] = first.millis!!
      prefs[intPreferencesKey("daily_stars")] = first.stars
      prefs[booleanPreferencesKey("daily_raked")] = first.raked
    }
    assertEquals(first, launch { it.daily(first.day) })
    assertFalse("it still counts as the day's try", launch { it.claimDaily(first.day) })

    val next = DailyRecord(first.day + 1, millis = 45_000L, stars = 1, raked = false)
    launch { it.play(next) }
    assertEquals(listOf(next, first), launch { it.dailyHistory() })
    edit { prefs -> assertEquals(setOf("daily_history"), prefs.asMap().keys.map { it.name }.toSet()) }
  }

  @Test
  fun `a day that cannot be read does not lose the rest`() = runTest {
    edit { prefs -> prefs[stringSetPreferencesKey("daily_history")] = setOf("20000:30000:2:true", "", "x:1:2:true", "1:2:3") }
    assertEquals(listOf(first), launch { it.dailyHistory() })
  }

  @Test
  fun `the daily record and the board do not touch each other`() = runTest {
    launch {
      it.saveBest(LockModel.Trainer, GameTier.Apprentice, 20_000L)
      it.saveStars(LockModel.Trainer, GameTier.Apprentice, 3)
    }
    val board = launch { it.board() }
    launch { it.play(first) }
    assertEquals(board, launch { it.board() })

    launch { it.saveBest(LockModel.Trainer, GameTier.Apprentice, 10_000L) }
    assertEquals(first, launch { it.daily(first.day) })
  }
}
