package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.StepTimer

class OvenReminderTest {

  private fun step(
    index: Int,
    timerMin: Int? = null,
    oven: OvenSetting? = null,
    background: Boolean = false
  ) = StepView(
    index = index,
    id = "s${index + 1}",
    action = "prep",
    segments = emptyList(),
    ingredients = emptyList(),
    timers = listOfNotNull(timerMin?.let { StepTimer(minSec = it * 60) }),
    heat = "",
    oven = oven,
    tools = emptyList(),
    background = background,
    after = emptyList(),
    section = "",
    cue = "",
    fromText = false
  )

  private val fan180 = OvenSetting(celsius = 180, mode = "fan")

  @Test
  fun `the banner sits on the step from which the work until the oven reaches the preheat time`() {
    // Backwards from the oven: step 2 (untimed, 3 min) + step 1 (5) = 8 < 12; + step 0 (10) = 18.
    val steps = listOf(
      step(0, timerMin = 10),
      step(1, timerMin = 5),
      step(2),
      step(3, oven = fan180)
    )
    val r = CookingFlow.ovenReminder(steps)!!
    assertEquals(0, r.stepIndex)
    assertEquals(180, r.oven.celsius)
    assertEquals("fan", r.oven.mode)
  }

  @Test
  fun `the sum is taken backwards from the oven step`() {
    val steps = listOf(
      step(0, timerMin = 20),
      step(1, timerMin = 15), // 15 ≥ 12: switch the oven on during this step
      step(2, oven = fan180)
    )
    assertEquals(1, CookingFlow.ovenReminder(steps)!!.stepIndex)
    // A longer preheat (the vocabulary or the recipe says so) moves it further back.
    assertEquals(0, CookingFlow.ovenReminder(steps, preheatMinutes = 20)!!.stepIndex)
  }

  @Test
  fun `the oven waits for the background step, the hands do not`() {
    val steps = listOf(
      step(0, timerMin = 12),
      step(1, timerMin = 30, background = true),
      step(2, timerMin = 5),
      step(3, oven = fan180)
    )
    // s2 ends at 42, so the oven goes on at 30: 18 minutes into s3, which began at 12.
    val r = CookingFlow.ovenReminder(steps)!!
    assertEquals(2, r.stepIndex)
    assertEquals(18, r.minutesLater)
  }

  @Test
  fun `short work before the oven means switching it on at the first step`() {
    val steps = listOf(step(0, timerMin = 2), step(1, oven = fan180))
    assertEquals(0, CookingFlow.ovenReminder(steps)!!.stepIndex)
  }

  @Test
  fun `no reminder without an oven step, for an oven first step, or without preheating`() {
    assertNull(CookingFlow.ovenReminder(listOf(step(0, timerMin = 5), step(1))))
    assertNull(CookingFlow.ovenReminder(listOf(step(0, oven = fan180), step(1))))
    val noPreheat = OvenSetting(celsius = 200, preheat = false)
    assertNull(CookingFlow.ovenReminder(listOf(step(0, timerMin = 20), step(1, oven = noPreheat))))
  }

  @Test
  fun `dough that rises for two hours needs the oven near the end of it`() {
    val steps = listOf(step(0), step(1, timerMin = 120, background = true), step(2, oven = fan180))
    val r = CookingFlow.ovenReminder(steps)!!
    assertEquals(1, r.stepIndex)
    assertEquals(108, r.minutesLater)
    assertEquals(123, CookingFlow.ovenHint(steps)!!.minutesUntil)
  }
}
