package cn.hometown.ride

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.time.format.DateTimeFormatter

/** One focused isolated emulator journey for My Demands and its history links. */
class DemandReuseInfoJourneyTest:MapUiHarness() {
    private fun absent(vararg labels:String) {check(roots().flatMap(::nodes).none {it.isVisibleToUser && (it.text?.toString() in labels || it.contentDescription?.toString() in labels)})}
    private fun writeNote(value:String) {
        val field=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)}))
    }
    private fun schedule(offset:Long) {
        click("选择出行时间",scroll=true)
        click(when(offset){1L->"明天";2L->"后天";else->rideToday().plusDays(offset).format(DateTimeFormatter.ofPattern("M/d"))},scroll=false)
        click("确定本趟时间",scroll=true)
    }
    private fun rowAction(anchor:String,label:String):AccessibilityNodeInfo {
        var row=find(anchor,partial=true,scroll=true)
        while(nodes(row).none {it.text?.toString()==label} && row.parent!=null)row=row.parent
        var action=nodes(row).first {it.text?.toString()==label}
        while(!action.isClickable && action.isEnabled && action.parent!=null)action=action.parent
        return action
    }
    private fun act(anchor:String,label:String) {check(rowAction(anchor,label).performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(300)}
    @Test fun additionsPersistReturnsDeleteAndHistoryRemainScoped() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        fun rows(history:Boolean=false)=JSONArray(request("demands?mine=true"+if(history)"&history=true"else"",auth)).let {a->(0 until a.length()).map {a.getJSONObject(it)}}
        rows().filter {it.isNull("return_of_id")}.forEach {request("demands/${it.getInt("id")}/remove",auth,JSONObject())}
        fun add(offset:Long,origin:String)=JSONArray(request("demands",auth,JSONObject().put("items",JSONArray().put(JSONObject()
            .put("date",rideToday().plusDays(offset).toString()).put("time_window","09:00—10:00")
            .put("origin",origin).put("destination","模块学校").put("pickup","广州市"+origin).put("dropoff","河源市模块学校").put("people",1))))).getJSONObject(0)
        val root=add(1,"模块广场");val rootId=root.getInt("id")
        val ended=add(6,"历史保留起点");request("demands/${ended.getInt("id")}/cancel",auth,JSONObject())
        startApp();login("13800000001",configure=true);nav("行程");click("我的需求",scroll=false)
        absent("添加出行","取消去程","取消回程")
        click(root.getString("date"),scroll=false);find("修改这趟去程");find("保存这趟去程");absent("已保存的去程","添加回程")
        click("再来一趟",scroll=true);find("已保存的去程");check(!rowAction(root.getString("date"),"取消").isEnabled)
        writeNote("未保存的独立草稿");back();find("修改这趟去程");click("再来一趟",scroll=true);find("未保存的独立草稿")
        schedule(2);click("添加",scroll=true);find("已保存的去程")
        val extra=rows().first {it.optInt("source_occurrence_id")==rootId && it.isNull("return_of_id")}
        check(extra.getString("note")=="未保存的独立草稿")
        schedule(3);writeNote("第三趟备注");click("添加",scroll=true);find("已保存的去程")
        check(rows().count {it.optInt("source_occurrence_id")==rootId && it.isNull("return_of_id")}==2)
        back();find("修改这趟去程");back();find("我的出行")
        click("【查看多趟】",scroll=true);find("多趟行程");absent("添加出行","已添加回程")
        click(extra.getString("date"),scroll=true);find("修改这趟去程");find("再来一趟",scroll=true);back();find("多趟行程")
        act(root.getString("date"),"添加回程");find("对应去程：${root.getString("date")}")
        find("取消这趟回程",scroll=true);schedule(2);writeNote("对应回程备注");click("保存这趟回程",scroll=true);find("多趟行程")
        val ret=rows().first {it.optInt("return_of_id")==rootId};check(ret.getString("pickup")==root.getString("dropoff"))
        absent("已添加回程");click("回程",scroll=true);find("修改这趟回程");absent("再来一趟","已添加回程")
        find("取消这趟回程",scroll=true);back();find("多趟行程")
        click(root.getString("date"),scroll=true);find("修改这趟去程");click("再来一趟",scroll=true);find("已添加回程",scroll=true)
        act(extra.getString("date"),"取消");click("确认取消",scroll=false);find("这趟去程已取消")
        check(rows().none {it.getInt("id")==extra.getInt("id")})
        back();find("修改这趟去程");click("取消这趟去程",scroll=true);find("取消去程和回程");click("确认取消",scroll=false);find("多趟行程")
        check(rows().none {it.getInt("id") in listOf(rootId,ret.getInt("id"))})
        click(rideToday().plusDays(3).toString(),scroll=true);find("修改这趟去程");find("再来一趟",scroll=true);back();back();find("我的出行")
        nav("我的");click("历史行程",scroll=true);find("历史保留起点",partial=true,scroll=true);find("模块广场",partial=true,scroll=true)
        check(rows(true).any {it.getInt("id")==rootId && it.getBoolean("removed")})
        act("模块广场","再来一单");find("模块学校",partial=true,scroll=true);back();find("历史行程")
        screenshot("demand-actions-history")
        status("My Demands: no side controls; saved list and unsaved draft survive re-entry; repeated additions; per-outbound returns; anchor delete disabled; every outbound can repeat; pair/single deletion and removed-demand history reuse passed")
    }
}
