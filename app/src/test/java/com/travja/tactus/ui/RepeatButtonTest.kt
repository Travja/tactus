package com.travja.tactus.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The practice sheet's steppers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RepeatButtonTest {
    @get:Rule val rule = createComposeRule()

    private var settings = PracticeSettings()

    private fun show() {
        rule.setContent {
            var s by remember { androidx.compose.runtime.mutableStateOf(settings) }
            // PracticeContent scrolls itself, like the real sheet.
            PracticeContent(s, Rhythm.of(4, 4), active = false, onChange = { s = it.normalized(20, 400); settings = s }, onStart = {})
        }
    }

    private val plus get() = rule.onNodeWithContentDescription("Increase Goal tempo")

    private fun tap() = plus.performTouchInput { down(center); advanceEventTime(40); up() }

    @Test fun `each quick tap steps once`() {
        show()
        repeat(3) { tap(); rule.waitForIdle() }
        assertEquals(123, settings.goalBpm)
    }

    @Test fun `holding repeats, and taps right after a hold still work`() {
        show()
        plus.performTouchInput { down(center); advanceEventTime(1500); up() }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val afterHold = settings.goalBpm
        assertTrue("hold should repeat several times, got $afterHold", afterHold > 125)
        repeat(3) { tap(); rule.waitForIdle() }
        assertEquals(afterHold + 3, settings.goalBpm)
    }

    @Test fun `accessibility click steps once`() {
        show()
        plus.performClick()
        rule.waitForIdle()
        assertEquals(121, settings.goalBpm)
    }
}
