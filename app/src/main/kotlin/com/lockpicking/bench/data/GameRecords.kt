package com.lockpicking.bench.data

import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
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

/**
 * How the one try at the lock of [day] that counts went. It was opened in [millis], or given up,
 * and then that is null. Any try after it is practice and leaves it alone.
 */
data class DailyRecord(val day: Long, val millis: Long?, val stars: Int, val raked: Boolean) {
  val opened: Boolean get() = millis != null

  companion object {
    /** The try at [day]'s lock has started and has not opened it. */
    fun unopened(day: Long) = DailyRecord(day, millis = null, stars = 0, raked = false)
  }
}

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

  /** How the try at the lock of [day] went, or null if there has not been one. */
  suspend fun daily(day: Long): DailyRecord?

  /**
   * Uses up [day]'s one try, which is unopened until [completeDaily]. Returns false, and changes
   * nothing, if it was used already. Only the round that was told true may complete it.
   */
  suspend fun claimDaily(day: Long): Boolean

  /** The claimed try opened its lock. A day that has been opened already is left alone. */
  suspend fun completeDaily(record: DailyRecord)

  /** Every day whose lock has been tried, opened or given up, the latest first. */
  suspend fun dailyHistory(): List<DailyRecord>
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

  override suspend fun daily(day: Long): DailyRecord? = dailiesIn(store.data.first())[day]

  override suspend fun dailyHistory(): List<DailyRecord> = dailiesIn(store.data.first()).values.sortedByDescending { it.day }

  override suspend fun claimDaily(day: Long): Boolean {
    var claimed = false
    store.edit { prefs ->
      val before = dailiesIn(prefs)
      claimed = day !in before
      if (claimed) prefs.putDailies(before + (day to DailyRecord.unopened(day)))
    }
    return claimed
  }

  override suspend fun completeDaily(record: DailyRecord) {
    store.edit { prefs ->
      val before = dailiesIn(prefs)
      if (before[record.day]?.opened != true) prefs.putDailies(before + (record.day to record))
    }
  }

  private fun MutablePreferences.putDailies(dailies: Map<Long, DailyRecord>) {
    this[DAILY_HISTORY] = dailies.values.map { it.encoded() }.toSet()
    remove(DAILY_DAY)
    remove(DAILY_MILLIS)
    remove(DAILY_STARS)
    remove(DAILY_RAKED)
  }

  /** Every day kept, by its day, with the one day earlier builds kept on its own. */
  private fun dailiesIn(prefs: Preferences): Map<Long, DailyRecord> =
    (listOfNotNull(lastDailyIn(prefs)) + prefs[DAILY_HISTORY].orEmpty().mapNotNull { decodeDaily(it) }).associateBy { it.day }

  private fun lastDailyIn(prefs: Preferences): DailyRecord? {
    val day = prefs[DAILY_DAY] ?: return null
    return DailyRecord(day, prefs[DAILY_MILLIS] ?: return null, prefs[DAILY_STARS] ?: 0, prefs[DAILY_RAKED] ?: false)
  }

  private fun DailyRecord.encoded(): String {
    val parts = if (opened) listOf(day, millis, stars, raked) else listOf(day, DAILY_UNOPENED)
    return parts.joinToString(DAILY_SEPARATOR)
  }

  /** The record in [text], or null if it is not one: a day that cannot be read is not worth losing the rest over. */
  private fun decodeDaily(text: String): DailyRecord? {
    UNOPENED_FORM.matchEntire(text)?.let { return DailyRecord.unopened(it.groupValues[1].toLong()) }
    val match = DAILY_FORM.matchEntire(text) ?: return null
    val (day, millis, stars) = match.destructured
    return DailyRecord(day.toLong(), millis.toLong(), stars.toInt(), raked = text.endsWith("true"))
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
    val DAILY_HISTORY = stringSetPreferencesKey("daily_history")
    const val DAILY_SEPARATOR = ":"
    const val DAILY_UNOPENED = "unopened"
    val UNOPENED_FORM = Regex("""(-?\d{1,18}):unopened""")
    val DAILY_FORM = Regex("""(-?\d{1,18}):(\d{1,18}):(\d):(true|false)""")

    // Where earlier builds kept the last day opened, and only that.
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
