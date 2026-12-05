package com.lockpicking.bench.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockpicking.bench.data.DailyRecord
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.domain.game.DailyShare
import com.lockpicking.bench.domain.game.DailyStreak
import com.lockpicking.bench.domain.game.GameCalendar
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Today's lock, every day's that has been tried, the latest first, and how many days running it was opened. */
data class DailyEntry(val lock: DailyLock, val history: List<DailyRecord>, val streak: DailyStreak) {
  /** How the try at today's lock went, or null if it has not been tried. */
  val kept: DailyRecord? get() = history.firstOrNull { it.day == lock.day }

  /** Today's open of the daily lock to send on, with the streak it is part of, or null if it has not been opened. */
  val share: DailyShare? get() = kept?.let { day -> day.millis?.let { DailyShare(lock, it, day.stars, day.raked, streak.current) } }
}

/** The records behind the game's setup screen: what has been done on each lock at each tier. */
class GameSetupViewModel(private val records: GameRecords, private val calendar: GameCalendar) : ViewModel() {
  private val _board = MutableStateFlow<Map<Pair<LockModel, GameTier>, GameRecord>?>(null)

  /**
   * Null until first read, so no tier shows as locked before its stars are back. A lock and
   * tier with nothing kept has a record with nothing in it.
   */
  val board: StateFlow<Map<Pair<LockModel, GameTier>, GameRecord>?> = _board.asStateFlow()

  private val _daily = MutableStateFlow<DailyEntry?>(null)

  /** Today's lock, or null until first read. */
  val daily: StateFlow<DailyEntry?> = _daily.asStateFlow()

  /** Reads the records again. Called each time the screen comes up, since a round, or midnight, may have changed them. */
  fun refresh() {
    viewModelScope.launch {
      _board.value = records.board()
      val today = calendar.today()
      val history = records.dailyHistory()
      _daily.value = DailyEntry(DailyLock.of(today), history, DailyStreak.of(history.filter { it.opened }.map { it.day }, today))
    }
  }
}
