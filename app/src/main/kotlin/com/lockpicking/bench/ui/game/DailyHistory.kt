package com.lockpicking.bench.ui.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockpicking.bench.R
import com.lockpicking.bench.data.DailyRecord
import com.lockpicking.bench.domain.game.DailyLock
import com.lockpicking.bench.ui.components.Panel
import com.lockpicking.bench.ui.components.arrive
import com.lockpicking.bench.ui.components.formatGameTime
import com.lockpicking.bench.ui.components.label
import com.lockpicking.bench.ui.components.thumbnail
import com.lockpicking.bench.ui.theme.BenchColors
import com.lockpicking.bench.ui.theme.BenchType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val DateWidth = 120.dp
private val TimeWidth = 76.dp
private val RakedWidth = 56.dp

/** Every daily lock that has been tried, the latest first: which lock it was, and how the try went. */
@Composable
fun DailyHistory(history: List<DailyRecord>, modifier: Modifier = Modifier) {
  val locale = LocalConfiguration.current.locales[0]
  val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
  Panel(modifier.fillMaxWidth().arrive()) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(history, key = { it.day }) { record -> DayRow(record, LocalDate.ofEpochDay(record.day).format(dates)) }
    }
  }
}

@Composable
private fun DayRow(record: DailyRecord, date: String) {
  val lock = remember(record.day) { DailyLock.of(record.day) }
  val lockName = stringResource(lock.lock.label)
  val tierName = stringResource(lock.tier.label)
  val time = record.millis?.let { formatGameTime(it) }
  val description = if (time != null) {
    stringResource(R.string.cd_history_day, date, lockName, tierName, time, record.stars)
  } else {
    stringResource(R.string.cd_history_given_up, date, lockName, tierName)
  }
  Row(
    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(date, Modifier.width(DateWidth), style = BenchType.Readout, color = BenchColors.Dim, maxLines = 1)
    Image(painterResource(lock.lock.thumbnail), contentDescription = null, modifier = Modifier.size(24.dp))
    Text(
      stringResource(R.string.setup_daily_lock, lockName, tierName),
      Modifier.weight(1f),
      style = BenchType.Button,
      color = BenchColors.Text,
      maxLines = 1,
    )
    Text(
      if (record.raked) stringResource(R.string.history_raked) else "",
      Modifier.width(RakedWidth),
      style = BenchType.Small,
      color = BenchColors.Dim,
    )
    Text(
      time ?: stringResource(R.string.daily_given_up),
      Modifier.width(TimeWidth),
      style = BenchType.Readout,
      color = if (record.opened) BenchColors.Text else BenchColors.Dim,
      textAlign = TextAlign.End,
      maxLines = 1,
    )
    Stars(record.stars)
  }
}
