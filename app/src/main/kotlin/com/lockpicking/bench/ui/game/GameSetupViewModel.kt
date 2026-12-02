package com.lockpicking.bench.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockpicking.bench.data.GameRecord
import com.lockpicking.bench.data.GameRecords
import com.lockpicking.bench.domain.game.GameTier
import com.lockpicking.bench.domain.model.LockModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The records behind the game's setup screen: what has been done on each lock at each tier. */
class GameSetupViewModel(private val records: GameRecords) : ViewModel() {
  private val _board = MutableStateFlow<Map<Pair<LockModel, GameTier>, GameRecord>?>(null)

  /**
   * Null until first read, so no tier shows as locked before its stars are back. A lock and
   * tier with nothing kept has a record with nothing in it.
   */
  val board: StateFlow<Map<Pair<LockModel, GameTier>, GameRecord>?> = _board.asStateFlow()

  /** Reads the records again. Called each time the screen comes up, since a round may have changed them. */
  fun refresh() {
    viewModelScope.launch { _board.value = records.board() }
  }
}
