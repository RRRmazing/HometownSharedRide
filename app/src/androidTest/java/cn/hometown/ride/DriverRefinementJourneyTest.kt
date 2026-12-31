package cn.hometown.ride

import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** One focused journey through the current driver workflow, not the retired tabs. */
class DriverRefinementJourneyTest:MapUiHarness() {
    private fun described(label:String) {
        var n=roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==label}
        while(!n.isClickable && n.parent!=null)n=n.parent
        check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(350)
    }
    private fun absent(text:String) {check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()==text}) {"Retired UI is visible: $text"}}
    private fun chooseRegion(field:String,keyword:String,choice:String) {
        click(field);fill("搜索区域",keyword);click(choice,scroll=false);click("确定",scroll=false)
    }
    private fun swipeLeft(label:String) {
        var n=find(label)
        while(!n.isClickable && n.parent!=null)n=n.parent
        val b=Rect().also {n.getBoundsInScreen(it)};val start=SystemClock.uptimeMillis()
        val events=mutableListOf<MotionEvent>()
        try {
            events+=MotionEvent.obtain(start,start,MotionEvent.ACTION_DOWN,b.left+b.width()*.85f,b.exactCenterY(),0)
            check(automation.injectInputEvent(events.last(),true))
            for(i in 1..6) {
                Thread.sleep(35)
                events+=MotionEvent.obtain(start,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,b.left+b.width()*(.85f-.6f*i/6),b.exactCenterY(),0)
                check(automation.injectInputEvent(events.last(),true))
            }
            events+=MotionEvent.obtain(start,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,b.left+b.width()*.25f,b.exactCenterY(),0)
            check(automation.injectInputEvent(events.last(),true));Thread.sleep(350)
        } finally {events.forEach {it.recycle()}}
    }
    private fun longPress(text:String) {
        var n=find(text,scroll=true)
        while(!n.isLongClickable && n.parent!=null)n=n.parent
        check(n.isLongClickable && n.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK));Thread.sleep(350)
    }
    private fun trip(token:String,id:Int)=JSONArray(request("trips?mine=true",token)).let {rows->(0 until rows.length()).map {rows.getJSONObject(it)}.single {it.getInt("id")==id}}
    private fun editableBounds(label:String):Rect {
        var node=find(label)
        while(!node.isEditable && node.parent!=null)node=node.parent
        check(node.isEditable)
        return Rect().also {node.getBoundsInScreen(it)}
    }
    @Test fun familiarSearchInviteNoteLimit() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        check(shell("getprop ro.kernel.qemu")=="1" || arguments.getString("allowBackedUpDevice")=="true")
        val other=apiToken("13800000011")
        startApp();login("13800000003",true)
        nav("我的");click("熟人车主列表",scroll=true)
        find("从全体车主中搜索熟人进行认证");fill("从全体车主中搜索熟人进行认证","周")
        find("周明远");click("周明远",scroll=false)
        find("邀请熟悉车主");find("备注（最多80字）")
        fill("备注（最多80字）","字".repeat(90));find("80/80",scroll=true)
        screenshot("familiar-vouch-search")
        click("发送邀请",scroll=false)
        val pending=JSONArray(request("vouches/pending",other))
        check((0 until pending.length()).map {pending.getJSONObject(it)}.any {it.getString("note").length==80})
        status("Passed: familiar driver search results open invite page; note limited to 80 characters and sent.")
    }

    @Test fun familiarDetailActionsAndIndependentMenu() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        check(shell("getprop ro.kernel.qemu")=="1" || arguments.getString("allowBackedUpDevice")=="true")
        val driver=apiToken("13800000003");val other=apiToken("13800000002")
        request("drivers/3/vouch",other,JSONObject().put("text","同在东源老乡群，周末经常一起跑广州线。"))
        startApp();login("13800000003",true);nav("对话")
        click("【刘建国】");find("同意");screenshot("familiar-detail-actions");click("忽略")
        find("暂无对话或待处理申请");absent("【刘建国】")
        check(JSONArray(request("vouches/pending",driver)).length()==0)
        request("drivers/3/vouch",other,JSONObject().put("text","此前一起跑过广州线，请确认认识关系。"))
        described("刷新对话");click("【刘建国】");click("同意")
        find("暂无对话或待处理申请")
        check(JSONArray(request("vouches/acquaintances",driver)).getJSONObject(0).getString("status")=="accepted")
        nav("我的");find("熟人车主列表",scroll=true);click("车辆与准入",scroll=true)
        absent("熟人车主列表");absent("熟人认证");absent("刘建国");back()
        click("熟人车主列表",scroll=true);find("【刘建国】");absent("周明远");screenshot("familiar-independent-list")
        status("Passed: ignore returns to dialogue inbox and removes request; accept works; familiar drivers is an independent account menu and absent from vehicle/admission.")
    }

    @Test fun currentDriverHierarchyRegionsFamiliarityAndTransfer() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        check(shell("getprop ro.kernel.qemu")=="1" || arguments.getString("allowBackedUpDevice")=="true")
        var driver=apiToken("13800000003");var other=apiToken("13800000002");val passenger=apiToken("13800000001")
        request("drivers/3/vouch",other,JSONObject().put("text","同在东源老乡群，之前一起跑过广州线。"))
        startApp();login("13800000003",true)
        absent("车主行程");absent("选择行程承接");absent("发布车主行程")
        nav("行程");find("有效订单");find("出行计划");find("我的意向");find("乘客意向");absent("接替")
        click("出行计划",scroll=false);described("发布新行程")
        absent("路线与时间");absent("路线区域（圈）")
        chooseRegion("出发区域","河源","河源市")
        chooseRegion("到达区域","天河","天河区")
        fill("出发时间范围","08:00—09:00");click("发布车主行程",scroll=true)
        val own=JSONArray(request("trips?mine=true",driver)).getJSONObject(0);val tid=own.getInt("id");val day=own.getString("date")
        check(own.getString("origin")=="广东省 · 河源市")
        screenshot("refine-plan")
        touch(find("08:00—09:00",partial=true,scroll=true).text.toString());click("编辑行程")
        click("出发区域");find("最近使用",scroll=true)
        longPress("广东省 · 河源市")
        check(frequentRegions(instrumentation.targetContext,3).contains("广东省 · 河源市"))
        described("管理最近使用");described("删除最近使用：广东省 · 河源市")
        check(!recentRegions(instrumentation.targetContext,3).contains("广东省 · 河源市"))
        check(frequentRegions(instrumentation.targetContext,3).contains("广东省 · 河源市"))
        click("常用区域",scroll=true);click("常用区域",scroll=true);screenshot("refine-region-favorites")
        back();rootPage()
        nav("对话");find("【刘建国】");swipeLeft("【刘建国】");click("删除",scroll=false)
        check(JSONArray(request("vouches/pending",driver)).length()==0)
        request("drivers/3/vouch",other,JSONObject().put("text","同在东源老乡群，请确认熟人关系。"))
        described("刷新对话");click("【刘建国】");find("同意");click("忽略");find("暂无对话或待处理申请");absent("【刘建国】")
        check(JSONArray(request("vouches/pending",driver)).length()==0)
        request("drivers/3/vouch",other,JSONObject().put("text","同在东源老乡群，请确认熟人关系。"))
        described("刷新对话");click("【刘建国】");click("同意");Thread.sleep(500)
        check(JSONArray(request("vouches/acquaintances",driver)).getJSONObject(0).getString("status")=="accepted")
        nav("我的");click("车辆与准入",scroll=true);absent("熟人认证");absent("熟人车主列表");absent("刘建国");back()
        click("熟人车主列表",scroll=true);find("【刘建国】",scroll=true);absent("周明远");absent("待加入的车主")
        screenshot("refine-known-drivers")
        val point=Place("东源汽车客运站(公交站)","广东省河源市东源县",23.803707,114.743095).savedValue()
        val stop=Place("广州天河汽车客运站","广东省广州市天河区 燕岭路633号",23.170997,113.342130).savedValue()
        val item=JSONObject().put("date",day).put("time_window","08:00—09:00").put("origin","广东省 · 河源市 · 东源县").put("destination","广东省 · 广州市 · 天河区").put("pickup",point).put("dropoff",stop).put("people",1).put("note","去天河探亲，带一个20寸行李箱。")
        val oid=JSONArray(request("demands",passenger,JSONObject().put("items",JSONArray().put(item)))).getJSONObject(0).getInt("id")
        nav("找乘客");described("刷新列表")
        described("选择筛选属性");click("人数",scroll=false);find("1");find("可见需求 · 1")
        described("增加筛选人数");find("暂无可见需求");described("减少筛选人数");find("可见需求 · 1")
        described("选择筛选属性");click("专车",scroll=false);find("暂无可见需求")
        described("选择筛选属性");click("日期",scroll=false);described("选择筛选日期")
        val dateOk=roots().flatMap(::nodes).first {it.text?.toString() in listOf("OK","确定")}.text.toString()
        click(dateOk,scroll=false);find("可见需求 · 1");click("清除筛选",scroll=false);screenshot("refine-demand-filter")
        val aid=JSONObject(request("trips/$tid/push-requests",passenger,JSONObject().put("occurrence_id",oid).put("share_contact",true))).getInt("id")
        nav("对话");described("刷新对话");click("小谢",scroll=true);click("查看乘客请求并报价",scroll=true)
        click("报价并表示愿意搭载");fill("本次总价（元）","150")
        check(roots().flatMap(::nodes).any {it.className?.toString()=="android.widget.CheckBox" && it.isChecked})
        click("发送报价与意愿",scroll=false)
        nav("行程");click("我的意向",scroll=false);find("¥150",scroll=true);check(trip(driver,tid).getInt("reserved")==0)
        request("agreements/$aid/confirm",passenger,JSONObject().put("expected_price_cents",15000))
        nav("对话");described("刷新对话");nav("行程");click("有效订单",scroll=false);find("查看乘客列表")
        // The homepage is a trip card; passenger details appear two levels down.
        absent("小谢");click("查看乘客列表");find("乘客列表");click("+ APP外的乘客")
        fill("乘客称呼","陈阿姨");fill("备注（选填，只给自己记）","微信约好去广州看家人，带一个手提袋。");click("登记已约好",scroll=false)
        find("陈阿姨",scroll=true);check(trip(driver,tid).getInt("reserved")==2);screenshot("refine-passenger-list")
        click("小谢",scroll=true);find("东源汽车客运站(公交站)");find("广东省河源市东源县");find("广州天河汽车客运站",scroll=true)
        absent("补充接人安排");absent("完成乘车");absent("交由车主接替");screenshot("refine-passenger-details")
        val target=JSONObject(request("trips",other,JSONObject().put("date",day).put("time_window","08:30—09:00").put("origin","广东省 · 河源市 · 东源县").put("destination","广东省 · 广州市 · 天河区").put("capacity",3))).getInt("id")
        // Return to a root refresh so the newly published target is in state.trips.
        nav("我的");described("刷新身份与审核状态");nav("行程");click("查看乘客列表");click("小谢",scroll=true)
        click("转移乘客给熟悉的车主",scroll=true)
        val before=editableBounds("搜索熟悉车主的名字")
        fill("搜索熟悉车主的名字","没有这个人");find("没有找到这位熟悉车主")
        val after=editableBounds("搜索熟悉车主的名字");check(before.height()==after.height())
        fill("搜索熟悉车主的名字","刘");click("【刘建国】",scroll=false);absent("周明远")
        fill("移交备注（选填，最多50字）","已电话商量好，乘客带一个行李箱。".repeat(5));find("50/50",scroll=true)
        screenshot("refine-transfer")
        click("发送订单乘客移交申请",scroll=true)
        check(trip(driver,tid).getInt("reserved")==2 && trip(other,target).getInt("reserved")==0)
        logout();login("13800000002");other=apiToken("13800000002");nav("对话");click("乘客移交申请");click("确认接收移交");click("确认",scroll=false)
        check(trip(other,target).getInt("reserved")==1)
        driver=apiToken("13800000003");check(trip(driver,tid).getInt("reserved")==1)
        status("Passed: region search/city selection/manual favorites/delete; current tabs; silent familiarity ignore and acceptance; only familiar drivers; dialogue request; prechecked contact; trip-card order hierarchy; precise passenger points; offline addition; 50-character transfer; original reservation kept until receiver accepts.")
    }
}
