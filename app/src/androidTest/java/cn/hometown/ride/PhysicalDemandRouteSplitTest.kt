package cn.hometown.ride

import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.RideRepository
import cn.hometown.ride.data.Demand
import cn.hometown.ride.ui.groupDemandSeries
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Uses the existing phone session. Restores the original fields after two reversible edits. */
class PhysicalDemandRouteSplitTest:MapUiHarness() {
    private fun described(label:String,last:Boolean=false) {
        val matches=roots().flatMap(::nodes).filter {it.contentDescription?.toString()==label && it.isVisibleToUser}
        var n=if(last)matches.last()else matches.first()
        while(!n.isClickable && n.parent!=null)n=n.parent
        check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(450)
    }
    private fun absent(vararg labels:String) {
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && (it.text?.toString() in labels || it.contentDescription?.toString() in labels)})
    }
    @Test fun plusFormsAndInlineNotesKeepTheThreePhoneCards() {
        check(shell("getprop ro.kernel.qemu")!="1")
        val repo=RideRepository(instrumentation.targetContext)
        runBlocking {repo.initialize()}
        fun snapshot()=runBlocking {repo.get("demands",mapOf("mine" to "true")).toString()}
        val before=snapshot()
        fun inspect(title:String,name:String,parent:String="我的出行") {
            find(title);find("选择出行时间")
            absent("上车地点","下车地点","交换起终点","出行面板拖动提示","行程备注")
            val fields=roots().flatMap(::nodes).filter {it.isVisibleToUser && it.isEditable}
            check(fields.size==1)
            check(fields.single().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"备注直接填写，不保存测试草稿")
            }))
            find("备注直接填写，不保存测试草稿")
            screenshot(name)
            back();find(parent)
        }
        startApp();nav("行程");click("我的需求",scroll=false)
        described("添加出行");click("再来一趟",scroll=false)
        inspect("再来一趟","physical-plus-repeat-info-only")
        click("【查看多趟】",scroll=true);find("多趟行程")
        check(roots().flatMap(::nodes).count {it.isVisibleToUser && it.text?.toString()=="起点"}==1)
        check(roots().flatMap(::nodes).count {it.isVisibleToUser && it.text?.toString()=="终点"}==1)
        screenshot("physical-series-single-route-header")
        described("添加出行",last=true);click("添加回程",scroll=false)
        inspect("添加回程","physical-plus-return-info-only","多趟行程")
        click("大学城南地铁站D口",scroll=false);find("保存这组地点")
        back();find("多趟行程");back();find("我的出行")
        // Check the existing single-leg editor also uses the inline field.
        val rows=JSONArray(before);val root=(0 until rows.length()).map {rows.getJSONObject(it)}.first {o->o.getString("status")=="open"}
        click(root.getString("date"),scroll=false);find("保存这趟需求")
        absent("行程备注","上车地点","下车地点")
        check(roots().flatMap(::nodes).any {it.isVisibleToUser && it.isEditable})
        screenshot("physical-edit-info-inline-note");back();find("我的出行")
        check(snapshot()==before) {"Opening + forms changed existing phone demands"}
        status("Physical + repeat/return pages and existing leg editor share inline notes and no location fields; no requests published; original three cards unchanged")
    }
    @Test fun existingPhoneCardsKeepTheirDataAfterSplitEditing() {
        check(shell("getprop ro.kernel.qemu")!="1")
        val repo=RideRepository(instrumentation.targetContext)
        runBlocking {repo.initialize()}
        check(repo.token.isNotBlank())
        fun rows()=runBlocking {JSONArray(repo.get("demands",mapOf("mine" to "true")).toString()).let {a->(0 until a.length()).map {a.getJSONObject(it)}}}
        val before=rows();val active=before.filter {it.getString("status") in listOf("open","matched")}
        check(active.size==5 && groupDemandSeries(active.map {repo.gson.fromJson(it.toString(),Demand::class.java)}).size==3)
        val ret=active.first {!it.isNull("return_of_id")}
        val root=active.first {it.getInt("id")==ret.getInt("return_of_id")}
        val id=root.getInt("id")
        val infoKeys=listOf("date","time_window","origin","destination","people","pickup","dropoff","visibility","selected_drivers","note","ride_mode","date_flexible")
        fun restoreInfo()=runBlocking {
            repo.put("demands/$id",infoKeys.associateWith {root.get(it)}+mapOf("edit_places" to false))
        }
        var infoChanged=false
        var routeChanged=false
        try {
            startApp();nav("行程");click("我的需求",scroll=false)
            click(root.getString("date"),scroll=false);find("保存这趟需求")
            absent("上车地点","下车地点","交换起终点","保存这组地点")
            screenshot("physical-demand-info-only")
            described("增加人数");infoChanged=true;click("保存这趟需求",scroll=false);find("我的出行")
            check(rows().first {it.getInt("id")==id}.getInt("people")==2)
            click(root.getString("date"),scroll=false);find("保存这趟需求")
            described("减少人数");click("保存这趟需求",scroll=false);find("我的出行");infoChanged=false
            click("东源县国有资产监督管理局附近",scroll=false);find("保存这组地点")
            absent("增加人数","行程备注","拼车","包整车")
            screenshot("physical-demand-map-route-only")
            described("交换起终点");routeChanged=true;click("保存这组地点",scroll=true);find("我的出行")
            val changed=rows();val out=changed.first {it.getInt("id")==id};val back=changed.first {it.getInt("id")==ret.getInt("id")}
            check(out.getString("pickup")==root.getString("dropoff") && out.getString("dropoff")==root.getString("pickup"))
            check(back.getString("pickup")==out.getString("dropoff") && back.getString("dropoff")==out.getString("pickup"))
            click("大学城中环东路382号",scroll=false);find("保存这组地点")
            described("交换起终点");click("保存这组地点",scroll=true);find("我的出行");routeChanged=false
            val after=rows()
            val preserved=infoKeys+listOf("group_id","source_occurrence_id","return_of_id","status")
            check(before.size==after.size)
            before.forEach {old->val now=after.first {it.getInt("id")==old.getInt("id")};preserved.forEach {key->check(now.opt(key).toString()==old.opt(key).toString()) {"Phone field changed: $key"}}}
            screenshot("physical-demand-three-cards-restored")
            status("Physical phone cloud round trip passed; existing session and three cards preserved; info increment restored; route swap synchronized return and was restored")
        } finally {
            if(routeChanged)runBlocking {repo.put("demands/$id/route",mapOf("pickup" to root.getString("pickup"),"dropoff" to root.getString("dropoff")))}
            if(infoChanged)restoreInfo()
        }
    }
}
