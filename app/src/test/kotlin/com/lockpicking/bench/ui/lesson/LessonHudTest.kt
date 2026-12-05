package com.lockpicking.bench.ui.lesson

import com.lockpicking.bench.domain.lesson.LessonSnag
import com.lockpicking.bench.domain.lesson.LessonStep
import com.lockpicking.bench.ui.bench.HudPart
import com.lockpicking.bench.ui.bench.LessonUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LessonHudTest {
  @Test
  fun `each step points at the zone it is about`() {
    assertEquals(HudPart.Wrench, LessonUiState(LessonStep.Tension).focus)
    assertEquals(HudPart.Pick, LessonUiState(LessonStep.Probe).focus)
    assertEquals(HudPart.Pick, LessonUiState(LessonStep.FindBinding).focus)
    assertEquals(HudPart.Pick, LessonUiState(LessonStep.SetPin).focus)
    assertNull(LessonUiState(LessonStep.Finish).focus)
  }

  @Test
  fun `every snag is put right at the wrench`() {
    LessonSnag.entries.forEach { assertEquals(HudPart.Wrench, LessonUiState(LessonStep.SetPin, snag = it).focus) }
  }

  @Test
  fun `an open lock points nowhere`() = assertNull(LessonUiState(LessonStep.Finish, finished = true).focus)

  @Test
  fun `a stuck step says more, but not over a snag`() {
    LessonStep.entries.forEach { assertNotNull(LessonUiState(it, stuck = true).nudge()) }
    assertNull(LessonUiState(LessonStep.Probe).nudge())
    assertNull(LessonUiState(LessonStep.Probe, snag = LessonSnag.Dropped, stuck = true).nudge())
  }
}
