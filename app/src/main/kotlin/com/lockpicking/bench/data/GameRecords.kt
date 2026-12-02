package com.lockpicking.bench.data

import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.lockpicking.bench.domain.bench.PickTool
import com.lockpicking.bench.domain.game.GameCalendar
import com.lockpicking.bench.domain.game.GameClock
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.game.Progression
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** What is kept for one lock on one tier. */
data class GameRecord(
  /** The best single-pin time, or null if it has never been opened that way. */
  val hookMillis: Long? = null,
  /** The best raked time, or null. */
  val rakeMillis: Long? = null,
  /** The most stars a round has earned, 0 if none has been finished since stars were kept. */
  val stars: Int = 0,
) {
  /** Anything at all is kept: a time with either tool, or stars. */
  val played: Boolean get() = hookMillis != null || rakeMillis != null || stars > 0
}

/** How the lock of [day] was first opened. Later opens are practice and leave it alone. */
data class DailyRecord(val day: Long, val millis: Long, val stars: Int, val raked: Boolean)

/** Whether [tier] on [lock] can be played, by what this board keeps. See [Progression.isOpen]. */
fun Map<Pair<LockModel, GameTier>, GameRecord>.isOpen(lock: LockModel, tier: GameTier): Boolean = Progression.isOpen(
  lock,
  tier,
  stars = { l, t -> this[l to t]?.stars ?: 0 },
  played = { l, t -> this[l to t]?.played == true },
)

/**
 * Best times per lock, tier and tool, and the most stars per lock and tier, kept between
 * launches. A lock that was raked is timed against other raked rounds, so a rake cannot wipe
 * out a single-pin record. Stars are the round's, whichever tool opened it.
 */
interface GameRecords {
  suspend fun bestMillis(lock: LockModel, tier: GameTier, tool: PickTool = PickTool.Hook): Long?

  /** Records [millis] unless a faster time is already kept. */
  suspend fun saveBest(lock: LockModel, tier: GameTier, millis: Long, tool: PickTool = PickTool.Hook)

  /** Records [stars] unless a round on this lock and tier has already earned more. */
  suspend fun saveStars(lock: LockModel, tier: GameTier, stars: Int)

  /** Everything kept, for every lock on every tier, in one read. */
  suspend fun board(): Map<Pair<LockModel, GameTier>, GameRecord>

  /** How the lock of [day] was first opened, or null if it has not been. Only the last day opened is kept. */
  suspend fun daily(day: Long): DailyRecord?

  /** Keeps [record] unless its day's lock has been opened already. Returns what is kept for that day. */
  suspend fun saveDaily(record: DailyRecord): DailyRecord
}

class DataStoreGameRecords(private val store: DataStore<Preferences>) : GameRecords {
  override suspend fun bestMillis(lock: LockModel, tier: GameTier, tool: PickTool): Long? = store.data.first()[key(lock, tier, tool)]

  override suspend fun saveBest(lock: LockModel, tier: GameTier, millis: Long, tool: PickTool) {
    val key = key(lock, tier, tool)
    store.edit { prefs ->
      val kept = prefs[key]
      if (kept == null || millis < kept) prefs[key] = millis
    }
  }

  override suspend fun saveStars(lock: LockModel, tier: GameTier, stars: Int) {
    val key = starsKey(lock, tier)
    store.edit { prefs -> if (stars > (prefs[key] ?: 0)) prefs[key] = stars }
  }

  override suspend fun board(): Map<Pair<LockModel, GameTier>, GameRecord> {
    val prefs = store.data.first()
    return buildMap {
      for (lock in LockModel.entries) {
        for (tier in GameTier.entries) {
          val record = GameRecord(
            hookMillis = prefs[key(lock, tier, PickTool.Hook)],
            rakeMillis = prefs[key(lock, tier, PickTool.Rake)],
            stars = prefs[starsKey(lock, tier)] ?: 0,
          )
          put(lock to tier, record)
        }
      }
    }
  }

  override suspend fun daily(day: Long): DailyRecord? = dailyIn(store.data.first())?.takeIf { it.day == day }

  override suspend fun saveDaily(record: DailyRecord): DailyRecord {
    var kept = record
    store.edit { prefs ->
      val before = dailyIn(prefs)
      if (before?.day == record.day) {
        kept = before
      } else {
        prefs[DAILY_DAY] = record.day
        prefs[DAILY_MILLIS] = record.millis
        prefs[DAILY_STARS] = record.stars
        prefs[DAILY_RAKED] = record.raked
      }
    }
    return kept
  }

  private fun dailyIn(prefs: Preferences): DailyRecord? {
    val day = prefs[DAILY_DAY] ?: return null
    return DailyRecord(day, prefs[DAILY_MILLIS] ?: return null, prefs[DAILY_STARS] ?: 0, prefs[DAILY_RAKED] ?: false)
  }

  private fun starsKey(lock: LockModel, tier: GameTier) = intPreferencesKey("stars_${lock.id}_${tier.name.lowercase()}")

  /**
   * The trainer keeps the keys it had when it was the only lock, and hook times the keys they
   * had when the hook was the only tool, so the records from before carry over.
   */
  private fun key(lock: LockModel, tier: GameTier, tool: PickTool): Preferences.Key<Long> {
    val tierName = tier.name.lowercase()
    val base = if (lock == LockModel.Trainer) "best_$tierName" else "best_${lock.id}_$tierName"
    return longPreferencesKey(if (tool == PickTool.Hook) base else "${base}_${tool.name.lowercase()}")
  }

  private companion object {
    val DAILY_DAY = longPreferencesKey("daily_day")
    val DAILY_MILLIS = longPreferencesKey("daily_millis")
    val DAILY_STARS = intPreferencesKey("daily_stars")
    val DAILY_RAKED = booleanPreferencesKey("daily_raked")
  }
}

/** The date on the phone, which changes at the player's own midnight. */
object SystemGameCalendar : GameCalendar {
  override fun today(): Long = LocalDate.now().toEpochDay()
}

/** Time since boot, which keeps counting through sleep and never jumps with the wall clock. */
object SystemGameClock : GameClock {
  override fun nowMillis(): Long = SystemClock.elapsedRealtime()
}
