package cn.hometown.ride

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** One focused emulator journey against an isolated PostgreSQL fixture. */
class DemandRouteSplitJourneyTest:MapUiHarness() {
    private fun described(label:String) {
        var n=roots().flatMap(::nodes).first {it.contentDescription?.toString()==label && it.isVisibleToUser}
        while(!n.isClickable && n.parent!=null)n=n.parent
        check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(350)
    }
    private fun choose(label:String,query:String,result:String) {
        described(label)
        val field=roots().flatMap(::nodes).first {it.isEditable && it.isVisibleToUser}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query)}))
        click(result,scroll=false)
    }
    private fun absent(vararg labels:String) {
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && (it.text?.toString() in labels || it.contentDescription?.toString() in labels)})
    }
    @Test fun cardPlacesAndLegInformationSaveIndependently() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        fun rows()=JSONArray(request("demands?mine=true",auth)).let {a->(0 until a.length()).map {a.getJSONObject(it)}}
        val before=rows();check(before.size==5 && before.map {it.getInt("group_id")}.distinct().size==3)
        val returning=before.first {!it.isNull("return_of_id")}
        val root=before.first {it.getInt("id")==returning.getInt("return_of_id")}
        startApp();login("13800000001",configure=true)
        nav("行程");click("我的需求",scroll=false)
        click(root.getString("date"),scroll=false);find("保存这趟需求")
        absent("上车地点","下车地点","交换起终点","保存这组地点")
        described("增加人数");click("保存这趟需求",scroll=false);find("我的出行")
        check(rows().first {it.getInt("id")==root.getInt("id")}.getInt("people")==2)
        check(rows().first {it.getInt("id")==returning.getInt("id")}.getInt("people")==1)
        click("东源县国有资产监督管理局附近",scroll=false);find("保存这组地点")
        absent("增加人数","行程备注","拼车","包整车")
        choose("上车地点","餐厅","榕树下餐厅（中心店）")
        choose("下车地点","小区","云溪花园东门")
        click("保存这组地点",scroll=true);find("我的出行")
        val after=rows();val out=after.first {it.getInt("id")==root.getInt("id")};val back=after.first {it.getInt("id")==returning.getInt("id")}
        check(out.getString("pickup").startsWith("榕树下餐厅") && out.getString("dropoff").startsWith("云溪花园"))
        check(back.getString("pickup")==out.getString("dropoff") && back.getString("dropoff")==out.getString("pickup"))
        check(after.filter {it.getInt("id") !in listOf(out.getInt("id"),back.getInt("id"))}.all {o->
            val old=before.first {it.getInt("id")==o.getInt("id")};o.getString("pickup")==old.getString("pickup") && o.getString("dropoff")==old.getString("dropoff")})
        screenshot("demand-split-three-cards")
        status("Three default cards; leg edits preserve places and other legs; shared route reverses return without changing independent cards")
    }
}
