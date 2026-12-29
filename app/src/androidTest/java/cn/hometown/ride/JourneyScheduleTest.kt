package cn.hometown.ride

import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.hometown.ride.data.rideToday
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test
import java.time.format.DateTimeFormatter

class JourneyScheduleTest {
    @get:Rule val compose = createComposeRule()
    @Test fun sevenDaysAndTimeOnlyPreservePeopleAndNoteAtLargeFont() {
        val draft = JourneyDraft(date=rideToday().toString(),people=3,note="行李一件",time="时间可协商")
        var saved: JourneyDraft? = null
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
                RideTheme { JourneyScheduleSheet(draft,{saved=it},{}) }
            }
        }
        listOf("今天","明天","后天").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        (3L..6L).forEach { compose.onNodeWithText(rideToday().plusDays(it).format(DateTimeFormatter.ofPattern("M/d"))).assertIsDisplayed() }
        compose.onNodeWithText("清除时间").assertIsNotEnabled()
        compose.onNodeWithTag("departure-start").assertIsDisplayed()
        compose.onNodeWithTag("departure-finish").assertIsDisplayed()
        compose.onNodeWithText("几人同行？").assertDoesNotExist()
        compose.onNodeWithText("填写时间说明").assertDoesNotExist()
        compose.onNodeWithText("确定本趟时间").performClick()
        compose.runOnIdle {
            check(saved?.people==3 && saved?.note=="行李一件")
            check(saved?.time=="时间随意")
        }
    }
    @Test fun rightClockOpensOnePickerAndSavesAnExactDeparture() {
        var saved:JourneyDraft?=null
        compose.setContent {RideTheme {JourneyScheduleSheet(JourneyDraft(date=rideToday().toString()),{saved=it},{})}}
        compose.onNodeWithTag("departure-finish").performClick()
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
        onView(withId(android.R.id.button1)).check(doesNotExist())
        compose.onNodeWithTag("departure-start").assertTextContains("--:--")
        compose.onNodeWithTag("departure-finish").assertTextContains("09:00")
        compose.onNodeWithText("清除时间").assertIsEnabled()
        compose.onNodeWithText("确定本趟时间").performClick()
        compose.runOnIdle {check(saved?.time=="09:00 准时出发");check(saved?.departureStart=="");check(saved?.departureFinish=="09:00")}
    }
    @Test fun clearingRemovesBothClocksAndDisablesItself() {
        var saved:JourneyDraft?=null
        compose.setContent {RideTheme {JourneyScheduleSheet(JourneyDraft(date=rideToday().toString(),time="09:00—10:00"),{saved=it},{})}}
        compose.onNodeWithTag("departure-start").assertTextContains("09:00")
        compose.onNodeWithTag("departure-finish").assertTextContains("10:00")
        compose.onNodeWithText("清除时间").performClick().assertIsNotEnabled()
        compose.onNodeWithTag("departure-start").assertTextContains("--:--")
        compose.onNodeWithTag("departure-finish").assertTextContains("--:--")
        compose.onNodeWithText("确定本趟时间").performClick()
        compose.runOnIdle {check(saved?.time=="时间随意")}
    }

}
