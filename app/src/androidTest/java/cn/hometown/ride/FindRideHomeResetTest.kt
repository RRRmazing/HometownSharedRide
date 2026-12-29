package cn.hometown.ride

import android.app.Application
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import cn.hometown.ride.ui.*
import cn.hometown.ride.data.savedPlaceTitle
import cn.hometown.ride.data.savedValue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** Production composer with an isolated local seed; never submits or rewrites the user's draft. */
class FindRideHomeResetTest:MapUiHarness() {
    @get:Rule val compose=createComposeRule()

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun equalHomeGapsAndClearRestoresDevicePickupWithoutStaleWrites() {
        org.junit.Assume.assumeTrue("Use PhysicalHomeResetTest on the phone",shell("getprop ro.kernel.qemu")=="1")
        val store=ViewModelStore()
        lateinit var vm:RideViewModel
        instrumentation.runOnMainSync {
            vm=RideViewModel(instrumentation.targetContext.applicationContext as Application)
            store.put("home-reset",vm)
        }
        try {
            val arm=Build.SUPPORTED_ABIS.first().startsWith("arm") && BuildConfig.AMAP_ANDROID_KEY.isNotBlank()
            if(arm)compose.waitUntil(10000) {vm.mapConsent.value}
            compose.setContent {RideTheme {
                Scaffold(bottomBar={NavigationBar(Modifier.testTag("test-bottom-nav")) {
                    NavigationBarItem(selected=true,onClick={},icon={},label={Text("找车")})
                }}) {padding->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        JourneyComposer(RideState(initialized=true,demandPairs=true),vm,{},seed=JourneyDraft())
                    }
                }
            }}
            fun pickup()=compose.onNodeWithContentDescription("上车地点").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            fun measureGaps() {
                compose.waitForIdle()
                val a=compose.onNodeWithTag("home-journey-card").fetchSemanticsNode().boundsInRoot
                val b=compose.onNodeWithTag("home-drivers-card").fetchSemanticsNode().boundsInRoot
                val nav=compose.onNodeWithTag("test-bottom-nav").fetchSemanticsNode().boundsInRoot
                check(abs((b.top-a.bottom)-(nav.top-b.bottom))<=2f) {"Home gaps differ: ${b.top-a.bottom} / ${nav.top-b.bottom}"}
            }
            fun manual(label:String,value:String) {
                compose.onNodeWithContentDescription(label).performClick()
                compose.onNodeWithText("找不到地点？手动填写").performClick()
                compose.onNodeWithText("地点名称或地址").performTextReplacement(value)
                compose.onNodeWithText("使用此地点").performClick()
                compose.waitForIdle()
            }
            if(arm) {
                compose.waitUntil(25000) {vm.recentDevicePlace()!=null}
                compose.waitUntil(3000) {pickup().isNotBlank()}
            }
            measureGaps()
            val initialTop=compose.onNodeWithContentDescription("出行面板拖动提示").fetchSemanticsNode().boundsInRoot.top
            compose.onNodeWithText("包整车").performClick()
            compose.onNodeWithContentDescription("增加人数").performClick()
            manual("上车地点","手选起点不能冒充设备定位")
            manual("下车地点","本机回归终点")
            compose.onNodeWithText("什么时候出发？").assertExists()
            back();compose.waitForIdle()
            val readyTop=compose.onNodeWithContentDescription("出行面板拖动提示").fetchSemanticsNode().boundsInRoot.top
            check(abs(readyTop-initialTop)<=2f) {"Default and ready panel heights differ: $initialTop / $readyTop"}
            if(arm) {
                compose.onNodeWithContentDescription("定位并设为上车点").performClick()
                manual("上车地点","后选地点优先于旧定位")
                Thread.sleep(1500)
                check(pickup()=="后选地点优先于旧定位")
            }
            repeat(3) {
                val started=SystemClock.elapsedRealtime()
                compose.onNodeWithText("清除已填信息").performClick()
                compose.waitForIdle()
                compose.onNodeWithText("想要去哪儿？").assertExists()
                compose.onNodeWithText("选择出行时间").assertExists()
                compose.onNodeWithText("1人").assertExists()
                compose.onNodeWithText("拼车").assertIsSelected()
                if(arm) {
                    val device=checkNotNull(vm.recentDevicePlace())
                    check(pickup()==savedPlaceTitle(device.savedValue()))
                    check(SystemClock.elapsedRealtime()-started<2500) {"Clear waited on a new location request"}
                    compose.onNodeWithText("正在定位…").assertDoesNotExist()
                    compose.onNodeWithText("无法识别此处地址，请重试或点击填写地点").assertDoesNotExist()
                }
                measureGaps()
            }
            Thread.sleep(700);measureGaps();screenshot(if(arm)"physical-home-clear-equal-gaps"else"emulator-home-clear-equal-gaps")
            status("Home gaps equal; ready panel keeps its height; clear resets fields"+if(arm)"; device pickup restored immediately on three clears, manual pickup survives older location, no real draft or demands submitted"else"; SDK location requires ARM phone")
        } finally {instrumentation.runOnMainSync {store.clear()}}
    }
}
