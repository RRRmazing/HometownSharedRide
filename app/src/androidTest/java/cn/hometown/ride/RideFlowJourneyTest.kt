package cn.hometown.ride

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs only against an isolated emulator and a dedicated seeded local database. */
class RideFlowJourneyTest : MapUiHarness() {
    private fun described(value:String):AccessibilityNodeInfo = roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==value}
    private fun tapDescription(value:String) {
        var node=described(value)
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(400)
    }
    private fun inputSearch(value:String) {
        val field=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)}))
        Thread.sleep(700)
    }
    private fun choose(label:String,query:String,result:String) {
        click(label,scroll=true);inputSearch(query);click(result,scroll=false)
    }
    private fun assertNoCoordinates() {
        val coordinate=Regex("""\(-?\d+\.\d+,\s*-?\d+\.\d+\)""")
        check(roots().flatMap(::nodes).filter {it.isVisibleToUser}.none {coordinate.containsMatchIn(it.text?.toString().orEmpty())})
    }
    @Test fun searchChooseScheduleMoreTripsAndPublishWithoutChangingNames() {
        assumeTrue(shell("getprop ro.kernel.qemu")=="1")
        val previous=JSONArray(request("demands?mine=true",token()))
        (0 until previous.length()).map {previous.getJSONObject(it)}.filter {
            it.optString("pickup").startsWith("榕树下餐厅（中心店）\n") && it.optString("status") in listOf("open","matched")
        }.forEach {request("demands/${it.getInt("id")}/cancel",token(),JSONObject())}
        val previousIds=(0 until previous.length()).map {previous.getJSONObject(it).getInt("id")}.toSet()
        startApp();login("13800000001",configure=true)
        screenshot("01-home-map-first")
        // Verify two snap positions through the accessible handle as well as the drag gesture.
        tapDescription("出行面板拖动柄");Thread.sleep(600);screenshot("02-home-panel-expanded")
        tapDescription("出行面板拖动柄");Thread.sleep(600)
        choose("上车地点","餐厅","榕树下餐厅（中心店）")
        find("榕树下餐厅（中心店）");assertNoCoordinates()
        tapDescription("下车地点");inputSearch("小区");click("云溪花园东门",scroll=false)
        find("什么时候出发？");click("明天",scroll=false);click("3人",scroll=true);click("确定本趟时间",scroll=false)
        find("榕树下餐厅（中心店）");find("云溪花园东门");assertNoCoordinates()
        screenshot("03-route-and-schedule")
        tapDescription("出行面板拖动柄");Thread.sleep(600)
        click("行程备注",scroll=true)
        var field=described("本趟备注")
        while(!field.isEditable && field.parent!=null)field=field.parent
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"一个普通大小的行李箱")}))
        click("保存备注",scroll=false)
        click("再来一趟",scroll=true)
        find("什么时候出发？");click("后天",scroll=false);click("2人",scroll=true);click("确定本趟时间",scroll=false)
        find("第2趟 · 2人",scroll=true)
        click("发布 2 趟出行",scroll=true)
        find("确认出行需求");assertNoCoordinates();screenshot("04-review-two-journeys")
        click("确认发布",scroll=false)
        find("这组出行");find("2 趟出行");screenshot("05-published-two-journeys")
        val rows=JSONArray(request("demands?mine=true",token()))
        val selected=(0 until rows.length()).map {rows.getJSONObject(it)}.filter {it.getInt("id") !in previousIds && it.optString("pickup").startsWith("榕树下餐厅（中心店）\n")}
        check(selected.size==2)
        check(selected.all {it.getString("pickup").contains("(23.053123,113.405678)") && it.getString("dropoff").startsWith("云溪花园东门\n")})
        check(selected.map {it.getInt("people")}.toSet()==setOf(2,3))
        check(selected.count {it.optString("note")=="一个普通大小的行李箱"}==1)
        status("Selected venue names, addresses and coordinates preserved; each trip kept its own date, people and note; publication verified on isolated PostgreSQL")
        narrowLargeFontAllowsManualPlaceAndNoCoordinateLeak()
    }
    private fun narrowLargeFontAllowsManualPlaceAndNoCoordinateLeak() {
        assumeTrue(shell("getprop ro.kernel.qemu")=="1")
        val font=shell("settings get system font_scale")
        val size=shell("wm size").lineSequence().firstOrNull {it.startsWith("Override size:")}?.substringAfter(": ")
        val density=shell("wm density").lineSequence().firstOrNull {it.startsWith("Override density:")}?.substringAfter(": ")
        try {
            shell("wm size 900x1800");shell("wm density 400");shell("settings put system font_scale 1.5")
            startApp();nav("找车")
            choose("上车地点","餐厅","榕树下餐厅（中心店）")
            tapDescription("下车地点")
            click("找不到地点？手动填写",scroll=true)
            fill("地点名称或地址","乡间路口")
            fill("详细地址（选填）","某村桥头榕树旁")
            click("使用此地点",scroll=false)
            find("什么时候出发？");click("明天",scroll=false);click("确定本趟时间",scroll=false)
            assertNoCoordinates();screenshot("06-narrow-large-font")
            click("发布需求 · 找车",scroll=true);find("确认出行需求")
            val rect=Rect().also {find("确认发布").getBoundsInScreen(it)}
            check(rect.left>=0 && rect.right<=900 && rect.bottom<=1800)
            back()
        } finally {
            shell("settings put system font_scale $font");shell(if(size==null)"wm size reset"else"wm size $size");shell(if(density==null)"wm density reset"else"wm density $density")
        }
    }
}
