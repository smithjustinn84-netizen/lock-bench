package com.lockpicking.bench.domain.game

/** Which day it is where the player is, as days since 1970-01-01. Apart from [GameClock], which has no date. */
fun interface GameCalendar {
  fun today(): Long
}
