package cn.hometown.ride

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Dedicated emulator and freshly seeded fixture server only. */
class DemandCardPolishTest:MapUiHarness() {
    private fun described(label:String,index:Int=0) {
        val matches=roots().flatMap(::nodes).filter {it.contentDescription?.toString()==label}
        var node=if(index<0)matches.last()else matches[index]
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(450)
    }
    private fun choose(label:String,query:String,result:String) {
        described(label)
        val field=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query)}))
        click(result,scroll=false)
    }
    private fun box(node:AccessibilityNodeInfo)=Rect().also {node.getBoundsInScreen(it)}
    private fun assertNoNavigation()=check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.contentDescription?.toString()?.startsWith("导航：")==true})
    @Test fun attachedButtonsDeleteScopeAndLowerComposer() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        fun rows()=JSONArray(request("demands?mine=true",auth))
        val initial=rows()
        (0 until initial.length()).map {initial.getJSONObject(it)}.filter {it.isNull("return_of_id")}.forEach {request("demands/${it.getInt("id")}/remove",auth,JSONObject())}
        fun add(day:Long,title:String,backOf:Int?=null):Int {
            val item=JSONObject().put("date",rideToday().plusDays(day).toString()).put("time_window",if(backOf==null)"09:00—10:00"else"16:00—17:00")
                .put("origin",title).put("destination","学校").put("pickup","$title (23.75,114.69)").put("dropoff","学校 (23.04,113.40)").put("people",1)
            val body=JSONObject().put("items",JSONArray().put(item))
            if(backOf!=null)body.put("return_of_id",backOf)
            return JSONArray(request("demands",auth,body)).getJSONObject(0).getInt("id")
        }
        val first=add(3,"卡片广场");val firstReturn=add(4,"卡片回程",first)
        val second=add(5,"整组广场");val secondReturn=add(6,"整组回程",second)
        startApp();login("13800000001",configure=true)
        Thread.sleep(600)
        fun handleBounds()=box(roots().flatMap(::nodes).first {it.contentDescription?.toString()=="出行面板拖动提示"})
        val defaultTop=handleBounds().top
        choose("上车地点","餐厅","榕树下餐厅（中心店）")
        choose("下车地点","小区","云溪花园东门")
        find("什么时候出发？");click("明天",scroll=false)
        described("设置开始时间")
        val okay=roots().flatMap(::nodes).first {it.text?.toString() in listOf("OK","确定")}.text.toString()
        click(okay,scroll=false);click("确定本趟时间",scroll=true)
        Thread.sleep(600)
        find("行程备注");find("发布需求找车")
        val handle=handleBounds()
        val bottom=box(roots().flatMap(::nodes).first {it.contentDescription?.toString()=="导航：找车"})
        check(handle.top>bottom.top*.2 && handle.top<bottom.top*.5) {"Ready composer is too high/low: $handle / $bottom"}
        check(kotlin.math.abs(handle.top-defaultTop)<8) {"Default and ready expanded heights differ: $defaultTop vs ${handle.top}"}
        screenshot("polish-01-ready-panel")
        click("行程备注");find("本趟备注");assertNoNavigation()
        var field=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="本趟备注"}
        while(!field.isEditable && field.parent!=null)field=field.parent
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"卡片测试备注")}))
        click("保存备注",scroll=false);described("增加人数");click("包整车")
        click("清除已填信息",scroll=false);find("想要去哪儿？");find("选择出行时间")
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString() in listOf("2人","卡片测试备注")})
        Thread.sleep(500);check(kotlin.math.abs(handleBounds().top-defaultTop)<8)
        check(rows().length()==4)
        screenshot("polish-01-cleared-home")
        nav("行程");click("我的需求");find("卡片广场",scroll=true)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="添加回程"})
        find("邀请车主");check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="找车主"})
        val outbound=box(find("去程"));val status=box(find("寻找中"))
        check(kotlin.math.abs(outbound.centerY()-status.centerY())<outbound.height())
        screenshot("polish-02-attached-cards")
        described("删除回程");find("只删除回程，去程保留。",partial=true);click("确认",scroll=false)
        find("这趟需求已删除")
        val afterReturnDelete=rows()
        var ids=(0 until afterReturnDelete.length()).map {afterReturnDelete.getJSONObject(it).getInt("id")}.toSet()
        check(first in ids && firstReturn !in ids && second in ids && secondReturn in ids)
        described("添加出行");click("添加回程",scroll=false);find("添加回程");assertNoNavigation();back()
        find("卡片广场")
        find("整组广场",scroll=true);described("删除去程",-1);find("删除去程和回程");find("删除去程会连同对应的回程一起删除。",partial=true)
        click("确认",scroll=false);find("去程和回程已删除")
        val remaining=rows();ids=(0 until remaining.length()).map {remaining.getJSONObject(it).getInt("id")}.toSet()
        check(ids==setOf(first))
        screenshot("polish-03-single-outbound")
        val font=shell("settings get system font_scale")
        val size=shell("wm size").lineSequence().firstOrNull {it.startsWith("Override size:")}?.substringAfter(": ")
        val density=shell("wm density").lineSequence().firstOrNull {it.startsWith("Override density:")}?.substringAfter(": ")
        try {
            shell("wm size 900x1800");shell("wm density 400");shell("settings put system font_scale 1.5");Thread.sleep(1500)
            nav("行程");click("我的需求");find("卡片广场",scroll=true);find("邀请车主",scroll=true)
            val rect=box(find("邀请车主"));check(rect.left>=0 && rect.right<=900 && rect.bottom<=1800)
            screenshot("polish-04-large-font")
        } finally {
            shell("settings put system font_scale $font");shell(if(size==null)"wm size reset"else"wm size $size");shell(if(density==null)"wm density reset"else"wm density $density")
        }
        status("Attached controls, outbound add, return-only delete, explicit pair deletion, invitation label/status row, equal default/ready panel height, red clear action without deleting demands, unchanged note entry and large font passed")
    }
}
