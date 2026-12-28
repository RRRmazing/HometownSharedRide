package cn.hometown.ride

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import cn.hometown.ride.data.RideRepository
import cn.hometown.ride.ui.JourneyEnvelope
import kotlinx.coroutines.runBlocking
import com.google.gson.Gson
import cn.hometown.ride.data.savedPlace

/** Real Android map/search SDK, real phone UI, isolated PostgreSQL business data. */
class PhoneRideFlowTest : MapUiHarness() {
    private fun described(value:String)=roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==value}
    private fun tapDescription(value:String) {
        val bounds=android.graphics.Rect().also {described(value).getBoundsInScreen(it)}
        val now=android.os.SystemClock.uptimeMillis()
        val down=android.view.MotionEvent.obtain(now,now,android.view.MotionEvent.ACTION_DOWN,bounds.exactCenterX(),bounds.exactCenterY(),0)
        val up=android.view.MotionEvent.obtain(now,now+80,android.view.MotionEvent.ACTION_UP,bounds.exactCenterX(),bounds.exactCenterY(),0)
        try {check(automation.injectInputEvent(down,true));check(automation.injectInputEvent(up,true))}finally {down.recycle();up.recycle()}
        Thread.sleep(700)
    }
    private fun search(value:String):String {
        val field=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)}))
        val deadline=System.currentTimeMillis()+25000
        while(System.currentTimeMillis()<deadline) {
            val title=roots().flatMap(::nodes).firstOrNull {it.isVisibleToUser && !it.isEditable && it.text?.toString()?.contains(value.take(4))==true}?.text?.toString()
            if(title!=null) {screenshot("phone-search-${if(value.contains("华南"))"campus"else"restaurant"}");click(title,scroll=false);return title}
            Thread.sleep(400)
        }
        screenshot("phone-search-failure");error("Real POI search returned no visible result for $value")
    }
    @Test fun realMapLocationPlacesSchedulePublishAndNavigation() {
        assumeTrue(shell("getprop ro.kernel.qemu")!="1")
        check(backendUrl.startsWith("http://127.0.0.1:18007/")) {"Phone acceptance must use the dedicated local backend"}
        val previous=JSONArray(request("demands?mine=true",token()))
        (0 until previous.length()).map {previous.getJSONObject(it)}.filter {
            it.optString("note")=="带一个20寸行李箱，到了路口电话联系。" && it.optString("status") in listOf("open","matched")
        }.forEach {request("demands/${it.getInt("id")}/cancel",token(),JSONObject())}
        val ids=(0 until previous.length()).map {previous.getJSONObject(it).getInt("id")}.toSet()
        startApp();Thread.sleep(1000)
        if(roots().flatMap(::nodes).any {it.text?.toString()=="欢迎回来"}) {
            click("连接设置");fill("后端服务地址",backendUrl)
            fill("手机号","13800000001");fill("密码（至少 8 位）","hometown123");click("登录")
            find("地图与当前位置");click("同意并继续",scroll=false)
        }
        find("查看车主",scroll=true)
        val deadline=System.currentTimeMillis()+25000
        var located=""
        while(System.currentTimeMillis()<deadline) {
            located=runCatching {
                val draft=runBlocking {RideRepository(instrumentation.targetContext).readDraft(1)}
                Gson().fromJson(draft,JourneyEnvelope::class.java).items.first().pickup
            }.getOrDefault("")
            if(located.isNotBlank())break
            Thread.sleep(500)
        }
        screenshot("phone-01-map-home")
        check(located.isNotBlank()) {"Default current-location pickup was not resolved"}
        tapDescription("出行面板拖动柄");screenshot("phone-02-more-map")
        tapDescription("出行面板拖动柄")
        tapDescription("下车地点");val destination=search("华南理工大学城")
        find("什么时候出发？");click("明天",scroll=false);click("2人",scroll=true);click("确定本趟时间",scroll=false)
        tapDescription("上车地点");val pickup=search("麦当劳")
        find(destination);find(pickup);screenshot("phone-03-route-ready")
        tapDescription("出行面板拖动柄");click("行程备注",scroll=true)
        var field=described("本趟备注")
        while(!field.isEditable && field.parent!=null)field=field.parent
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"带一个20寸行李箱，到了路口电话联系。")}))
        click("保存备注",scroll=false)
        click("发布需求 · 找车",scroll=true);find("确认出行需求")
        check(roots().flatMap(::nodes).filter {it.isVisibleToUser}.none {Regex("""\(-?\d+\.\d+,\s*-?\d+\.\d+\)""").containsMatchIn(it.text?.toString().orEmpty())})
        screenshot("phone-04-review");click("确认发布",scroll=false)
        find("可邀请的行程");screenshot("phone-05-published")
        val all=JSONArray(request("demands?mine=true",token()))
        val added=(0 until all.length()).map {all.getJSONObject(it)}.filter {it.getInt("id") !in ids}
        check(added.size==1 && added.single().getInt("people")==2)
        check(added.single().getString("pickup").startsWith(pickup+"\n"))
        check(added.single().getString("dropoff").startsWith(destination+"\n"))
        nav("行程");screenshot("phone-06-journeys")
        nav("消息");screenshot("phone-07-messages")
        nav("我的");screenshot("phone-08-account")
        nav("找车")
        fun pickupDraft():String = runCatching {
            Gson().fromJson(runBlocking {RideRepository(instrumentation.targetContext).readDraft(1)},JourneyEnvelope::class.java).items.first().pickup
        }.getOrDefault("")
        var start=pickupDraft()
        repeat(40) {if(start.isBlank()) {Thread.sleep(400);start=pickupDraft()}}
        val before=checkNotNull(savedPlace(start))
        Thread.sleep(1200)
        shell("input touchscreen swipe 1000 1000 550 1000 700")
        var changed=pickupDraft()
        repeat(50) {
            val point=savedPlace(changed)
            if(point==null || (kotlin.math.abs(point.latitude-before.latitude)<0.00001 && kotlin.math.abs(point.longitude-before.longitude)<0.00001)) {Thread.sleep(400);changed=pickupDraft()}
        }
        val after=checkNotNull(savedPlace(changed))
        check(kotlin.math.abs(after.latitude-before.latitude)>0.00001 || kotlin.math.abs(after.longitude-before.longitude)>0.00001) {"Dragging map did not update the selected pickup"}
        screenshot("phone-09-dragged-pickup")
        tapDescription("上车地点");click("地图选点",scroll=false)
        find("确认地点");screenshot("phone-10-map-confirmation");click("使用此位置",scroll=false)
        check(pickupDraft()==changed) {"Opening and confirming the map changed the selected place name or coordinate"}
        status("Real phone default location, map panel positions, campus and restaurant searches, stable labels, 2-person publication and bottom navigation verified against isolated PostgreSQL")
    }
}
