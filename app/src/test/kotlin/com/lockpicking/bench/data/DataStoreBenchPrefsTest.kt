package com.lockpicking.bench.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The bench's prefs on a real file, opened again for each launch of the app. */
class DataStoreBenchPrefsTest {
  @get:Rule
  val folder = TemporaryFolder()

  /** One run of the app: the store is closed at the end, as a second one on an open file throws. */
  private suspend fun <T> launch(block: suspend (BenchPrefs) -> T): T {
    val job = Job()
    val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
      File(folder.root, "bench_prefs.preferences_pb")
    }
    return try {
      block(DataStoreBenchPrefs(store))
    } finally {
      job.cancelAndJoin()
    }
  }

  @Test
  fun `the lesson is not done on a fresh install`() = runTest {
    assertFalse(launch { it.load() }.lessonDone)
  }

  @Test
  fun `a finished lesson stays finished on the next launch`() = runTest {
    launch { it.saveLessonDone() }
    assertTrue(launch { it.load() }.lessonDone)
  }
}
