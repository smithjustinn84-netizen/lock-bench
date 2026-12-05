package com.lockpicking.bench.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockpicking.bench.ui.bench.LockBenchRoute
import com.lockpicking.bench.ui.bench.LockBenchViewModel
import com.lockpicking.bench.ui.game.GameSetupRoute
import com.lockpicking.bench.ui.home.HomeScreen
import org.koin.compose.viewmodel.koinViewModel

/** Where in the app the user is. Three places do not need a navigation library; the lesson is the view model's. */
private enum class AppScreen {
  /** The start screen: sandbox or game. */
  Home,

  /** The open bench, with everything on show. */
  Sandbox,

  /** The blind game: its setup screen, or the bench while a game is on. */
  Game,
}

/**
 * The whole app: the start screen, and the sandbox and the game behind it. Back from either
 * goes to the start screen, and from there out of the app.
 *
 * Whether the game is on its setup screen or at the bench is not kept here: it is whether the
 * view model has a game on, so the two can never disagree.
 */
@Composable
fun LockBenchApp(viewModel: LockBenchViewModel = koinViewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  // Fully drawn once the splash lets go: by then the saved bench has been read back.
  ReportDrawnWhen { state.restored }
  var screen by rememberSaveable { mutableStateOf(AppScreen.Home) }
  val home = { screen = AppScreen.Home }
  when {
    // A borrowed bench is shown whatever was last saved here: it is left through the view model.
    state.borrowed || screen == AppScreen.Sandbox -> LockBenchRoute(
      onHome = home,
      viewModel = viewModel,
      onSandbox = { screen = AppScreen.Sandbox },
      onGameBoard = { screen = AppScreen.Game },
    )

    screen == AppScreen.Game -> {
      BackHandler(onBack = home)
      GameSetupRoute(onPlay = viewModel::onGameStarted, onDaily = viewModel::onDailyStarted, onBack = home)
    }

    else -> HomeScreen(
      onSandbox = { screen = AppScreen.Sandbox },
      onGame = { screen = AppScreen.Game },
      onLearn = viewModel::onLessonStarted,
      lessonDone = state.lessonDone,
    )
  }
}
