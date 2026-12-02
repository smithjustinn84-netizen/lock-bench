package com.lockpicking.bench.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchType

private val BlueprintWidth = 208.dp
private val BlueprintHeight = 108.dp

private data class GuideEntry(
  @param:StringRes val title: Int,
  @param:StringRes val body: Int,
  val diagram: GuideDiagram? = null,
)

/** The guide's sections, in reading order: a heading, its paragraph, and an optional blueprint diagram. */
private val GuideSections = listOf(
  GuideEntry(R.string.guide_rules_title, R.string.guide_rules_body),
  GuideEntry(R.string.guide_parts_title, R.string.guide_parts_body, GuideDiagram.Parts),
  GuideEntry(R.string.guide_shear_title, R.string.guide_shear_body, GuideDiagram.Shear),
  GuideEntry(R.string.guide_binding_title, R.string.guide_binding_body, GuideDiagram.Binding),
  GuideEntry(R.string.guide_tension_title, R.string.guide_tension_body, GuideDiagram.Tension),
  GuideEntry(R.string.guide_spool_title, R.string.guide_spool_body, GuideDiagram.Spool),
  GuideEntry(R.string.guide_mushroom_title, R.string.guide_mushroom_body, GuideDiagram.Mushroom),
  GuideEntry(R.string.guide_serrated_title, R.string.guide_serrated_body, GuideDiagram.Serrated),
  GuideEntry(R.string.guide_rake_title, R.string.guide_rake_body, GuideDiagram.Rake),
)

/**
 * A short locksport primer: what the parts in the cutaway are and why picking works. The long
 * version is docs/LOCKSPORT.md. Back closes it, as does [onClose].
 */
@Composable
fun GuidePanel(onClose: () -> Unit, modifier: Modifier = Modifier) {
  BackHandler(onBack = onClose)
  Panel(modifier) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          stringResource(R.string.guide_title),
          style = BenchType.Headline,
          color = BenchColors.Text,
          modifier = Modifier.weight(1f).semantics { heading() },
        )
        Row(Modifier.width(96.dp)) {
          BenchButton(stringResource(R.string.control_close), onClick = onClose)
        }
      }
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        GuideSections.forEach { entry -> GuideSection(entry) }
        Text(stringResource(R.string.guide_more), style = BenchType.Small, color = BenchColors.Dim)
      }
    }
  }
}

@Composable
private fun GuideSection(entry: GuideEntry) {
  Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        stringResource(entry.title),
        style = BenchType.Label,
        color = BenchColors.Brass,
        modifier = Modifier.semantics { heading() },
      )
      Text(stringResource(entry.body), style = BenchType.Readout, color = BenchColors.Text)
    }
    if (entry.diagram != null) {
      GuideBlueprint(
        diagram = entry.diagram,
        modifier = Modifier.width(BlueprintWidth).height(BlueprintHeight),
      )
    }
  }
}
