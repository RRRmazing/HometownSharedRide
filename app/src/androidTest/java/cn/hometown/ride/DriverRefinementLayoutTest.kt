package cn.hometown.ride

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DriverRefinementLayoutTest {
    @get:Rule val compose=createComposeRule()
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun capture(name:String) {
        val image=checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        File(context.getExternalFilesDir(null),"$name.png").outputStream().use {image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun narrowLargeTextRegionSearchCanSelectCity() {
        var result=""
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {RegionPickerPage("选择出发区域",RideState(user=User(id=9999)),{result=it},{})}
        }}}
        compose.onNodeWithText("搜索区域").performTextInput("河源")
        compose.onNodeWithText("河源市",substring=false).performClick()
        compose.onNodeWithText("确定").assertIsEnabled().assertIsDisplayed().performClick()
        compose.runOnIdle {assertEquals("广东省 · 河源市",result)}
        capture("refine-region-320-large")
        context.getSharedPreferences("ride_regions_9999",0).edit().clear().commit()
    }
    @Test fun profileShowsSeparatedSectionsBracketedNamesAndNoCloseFooter() {
        val user=User(id=3,name="盛开的花",role="driver",driver_status="approved",vehicle="白色五座轿车 · 粤P · 尾号268",vouches=listOf(Vouch("刘建国","同村认识多年")))
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {DriverProfile(user,emptyList(),{})}
        }}}
        compose.onNodeWithText("车辆情况").assertIsDisplayed()
        compose.onNodeWithText("未来行程").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("【刘建国】：同村认识多年").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("关闭").assertDoesNotExist()
        capture("refine-profile-320-large")
    }
    @Test fun filterDateAndRideModeHaveNoEditableTextField() {
        compose.setContent {RideTheme {
            var property by remember {mutableStateOf(DemandFilterProperty.ORIGIN)}
            var value by remember {mutableStateOf("")}
            DriverDemandFilters(property,value,{property=it;value=""},{value=it})
        }}
        compose.onNodeWithContentDescription("选择筛选属性").performClick()
        compose.onNodeWithText("日期").performClick()
        compose.onNodeWithContentDescription("选择筛选日期").assertHasClickAction()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithContentDescription("选择筛选属性").performClick()
        compose.onNodeWithText("专车").performClick()
        compose.onNode(hasText("专车") and !hasClickAction()).assertHasNoClickAction()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithContentDescription("选择筛选属性").performClick()
        compose.onNodeWithText("人数").performClick()
        compose.onNodeWithText("1").assertIsDisplayed()
        compose.onNodeWithContentDescription("减少筛选人数").assertIsNotEnabled()
        repeat(9) {compose.onNodeWithContentDescription("增加筛选人数").performClick()}
        compose.onNodeWithText("10").assertIsDisplayed()
        compose.onNodeWithContentDescription("增加筛选人数").assertIsNotEnabled()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }
}
