package cn.hometown.ride

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** One focused journey against a dedicated local test database. Physical runs
 * require the runner to back up and restore the complete application data. */
class HandoffDriverJourneyTest : MapUiHarness() {
    private fun action(description: String) {
        var node=roots().flatMap(::nodes).first {it.contentDescription?.toString()==description}
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(400)
    }
    private fun tripTab() {
        val matches=roots().flatMap(::nodes).filter {it.isVisibleToUser && it.text?.toString()=="行程"}
        var node=matches.minBy {Rect().also {r->it.getBoundsInScreen(r)}.centerY()}
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(400)
    }
    @Test fun quoteAgreementChatOfflineAndLinkedTripEditing() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        check(shell("getprop ro.kernel.qemu")=="1" || arguments.getString("allowBackedUpDevice")=="true")
        val passenger=apiToken("13800000001");var driver=apiToken("13800000003")
        val day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(3).toString()
        val route=JSONObject().put("date",day).put("time_window","08:00—09:00").put("origin","广东省 · 河源市 · 东源县").put("destination","广东省 · 广州市 · 天河区").put("capacity",3).put("note","走高速，可带一个20寸行李箱，出发前电话联系。")
        val tid=JSONObject(request("trips",driver,route)).getInt("id")
        request("trips",driver,JSONObject(route.toString()).put("origin",route.getString("destination")).put("destination",route.getString("origin")).put("time_window","17:00—18:00").put("return_of_id",tid))
        val demand=JSONObject().put("date",day).put("time_window","08:00—09:00").put("origin","河源市东源县").put("destination","广州市天河区").put("pickup","东源县文化广场东门").put("dropoff","天河客运站B口").put("people",1).put("note","一人，一个20寸行李箱，去广州探亲。")
        val oid=JSONArray(request("demands",passenger,JSONObject().put("items",JSONArray().put(demand)))).getJSONObject(0).getInt("id")
        val aid=JSONObject(request("trips/$tid/applications",passenger,JSONObject().put("occurrence_id",oid))).getInt("id")
        startApp();login("13800000003",true);nav("行程")
        click("发送意向（含报价）");fill("本次总价（元）","150");tickAll();click("发送报价与意愿",scroll=false)
        find("等待乘客同意",scroll=true)
        check(JSONArray(request("trips?mine=true",driver)).let {rows->(0 until rows.length()).map {rows.getJSONObject(it)}.single {it.getInt("id")==tid}.getInt("reserved")}==0)
        logout();login("13800000001");nav("行程");click("¥150",scroll=true)
        click("同意乘坐");click("确认",scroll=false);find("正在生效",partial=true)
        logout();login("13800000003");driver=apiToken("13800000003");nav("行程")
        val notices=JSONArray(request("notices",driver))
        check((0 until notices.length()).count {notices.getJSONObject(it).getString("text").contains("乘客已同意报价")}==1)
        click("进入对话",scroll=true);fill("发送消息","出发当天早上8点左右到文化广场，出发前我会电话联系你。");click("发送",scroll=false)
        find("出发当天早上8点左右到文化广场，出发前我会电话联系你。",scroll=true);screenshot("handoff-phone-chat")
        nav("行程");tripTab();click("08:00—09:00",partial=true,scroll=true);click("补记电话约车")
        fill("乘客称呼","陈阿姨");fill("乘坐人数","1");fill("备注（选填，只给自己记）","微信约好去天河看家人，带一个手提袋。");click("登记已约好",scroll=false)
        find("陈阿姨",partial=true,scroll=true);screenshot("handoff-phone-roster")
        val trips=JSONArray(request("trips?mine=true",driver))
        check((0 until trips.length()).map {trips.getJSONObject(it)}.single {it.getInt("id")==tid}.getInt("reserved")==2)
        click("编辑行程");fill("出发时间范围","08:30—09:30");click("保存修改",scroll=true)
        val overwrite=find("覆盖保存");var button=overwrite
        while(!button.isClickable && button.parent!=null)button=button.parent
        check(!button.isEnabled);find("已修改关联行程",partial=true);screenshot("handoff-linked-save-choice")
        click("返回",scroll=false);fill("出发时间范围","08:00—09:00")
        click("保存修改",scroll=true);click("覆盖保存",scroll=false);find("乘客名单")
        nav("我的");click("系统消息",partial=true,scroll=true);check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()?.contains("乘客已同意报价")==true});screenshot("handoff-driver-notice")
        val orders=JSONArray(request("agreements",driver))
        check((0 until orders.length()).map {orders.getJSONObject(it)}.single {it.getInt("id")==aid}.getString("status")=="confirmed")
        status("Passed: realistic Dongyuan to Tianhe trip; quote reserves zero; passenger acceptance; driver notice; chat; offline passenger leaves one seat; linked-route overwrite disabled; unchanged-route save succeeds.")
    }
}
