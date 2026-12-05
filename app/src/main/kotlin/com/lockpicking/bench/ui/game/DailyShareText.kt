package com.lockpicking.bench.ui.game

import android.content.Context
import android.content.Intent
import com.lockpicking.bench.R
import com.lockpicking.bench.domain.game.DailyShare
import com.lockpicking.bench.ui.components.formatGameTime
import com.lockpicking.bench.ui.components.label
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * [share] as a few lines of plain text, the same in any app it is sent to: which daily it was,
 * the lock and tier, the time and stars, and the streak.
 */
fun Context.dailyShareText(share: DailyShare): String {
  val locale = resources.configuration.locales[0]
  val date = LocalDate.ofEpochDay(share.lock.day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
  val title = share.number?.let { getString(R.string.share_daily_numbered, it, date) } ?: getString(R.string.share_daily_unnumbered, date)
  val lock = getString(R.string.setup_daily_lock, getString(share.lock.lock.label), getString(share.lock.tier.label))
  val opened = getString(
    if (share.raked) R.string.share_daily_opened_raked else R.string.share_daily_opened,
    formatGameTime(share.millis),
    share.starLine,
  )
  val streak = resources.getQuantityString(R.plurals.share_daily_streak, share.streak, share.streak)
  return listOf(title, lock, opened, streak).joinToString("\n")
}

/** Opens the system share sheet with [share]'s text. */
fun Context.shareDaily(share: DailyShare) {
  val send = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_TEXT, dailyShareText(share))
  }
  startActivity(Intent.createChooser(send, getString(R.string.share_daily_chooser)))
}
