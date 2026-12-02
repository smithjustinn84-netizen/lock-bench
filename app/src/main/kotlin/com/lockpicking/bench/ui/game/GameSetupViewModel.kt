package com.lockpicking.bench.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockpicking.bench.data.DailyRecord
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.domain.game.GameCalendar
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Today's lock and how it was first opened, or null if it has not been. */
data class DailyEntry(val lock: DailyLock, val kept: DailyRecord?)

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
      _daily.value = DailyEntry(DailyLock.of(today), records.daily(today))
    }
  }
}
