package cn.hometown.ride

import android.app.Application
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import java.io.File

/** Compose-only fixtures on a dedicated emulator; no real-account actions. */
class PassengerPlacesLayoutTest {
    @get:Rule val compose=createComposeRule()
    private class LayoutApplication(context: Context):Application() { init { attachBaseContext(context) } }
    private fun vm()=RideViewModel(LayoutApplication(InstrumentationRegistry.getInstrumentation().context))
    @Before fun emulatorOnly() {
        val output=InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("getprop ro.kernel.qemu")
        val value=ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use {it.readText().trim()}
        check(value=="1") {"Run layout fixtures only on a dedicated emulator"}
    }
    private val demand=Demand().copy(id=7,owner_id=1,pickup="镇口便利店东门 (23.700000,114.700000)",dropoff="学校南门 (23.000000,113.400000)")
    private val intent=Interest(id=1,occurrence_id=7,driver_name="车主甲",date="2027-01-03",time_window="下午",origin="粗略起点区域",destination="粗略终点区域",total_price_cents=13900,status="open")
    private val conversation=Conversation(id=1,occurrence_id=7,other_name="车主甲",date="2027-01-03",time_window="下午",origin="粗略起点区域",destination="粗略终点区域",last_text="可以顺路接你")
    private val state=RideState(user=User(id=1),myDemands=listOf(demand),interests=listOf(intent),conversations=listOf(conversation))
    private fun capture(name:String) {
        compose.waitForIdle()
        Thread.sleep(350) // Let the compositor present the frame before capture.
        val image=checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        val folder=InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(folder,"places-$name.png").outputStream().use {image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    }
    private fun exactStopsVisible() {
        compose.onNodeWithText("镇口便利店东门").assertIsDisplayed()
        compose.onNodeWithText("学校南门").assertIsDisplayed()
        compose.onNodeWithContentDescription("上车点").assertExists()
        compose.onNodeWithContentDescription("下车点").assertExists()
        compose.onNodeWithText("粗略起点区域 → 粗略终点区域").assertDoesNotExist()
        compose.onNodeWithText("23.700000",substring=true).assertDoesNotExist()
    }
    @Test fun driverPublishActionIsAvailableOnEveryJourneyTabAtLargeFont() {
        val model=vm();var opened=""
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {JourneyIndex(RideState(user=User(id=3,role="driver",driver_status="approved")),model,{opened=it})}
        }}}
        for(tab in listOf("有效订单","出行计划","我的意向","乘客意向")) {
            compose.onNodeWithText(tab).performScrollTo().performClick()
            compose.onNodeWithContentDescription("发布新行程").assertIsDisplayed().performClick()
            compose.runOnIdle {assertEquals("publish",opened);opened=""}
        }
        capture("driver-tabs")
    }
    @Test fun passengerIntentListUsesTwoPreciseRows() {
        val model=vm()
        compose.setContent {RideTheme {Box(Modifier.width(320.dp).height(640.dp)) {JourneyIndex(state,model,{},initialTab=2)}}}
        exactStopsVisible()
        capture("intent-list")
    }
    @Test fun passengerIntentDetailsUsePreciseStopsAtLargeFont() {
        val model=vm()
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {DriverIntentDetails(intent,state,model,{},{})}
        }}}
        exactStopsVisible()
        capture("intent-detail-large")
    }
    @Test fun passengerConversationListUsesPreciseStopsAtLargeFont() {
        val model=vm()
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {ConversationListPage(state,model,{},false)}
        }}}
        exactStopsVisible()
        capture("conversation-list-large")
    }
    @Test fun passengerChatHeaderUsesPreciseStopsAtLargeFont() {
        val model=vm()
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {ChatPage(1,state.copy(chatId=1),model,{},{})}
        }}}
        exactStopsVisible()
        compose.onNodeWithText("发送消息").assertIsDisplayed()
        capture("chat-header-large")
    }
    @Test fun driverIntentCardUsesTwoRegionRowsWithoutPreciseStops() {
        compose.setContent {RideTheme {DriverIntentCard(intent,passenger=true) {}}}
        compose.onNodeWithText("粗略起点区域").assertIsDisplayed()
        compose.onNodeWithText("粗略终点区域").assertIsDisplayed()
        compose.onNodeWithContentDescription("上车点").assertDoesNotExist()
    }
    @Test fun driverConversationFilterShowsOnlySelectedNatureAtLargeFont() {
        val model=vm()
        val quote=intent.copy(driver_id=3)
        val chats=listOf(conversation.copy(other_id=1,interest_id=1,other_name="报价乘客"),conversation.copy(id=2,other_id=2,other_name="订单乘客",occurrence_id=8))
        val order=Agreement().copy(id=9,driver_id=3,passenger_id=2,occurrence_id=8,status="confirmed")
        val driver=RideState(user=User(id=3,role="driver",driver_status="approved"),interests=listOf(quote),agreements=listOf(order),conversations=chats)
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {ConversationListPage(driver,model,{},false)}
        }}}
        compose.onNodeWithContentDescription("筛选对话性质").performClick()
        compose.onAllNodesWithText("我的意向").onLast().performClick()
        compose.onNodeWithText("【报价乘客】").assertIsDisplayed()
        compose.onNodeWithText("【订单乘客】").assertDoesNotExist()
        capture("driver-filter-large")
        compose.onNodeWithContentDescription("筛选对话性质").performClick()
        compose.onAllNodesWithText("有效订单").onLast().performClick()
        compose.onNodeWithText("【订单乘客】").assertIsDisplayed()
        compose.onNodeWithText("【报价乘客】").assertDoesNotExist()
    }
    @Test fun passengerFilterOffersOnlyPassengerCategories() {
        val model=vm()
        compose.setContent {RideTheme {ConversationListPage(state,model,{},false)}}
        compose.onNodeWithContentDescription("筛选对话性质").performClick()
        for(label in listOf("有效订单","车主意向","我的邀请"))compose.onAllNodesWithText(label).onLast().assertIsDisplayed()
        for(label in listOf("熟人认证","乘客意向","我的意向"))compose.onNodeWithText(label).assertDoesNotExist()
    }
    @Test fun mapViewerIsReadOnlyAndExternalMapsActionFitsLargeFont() {
        var returned=false
        val model=vm()
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {PlaceViewPage(demand.pickup,model) {returned=true}}
        }}}
        compose.onNodeWithText("其他APP打开").assertIsDisplayed()
        compose.onNodeWithText("镇口便利店东门").assertIsDisplayed()
        compose.onNodeWithText("使用此地点").assertDoesNotExist()
        compose.onNodeWithText("搜索地点").assertDoesNotExist()
        capture("readonly-map-large")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.runOnIdle {assertEquals(true,returned)}
    }
    @Test fun regionAndPrecisePlaceShareOneTappableStrip() {
        var route=""
        compose.setContent {RideTheme {PlaceStrip("粗略起点区域",demand.pickup,true) {route=it}}}
        compose.onNodeWithText("粗略起点区域",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("镇口便利店东门",useUnmergedTree=true).assertIsDisplayed().performClick()
        compose.runOnIdle {assertEquals(placeViewRoute(demand.pickup),route)}
    }
    private fun orderEntryLabelUpdates(driver:Boolean) {
        val model=vm();var opened=""
        val order=Agreement().copy(id=42,driver_id=3,passenger_id=1,occurrence_id=7,status="pending",source="driver_offer")
        val chat=conversation.copy(interest_id=1,total_price_cents=13900,other_id=if(driver)1 else 3)
        val snapshot=mutableStateOf(state.copy(user=if(driver)User(id=3,role="driver",driver_status="approved")else User(id=1),conversations=listOf(chat),agreements=listOf(order)))
        compose.setContent {RideTheme {ChatPage(1,snapshot.value,model,{}, {opened=it})}}
        compose.onNodeWithText("查看搭载意向").assertIsDisplayed()
        compose.runOnIdle {snapshot.value=snapshot.value.copy(agreements=listOf(order.copy(status="confirmed")))}
        compose.onNodeWithText("查看搭载意向").assertDoesNotExist()
        compose.onNodeWithText("查看行程订单").assertIsDisplayed().performClick()
        compose.runOnIdle {assertEquals("interest/1",opened)}
    }
    @Test fun passengerChatEntryRenamesAfterConfirmationWithoutChangingNavigation()=orderEntryLabelUpdates(false)
    @Test fun driverChatEntryRenamesAfterConfirmationWithoutChangingNavigation()=orderEntryLabelUpdates(true)
}
