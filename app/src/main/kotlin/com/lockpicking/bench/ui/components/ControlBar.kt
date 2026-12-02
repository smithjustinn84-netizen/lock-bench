package com.lockpicking.bench.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.model.LockModel
import com.lockpicking.bench.ui.bench.CameraPreset
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchType

/** Small enough for four locks and their names in one row of the drawer. */
private val LockThumbSize = 20.dp

/**
 * The sandbox's drawer: explode slider, the bench toggles, the camera presets, which hand does
 * what, which lock is on the bench, and the way back to the start screen.
 */
@Composable
fun ControlBar(
  explode: Float,
  exploded: Boolean,
  hints: Boolean,
  ghost: Boolean,
  swapHands: Boolean,
  preset: CameraPreset,
  lock: LockModel,
  onExplodeChange: (Float) -> Unit,
  onExplodedToggle: () -> Unit,
  onHintsToggle: () -> Unit,
  onGhostToggle: () -> Unit,
  onReset: () -> Unit,
  onSwapHands: () -> Unit,
  onPreset: (CameraPreset) -> Unit,
  onLock: (LockModel) -> Unit,
  onHome: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Panel(modifier) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      ExplodeSlider(explode, onExplodeChange)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BenchToggle(stringResource(R.string.control_hints), hints, icon = R.drawable.ic_control_hints, onClick = onHintsToggle)
        BenchToggle(stringResource(R.string.control_ghost), ghost, icon = R.drawable.ic_control_ghost, onClick = onGhostToggle)
        BenchToggle(stringResource(R.string.control_exploded), exploded, icon = R.drawable.ic_control_exploded, onClick = onExplodedToggle)
        BenchButton(stringResource(R.string.control_reset), icon = R.drawable.ic_control_reset, onClick = onReset)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CameraPreset.entries.filter { it.inDrawer }.forEach { option ->
          BenchButton(stringResource(option.label), selected = option == preset, icon = option.icon) { onPreset(option) }
        }
        BenchToggle(stringResource(R.string.control_swap), swapHands, icon = R.drawable.ic_control_swap, onClick = onSwapHands)
      }
      Box(Modifier.fillMaxWidth().padding(vertical = 1.dp).height(1.dp).background(BenchColors.Hairline.copy(alpha = 0.75f)))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // No label: four names need the whole row, and the pictures say what they are.
        LockModel.entries.forEach { option ->
          BenchButton(
            stringResource(option.label),
            selected = option == lock,
            thumbnail = option.thumbnail,
            thumbnailSize = LockThumbSize,
          ) { onLock(option) }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.control_leave), style = BenchType.Label, color = BenchColors.Dim, modifier = Modifier.width(58.dp))
        BenchButton(stringResource(R.string.control_home), onClick = onHome)
      }
    }
  }
}

@Composable
private fun ExplodeSlider(explode: Float, onExplodeChange: (Float) -> Unit) {
  val description = stringResource(R.string.cd_explode_slider)
  Row(Modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(R.string.control_explode), style = BenchType.Label, color = BenchColors.Dim, modifier = Modifier.width(58.dp))
    Slider(
      value = explode,
      onValueChange = onExplodeChange,
      valueRange = 0f..1f,
      modifier = Modifier
        .weight(1f)
        .semantics { contentDescription = description },
      colors = SliderDefaults.colors(
        thumbColor = BenchColors.Brass,
        activeTrackColor = BenchColors.Brass,
        inactiveTrackColor = BenchColors.Hairline,
      ),
    )
    Text(
      stringResource(R.string.percent, (explode * 100).toInt()),
      style = BenchType.Readout,
      color = BenchColors.Text,
      textAlign = TextAlign.End,
      modifier = Modifier.width(44.dp),
    )
  }
}

/** The vector glyph drawn beside each camera preset in the drawer. */
private val CameraPreset.icon: Int
  get() = when (this) {
    CameraPreset.Isometric -> R.drawable.ic_cam_iso
    CameraPreset.KeywayFront, CameraPreset.Blind -> R.drawable.ic_cam_keyway
    CameraPreset.ShearSide -> R.drawable.ic_cam_shear
  }
