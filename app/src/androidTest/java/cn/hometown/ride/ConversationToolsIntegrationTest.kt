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

/** Dedicated emulator and local PostgreSQL only; never uses a phone or cloud account. */
class ConversationToolsIntegrationTest:NativeUiHarness() {
    @get:Rule val compose=createComposeRule()
    private class TestApplication(context:Context):Application() {
        private val folder=File(context.filesDir,"conversation-tools-${System.nanoTime()}")
        init {attachBaseContext(context)}
        override fun getApplicationContext():Context=this
        override fun getFilesDir():File=folder.apply {mkdirs()}
    }
    private fun await(condition:()->Boolean) {
        val until=System.currentTimeMillis()+30000
        while(!condition() && System.currentTimeMillis()<until)Thread.sleep(50)
        check(condition()) {"Local conversation state did not update"}
    }
    private fun capture(name:String) {
        compose.waitForIdle();Thread.sleep(350)
        val image=checkNotNull(automation.takeScreenshot())
        File(instrumentation.targetContext.filesDir,"conversation-tools-$name.png").outputStream().use {image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
    @Test fun filterSameTripSwipePinAndKeepLatestMessageVisibleAtTop() {
        check(android.os.Build.MODEL.contains("sdk",true) || android.os.Build.FINGERPRINT.contains("generic"))
        check(backendUrl.startsWith("http://127.0.0.1:"))
        val day=LocalDate.now().plusDays(60).toString()
        fun register(phone:String,name:String)=JSONObject(request("auth/register",body=JSONObject().put("phone",phone).put("name",name).put("password","hometown123"))).getString("token")
        val passengerA=register("13900999011","同车小谢");val passengerB=register("13900999012","同车小梅")
        val driver=JSONObject(request("auth/login",body=JSONObject().put("phone","13800000003").put("password","hometown123"))).getString("token")
        val tid=JSONObject(request("trips",driver,JSONObject().put("date",day).put("time_window","下午").put("origin","同车起点区域").put("destination","同车终点区域").put("capacity",3))).getInt("id")
        fun quote(passenger:String):JSONObject {
            val oid=JSONArray(request("demands",passenger,JSONObject().put("visibility","drivers").put("items",JSONArray().put(JSONObject()
                .put("date",day).put("time_window","下午").put("origin","同车起点区域").put("destination","同车终点区域").put("people",1).put("pickup","村口东门").put("dropoff","学校南门"))))).getJSONObject(0).getInt("id")
            return JSONObject(request("demands/$oid/interest",driver,JSONObject().put("total_price_cents",13800).put("trip_id",tid).put("share_contact",true).put("note","同车演示报价")))
        }
        val a=quote(passengerA);val b=quote(passengerB);val cidA=a.getInt("conversation_id");val cidB=b.getInt("conversation_id")
        request("interests/${b.getInt("id")}/accept",passengerB,JSONObject().put("expected_price_cents",13800))
        lateinit var model:RideViewModel
        instrumentation.runOnMainSync {model=RideViewModel(TestApplication(instrumentation.targetContext))}
        await {model.state.value.initialized}
        instrumentation.runOnMainSync {model.login(backendUrl,"13800000003","hometown123",null)}
        await {model.state.value.user!=null && !model.state.value.busy}
        compose.setContent {val state by model.state.collectAsState();RideTheme {ConversationListPage(state,model,{},true)}}
        compose.onNodeWithContentDescription("筛选对话性质").performClick()
        compose.onNodeWithText("指定行程").performClick()
        compose.onNodeWithText("$day · 下午").performClick()
        compose.onNodeWithText("【同车小谢】").assertIsDisplayed()
        compose.onNodeWithText("【同车小梅】").assertIsDisplayed()
        capture("trip-filter")
        fun swipeAndClick(cid:Int,label:String) {
            compose.onNodeWithTag("conversation-$cid").performTouchInput {swipeLeft()}
            compose.onAllNodesWithText(label).filter(isEnabled()).onFirst().performClick()
        }
        swipeAndClick(cidA,"置顶")
        compose.waitUntil(30000) {model.state.value.conversations.any {it.id==cidA && it.pinned} && !model.state.value.busy}
        fun assertAbove(first:Int,second:Int) {
            compose.onNodeWithTag("conversation-$first").assertIsDisplayed()
            val firstBounds=compose.onNodeWithTag("conversation-$first").fetchSemanticsNode().boundsInRoot
            val secondBounds=compose.onNodeWithTag("conversation-$second").fetchSemanticsNode().boundsInRoot
            assertTrue(firstBounds.top<secondBounds.top)
        }
        assertAbove(cidA,cidB)
        request("conversations/$cidB/messages",passengerB,JSONObject().put("text","小梅新消息").put("request_key","mei-new"))
        compose.runOnIdle {model.refreshConversations()}
        compose.waitUntil(30000) {model.state.value.conversations.any {it.id==cidB && it.last_text=="小梅新消息"}}
        assertAbove(cidA,cidB)
        capture("pinned-first")
        swipeAndClick(cidA,"取消置顶")
        compose.waitUntil(30000) {model.state.value.conversations.none {it.id==cidA && it.pinned} && !model.state.value.busy}
        assertAbove(cidB,cidA)
        request("conversations/$cidA/messages",passengerA,JSONObject().put("text","小谢新消息").put("request_key","xie-new"))
        compose.runOnIdle {model.refreshConversations()}
        compose.waitUntil(30000) {model.state.value.conversations.any {it.id==cidA && it.last_text=="小谢新消息"}}
        assertAbove(cidA,cidB)
        capture("newest-first")
        status("Same-trip conversations filtered; swipe pin persisted and stayed first; unpin restored message order; newer message moved to visible top without manual scrolling")
    }
}
