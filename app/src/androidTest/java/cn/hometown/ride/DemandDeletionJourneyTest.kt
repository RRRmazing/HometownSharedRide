package cn.hometown.ride

import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Only the dedicated emulator/backend; verifies server refresh and cached exit cards. */
class DemandDeletionJourneyTest:MapUiHarness() {
    private fun described(label:String) {
        var node=roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==label}
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(300)
    }
    @Test fun realDeletionCompletesAndEndedDemandsLiveInHistory() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        val old=JSONArray(request("demands?mine=true",auth))
        (0 until old.length()).map {old.getJSONObject(it)}.filter {it.isNull("return_of_id")}.forEach {request("demands/${it.getInt("id")}/remove",auth,JSONObject())}
        fun add(day:Long,origin:String,root:Int?=null):Int {
            val row=JSONObject().put("date",rideToday().plusDays(day).toString()).put("time_window","09:00—10:00")
                .put("origin",origin).put("destination","学校").put("pickup",origin).put("dropoff","学校").put("people",1)
            val body=JSONObject().put("items",JSONArray().put(row))
            root?.let {body.put("return_of_id",it)}
            return JSONArray(request("demands",auth,body)).getJSONObject(0).getInt("id")
        }
        val active=add(1,"活动起点");add(2,"回程起点",active)
        val ended=add(3,"归档起点");request("demands/$ended/cancel",auth,JSONObject())
        startApp();login("13800000001",configure=true);nav("行程");click("我的需求")
        find("活动起点")
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && (it.text?.toString()?.startsWith("已结束")==true || it.text?.toString()=="归档起点")})
        described("删除回程");click("确认",scroll=false);find("这趟需求已删除")
        Thread.sleep(750)
        find("活动起点")
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="回程"})
        described("删除去程");click("确认",scroll=false)
        find("还没有活动需求，去找车页面填写")
        val remaining=JSONArray(request("demands?mine=true",auth))
        check(remaining.length()==1 && remaining.getJSONObject(0).getInt("id")==ended)
        nav("我的");click("历史行程");find("归档起点",partial=true)
        screenshot("delete-history-ended-demand")
        status("Real return/group deletion finished after refresh; ended demand absent from My Demands and retained in History; existing success messages unchanged")
    }
}
