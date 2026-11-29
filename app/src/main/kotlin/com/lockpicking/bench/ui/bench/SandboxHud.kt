package com.lockpicking.bench.ui.bench

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.components.BenchButton
import com.lockpicking.bench.ui.components.ControlBar
import com.lockpicking.bench.ui.components.GuidePanel
import com.lockpicking.bench.ui.components.StatusBlock
import com.lockpicking.bench.ui.components.arrive

private val DrawerWidth = 480.dp
private val GuideWidth = 560.dp
private val TopButtonWidth = 96.dp

/** What the sandbox's drawer can do to the bench. */
class SandboxControls(
  val onExplodeChange: (Float) -> Unit,
  val onExplodedToggle: () -> Unit,
  val onHintsToggle: () -> Unit,
  val onGhostToggle: () -> Unit,
  val onReset: () -> Unit,
  val onSwapHands: () -> Unit,
  val onPreset: (CameraPreset) -> Unit,
  val onLock: (LockModel) -> Unit,
  val onHome: () -> Unit,
)

/**
 * The top of the sandbox: what the lock is doing and what to do next, the live numbers, and
 * the buttons for the guide and the drawer.
 */
@Composable
fun RowScope.SandboxTopBar(
  state: BenchUiState,
  meter: FrameMeter,
  telemetry: () -> BenchTelemetry?,
  guideOpen: Boolean,
  drawerOpen: Boolean,
  onGuideToggle: () -> Unit,
  onDrawerToggle: () -> Unit,
) {
  StatusBlock(state.status(), state.swapHands, Modifier.weight(1f).padding(end = 12.dp))
  // Pin lift in millimetres and the plug's angle.
  LiveStatsPill(state.modelInfo, meter, telemetry)
  Row(Modifier.padding(start = 8.dp).width(TopButtonWidth)) {
    BenchButton(stringResource(R.string.control_guide), selected = guideOpen, icon = R.drawable.ic_hud_guide, onClick = onGuideToggle)
  }
  Row(Modifier.padding(start = 8.dp).width(TopButtonWidth)) {
    BenchButton(stringResource(R.string.control_menu), selected = drawerOpen, icon = R.drawable.ic_hud_bench, onClick = onDrawerToggle)
  }
}

/** The sandbox's drawer and guide, when they are open, over the bench. */
@Composable
fun BoxScope.SandboxOverlays(
  state: BenchUiState,
  drawerOpen: Boolean,
  guideOpen: Boolean,
  onGuideClose: () -> Unit,
  controls: SandboxControls,
  onPlaced: (HudPart, Rect) -> Unit,
) {
  if (drawerOpen) {
    ControlBar(
      explode = state.explode,
      exploded = state.exploded,
      hints = state.hints,
      ghost = state.ghost,
      swapHands = state.swapHands,
      preset = state.preset,
      lock = state.lock,
      onExplodeChange = controls.onExplodeChange,
      onExplodedToggle = controls.onExplodedToggle,
      onHintsToggle = controls.onHintsToggle,
      onGhostToggle = controls.onGhostToggle,
      onReset = controls.onReset,
      onSwapHands = controls.onSwapHands,
      onPreset = controls.onPreset,
      onLock = controls.onLock,
      onHome = controls.onHome,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 56.dp)
        .width(DrawerWidth)
        .reportBounds { onPlaced(HudPart.Controls, it) }
        .arrive(),
    )
  }
  // A closed drawer is not in the way of anything.
  DisposableEffect(drawerOpen) { onDispose { onPlaced(HudPart.Controls, Rect.Zero) } }
  if (guideOpen) {
    GuidePanel(
      onClose = onGuideClose,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .padding(top = 56.dp)
        .width(GuideWidth)
        .fillMaxHeight()
        .reportBounds { onPlaced(HudPart.Guide, it) }
        .arrive(),
    )
  }
  DisposableEffect(guideOpen) { onDispose { onPlaced(HudPart.Guide, Rect.Zero) } }
}
