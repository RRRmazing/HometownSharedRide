package cn.hometown.ride

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.hometown.ride.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Real repository + Compose + isolated PostgreSQL; never a real phone or cloud account. */
class IntentFlowIntegrationTest:MapUiHarness() {
    @get:Rule val compose=createComposeRule()
    private class TestApplication(context:Context):Application() {
        private val folder=File(context.filesDir,"intent-flow-${System.nanoTime()}")
        init {attachBaseContext(context)}
        override fun getApplicationContext():Context=this
        override fun getFilesDir():File=folder.apply {mkdirs()}
    }
    @Test fun sendConfirmCancelAndRequoteMoveBetweenPagesAndUpdateSeats() {
        status("Isolated flow started; test storage and local API only")
        val emulator=android.os.Build.MODEL.contains("sdk",ignoreCase=true) || android.os.Build.FINGERPRINT.contains("generic")
        check(emulator || (packageName=="cn.hometown.ride.devicecheck" && arguments.getString("allowPhoneIsolatedFlow")=="yes"))
        check(backendUrl.startsWith("http://127.0.0.1:"))
        val passenger=JSONObject(request("auth/register",body=JSONObject().put("phone","13900999001").put("password","hometown123").put("name","流转乘客"))).getString("token")
        val driver=apiToken("13800000003")
        val day=LocalDate.now().plusDays(60).toString()
        val oid=JSONArray(request("demands",passenger,JSONObject().put("visibility","all").put("items",JSONArray().put(JSONObject()
            .put("date",day).put("time_window","下午").put("origin","流转起点区域").put("destination","流转终点区域").put("people",1)
            .put("pickup","流转起点东门 (23.700000,114.700000)").put("dropoff","流转终点南门 (23.000000,113.400000)"))))).getJSONObject(0).getInt("id")
        val tid=JSONObject(request("trips",driver,JSONObject().put("date",day).put("time_window","下午").put("origin","流转起点区域").put("destination","流转终点区域").put("capacity",3))).getInt("id")
        status("Dedicated local fixtures created")
        lateinit var model:RideViewModel
        instrumentation.runOnMainSync {model=RideViewModel(TestApplication(instrumentation.targetContext))}
        await {model.state.value.initialized}
        instrumentation.runOnMainSync {model.login(backendUrl,"13800000003","hometown123",null)}
        await {model.state.value.user!=null && !model.state.value.busy}
        assertTrue(findingPassengerDemands(model.state.value).any {it.id==oid})
        var page by mutableStateOf("compose")
        compose.setContent {val state by model.state.collectAsState();RideTheme {
            when(page) {
                "compose"->state.demands.find {it.id==oid}?.let {DriverIntentComposer(it,state,model,{page="intents"},{page=it})}
                "intents"->DriverSentIntentsTab(state,model,{page=it})
                "orders"->DriverOrdersTab(state,model,{page=it})
                else->if(page.startsWith("place/"))PlaceViewPage(android.net.Uri.decode(page.substringAfter("place/")),model) {page="intents"}
                    else state.interests.find {it.occurrence_id==oid}?.let {DriverIntentDetails(it,state,model,{page="intents"},{page=it})}
            }
        }}
        compose.waitUntil(10000) {model.state.value.demandDetail?.id==oid && !model.state.value.busy}
        compose.onNodeWithText("流转起点东门",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("本次总价（元）").performScrollTo().performTextInput("150")
        compose.onNodeWithText("发送报价与搭载意向").performClick()
        compose.waitUntil(30000) {page=="intents" && !model.state.value.busy}
        val iid=model.state.value.interests.first {it.occurrence_id==oid}.id
        assertFalse(findingPassengerDemands(model.state.value).any {it.id==oid})
        assertEquals(1,sentIntentEntries(model.state.value).count {it.interest.occurrence_id==oid})
        compose.onNodeWithText("流转乘客").assertIsDisplayed().performClick()
        compose.onNodeWithText("我的搭载意向").assertIsDisplayed()
        compose.onNodeWithText("流转起点东门",useUnmergedTree=true).performClick()
        compose.onNodeWithText("其他APP打开").assertIsDisplayed()
        compose.onNodeWithText("使用此地点").assertDoesNotExist()
        capture("readonly-map")
        val aid=JSONObject(request("interests/$iid/accept",passenger,JSONObject().put("expected_price_cents",15000))).getInt("id")
        compose.runOnIdle {page="interest/$iid";model.refresh()}
        compose.waitUntil(30000) {model.state.value.agreements.any {it.id==aid && it.status=="confirmed"} && !model.state.value.busy}
        compose.onNodeWithText("正在生效",substring=true).assertIsDisplayed()
        assertFalse(sentIntentEntries(model.state.value).any {it.interest.occurrence_id==oid})
        assertEquals(1,model.state.value.myTrips.first {it.id==tid}.reserved)
        compose.runOnIdle {page="orders"}
        compose.onNode(hasText("已约 1 人 · 余 2 座") and hasText("流转起点区域")).performScrollTo().assertIsDisplayed()
        capture("confirmed-seats")
        request("agreements/$aid/cancel",passenger,JSONObject())
        compose.runOnIdle {model.refresh()}
        compose.waitUntil(30000) {model.state.value.agreements.any {it.id==aid && it.status=="cancelled"} && !model.state.value.busy}
        assertTrue(findingPassengerDemands(model.state.value).any {it.id==oid})
        assertFalse(sentIntentEntries(model.state.value).any {it.interest.occurrence_id==oid})
        assertEquals(0,model.state.value.myTrips.first {it.id==tid}.reserved)
        compose.runOnIdle {page="intents"}
        compose.onNodeWithText("流转乘客").assertDoesNotExist()
        compose.runOnIdle {page="compose"}
        compose.onNodeWithText("发送报价与搭载意向").performClick()
        compose.waitUntil(30000) {page=="intents" && !model.state.value.busy}
        assertTrue(sentIntentEntries(model.state.value).any {it.interest.occurrence_id==oid})
        assertEquals(0,model.state.value.myTrips.first {it.id==tid}.reserved)
        status("Send -> My intents; accept -> active order with 1 reserved seat; cancel -> finding restored with 0 reserved seats; explicit requote -> My intents without reserving a seat; readonly map verified")
    }
    private fun await(condition:()->Boolean) {
        val deadline=System.currentTimeMillis()+30000
        while(!condition() && System.currentTimeMillis()<deadline)Thread.sleep(50)
        check(condition()) {"Isolated view model did not finish loading"}
    }
    private fun capture(name:String) {
        compose.waitForIdle();Thread.sleep(350)
        val image=checkNotNull(automation.takeScreenshot())
        File(instrumentation.targetContext.filesDir,"intent-flow-$name.png").outputStream().use {image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
}
