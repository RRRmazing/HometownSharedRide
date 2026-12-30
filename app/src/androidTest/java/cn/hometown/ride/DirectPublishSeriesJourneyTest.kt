package cn.hometown.ride

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Dedicated emulator only. Real publish/reuse requests; fixture venue search. */
class DirectPublishSeriesJourneyTest:MapUiHarness() {
    private fun described(label:String,last:Boolean=false) {
        val matches=roots().flatMap(::nodes).filter {it.contentDescription?.toString()==label}
        var node=if(last)matches.last()else matches.first()
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(350)
    }
    private fun choose(label:String,query:String,result:String) {
        described(label)
        val field=roots().flatMap(::nodes).first {it.isEditable && it.isVisibleToUser}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query)}))
        click(result,scroll=false)
    }
    private fun schedule(day:String) {
        find("什么时候出发？");click(day,scroll=false);described("设置开始时间")
        val okay=roots().flatMap(::nodes).first {it.text?.toString() in listOf("OK","确定")}.text.toString()
        click(okay,scroll=false);click("确定本趟时间",scroll=true)
    }
    private fun noNavigation()=check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.contentDescription?.toString()?.startsWith("导航：")==true})
    @Test fun publishReuseReturnsToDemandListAndSeriesHasOwnPage() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        fun rows()=JSONArray(request("demands?mine=true",auth))
        val old=rows()
        (0 until old.length()).map {old.getJSONObject(it)}.filter {it.isNull("return_of_id")}.forEach {request("demands/${it.getInt("id")}/remove",auth,JSONObject())}
        request("demands",auth,JSONObject().put("items",JSONArray().put(JSONObject()
            .put("date",rideToday().plusDays(5).toString()).put("time_window","12:00—13:00")
            .put("origin","独立起点").put("destination","独立终点").put("pickup","独立起点").put("dropoff","独立终点").put("people",1))))
        startApp();login("13800000001",configure=true)
        choose("上车地点","餐厅","榕树下餐厅（中心店）")
        choose("下车地点","小区","云溪花园东门");schedule("明天")
        click("发布需求找车",scroll=true);find("我的出行");noNavigation()
        check(rows().length()==2)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="确认出行需求"})
        described("添加出行");click("再来一趟",scroll=false);find("再来一趟")
        click("选择出行时间",scroll=true);schedule("后天")
        click("发布需求找车",scroll=true);find("我的出行");noNavigation()
        val all=rows();check(all.length()==3)
        val linked=(0 until all.length()).map {all.getJSONObject(it)}.filter {it.optString("pickup").startsWith("榕树下餐厅")}
        check(linked.size==2 && linked.map {it.getInt("group_id")}.distinct().size==2)
        check(linked.count {!it.isNull("source_occurrence_id")}==1)
        find("【查看多趟】",scroll=true)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()==rideToday().plusDays(2).toString()})
        click("【查看多趟】",scroll=false);find("多趟行程");noNavigation()
        find(rideToday().plusDays(1).toString(),scroll=true);find(rideToday().plusDays(2).toString(),scroll=true)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="独立起点"})
        screenshot("series-01-linked-trips-only")
        described("删除去程",last=true);click("确认",scroll=false);find("这趟需求已删除");Thread.sleep(750)
        find("多趟行程");find(rideToday().plusDays(1).toString(),scroll=true)
        check(rows().length()==2)
        back();find("我的出行");noNavigation()
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="【查看多趟】"})
        screenshot("series-02-returned-demand-list")
        status("Single-tap publish and reuse both return to My Demands; explicit source-linked trips collapse to one preview; series child page isolates them; deleting one keeps the other and returns correctly")
    }
}
