package cn.hometown.ride

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.junit.Test

/** One isolated journey for both + actions and their shared inline note field. */
class DemandReuseInfoJourneyTest:MapUiHarness() {
    private fun described(label:String,last:Boolean=false) {
        val matches=roots().flatMap(::nodes).filter {it.contentDescription?.toString()==label && it.isVisibleToUser}
        var n=if(last)matches.last()else matches.first()
        while(!n.isClickable && n.parent!=null)n=n.parent
        check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(300)
    }
    private fun infoOnly() {
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && (it.contentDescription?.toString() in listOf("上车地点","下车地点","交换起终点","出行面板拖动提示") || it.text?.toString()=="行程备注")})
        check(roots().flatMap(::nodes).any {it.isVisibleToUser && it.isEditable})
    }
    private fun writeNote(value:String) {
        val field=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)}))
    }
    private fun schedule(day:String) {
        click("选择出行时间",scroll=false);find("什么时候出发？");click(day,scroll=false)
        click("确定本趟时间",scroll=true)
    }
    @Test fun plusActionsUseLegFormAndPreserveInheritedPlacesAndNotes() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        fun rows()=JSONArray(request("demands?mine=true",auth)).let {a->(0 until a.length()).map {a.getJSONObject(it)}}
        val before=rows();val root=before.first {o->before.any {it.optInt("return_of_id")==o.getInt("id")}}
        startApp();login("13800000001",configure=true);nav("行程");click("我的需求",scroll=false)
        described("添加出行");click("再来一趟",scroll=false);find("选择出行时间");infoOnly()
        writeNote("带一个行李箱，南门上车");schedule("明天");click("发布需求找车",scroll=true);find("我的出行")
        val extra=rows().first {o->before.none {it.getInt("id")==o.getInt("id")}}
        check(extra.getInt("source_occurrence_id")==root.getInt("id") && extra.isNull("return_of_id"))
        check(extra.getString("pickup")==root.getString("pickup") && extra.getString("dropoff")==root.getString("dropoff"))
        check(extra.getString("note")=="带一个行李箱，南门上车")
        click("【查看多趟】",scroll=false);find("多趟行程")
        check(roots().flatMap(::nodes).count {it.isVisibleToUser && it.text?.toString()=="起点"}==1)
        check(roots().flatMap(::nodes).count {it.isVisibleToUser && it.text?.toString()=="终点"}==1)
        described("添加出行",last=true);click("添加回程",scroll=false);find("选择出行时间");infoOnly()
        writeNote("回程只带背包");schedule("后天");click("发布需求找车",scroll=true);find("我的出行")
        val ret=rows().first {it.optInt("return_of_id")==extra.getInt("id")}
        check(ret.getString("pickup")==extra.getString("dropoff") && ret.getString("dropoff")==extra.getString("pickup"))
        check(ret.getString("note")=="回程只带背包")
        check(rows().size==before.size+2)
        click("【查看多趟】",scroll=false);find("多趟行程")
        click(rideToday().plusDays(1).toString(),scroll=true);find("保存这趟需求");infoOnly();find("带一个行李箱，南门上车")
        writeNote("改到东门上车");click("保存这趟需求",scroll=true);find("多趟行程")
        check(rows().first {it.getInt("id")==extra.getInt("id")}.getString("note")=="改到东门上车")
        check(rows().first {it.getInt("id")==ret.getInt("id")}.getString("note")=="回程只带背包")
        screenshot("reuse-return-info-and-inline-notes")
        status("Both + actions use the leg-only form; inherited/reversed places and source/return links saved; inline notes publish and edit independently")
    }
}
