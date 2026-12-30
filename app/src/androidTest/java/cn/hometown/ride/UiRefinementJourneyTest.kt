package cn.hometown.ride

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Dedicated emulator + fixture server only. Exercises real navigation and business APIs. */
class UiRefinementJourneyTest : MapUiHarness() {
    private fun action(label:String) {
        val match=roots().flatMap(::nodes).firstNotNullOfOrNull {node ->
            node.actionList.firstOrNull {it.label?.toString()==label}?.let {node to it.id}
        } ?: error("Missing action: $label")
        check(match.first.performAction(match.second));Thread.sleep(700)
    }
    private fun description(label:String) {
        var node=roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==label}
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(400)
    }
    private fun bounds(label:String)=Rect().also {find(label).getBoundsInScreen(it)}
    private fun row(day:Long,reverse:Boolean=false)=JSONObject()
        .put("date",rideToday().plusDays(day).toString()).put("time_window",if(reverse)"16:12—17:34"else"09:12—10:34")
        .put("origin",if(reverse)"界面测试终点"else"界面测试起点").put("destination",if(reverse)"界面测试起点"else"界面测试终点")
        .put("pickup",if(reverse)"测试学校\n校门\n(23.093456,113.322345)"else"测试广场\n东门\n(23.053123,113.405678)")
        .put("dropoff",if(reverse)"测试广场\n东门\n(23.053123,113.405678)"else"测试学校\n校门\n(23.093456,113.322345)")
        .put("people",1)

    @Test fun calendarCardsCollapsedPanelAndRetainedTabs() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        val outbound=JSONArray(request("demands",auth,JSONObject().put("items",JSONArray().put(row(3))))).getJSONObject(0).getInt("id")
        val returning=JSONArray(request("demands",auth,JSONObject().put("return_of_id",outbound).put("items",JSONArray().put(row(4,true))))).getJSONObject(0).getInt("id")
        startApp();login("13800000001",configure=true)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="出行日历"})
        action("收起面板")
        val target=bounds("想要去哪儿？")
        val navigation=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="导航：找车"}
        val navBounds=Rect().also {navigation.getBoundsInScreen(it)}
        val density=instrumentation.targetContext.resources.displayMetrics.density
        check(navBounds.top-target.bottom in 0..(64*density).toInt()) {"Collapsed destination too far from bottom navigation: $target / $navBounds"}
        screenshot("refinement-01-collapsed-home")
        nav("行程");find("出行日历");find("刷新");click("我的需求")
        find("测试广场",scroll=true);find("测试学校")
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="待出行"})
        find("去程");find("回程");screenshot("refinement-02-paired-cards")
        repeat(3) {
            nav("消息");nav("我的");nav("行程")
            find("我的需求");find("测试广场")
        }
        click("出行日历");find("出行日历");back()
        find("测试广场")
        description("删除回程");find("删除这趟需求");click("确认",scroll=false)
        find("这趟需求已删除")
        val rows=JSONArray(request("demands?mine=true",auth))
        val statuses=(0 until rows.length()).map {rows.getJSONObject(it)}.associate {it.getInt("id") to it.getString("status")}
        check(statuses[outbound]=="open" && returning !in statuses) {"Cancellation changed another leg: $statuses"}
        click("09:12—10:34",scroll=true);find("修改这趟需求");find("测试广场");find("测试学校")
        screenshot("refinement-03-edit-endpoints")
        back();nav("找车");find("想要去哪儿？")
        val oldFont=shell("settings get system font_scale")
        val oldSize=shell("wm size").lineSequence().firstOrNull {it.startsWith("Override size:")}?.substringAfter(": ")
        val oldDensity=shell("wm density").lineSequence().firstOrNull {it.startsWith("Override density:")}?.substringAfter(": ")
        try {
            shell("wm size 900x1800");shell("wm density 400");shell("settings put system font_scale 1.5");Thread.sleep(1500)
            nav("行程");click("我的需求");find("测试广场",scroll=true)
            find("09:12—10:34",scroll=true)
            screenshot("refinement-04-narrow-large-font")
            click("出行日历",scroll=false);back();find("我的需求")
        } finally {
            shell("settings put system font_scale $oldFont")
            shell(if(oldSize==null)"wm size reset"else"wm size $oldSize")
            shell(if(oldDensity==null)"wm density reset"else"wm density $oldDensity")
        }
        status("Calendar/refresh, collapsed home, paired cards, retained tabs, return-only deletion, edit endpoints and narrow large-font layout passed")
    }
}
