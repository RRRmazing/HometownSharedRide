package cn.hometown.ride

import android.view.accessibility.AccessibilityNodeInfo
import cn.hometown.ride.data.rideToday
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Isolated emulator only: root/child visibility and back paths for all three roles. */
class RootOnlyNavigationTest:MapUiHarness() {
    private fun navigation(expected:Boolean) {
        Thread.sleep(450)
        val visible=roots().flatMap(::nodes).any {it.isVisibleToUser && it.contentDescription?.toString()?.startsWith("导航：")==true}
        check(visible==expected) {"Bottom navigation visible=$visible, expected=$expected"}
    }
    private fun described(label:String) {
        var node=roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==label}
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(400)
    }
    @Test fun onlyRootPagesHaveBottomNavigation() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val auth=apiToken("13800000001")
        request("demands",auth,JSONObject().put("items",JSONArray().put(JSONObject()
            .put("date",rideToday().plusDays(3).toString()).put("time_window","07:13—08:14")
            .put("origin","层级测试起点").put("destination","层级测试终点")
            .put("pickup","层级广场 (23.75,114.69)").put("dropoff","层级学校 (23.04,113.40)").put("people",1))))
        startApp();login("13800000001",configure=true);navigation(true)
        described("上车地点");find("找不到地点？手动填写");navigation(false)
        click("找不到地点？手动填写",scroll=false);find("填写地点");navigation(false)
        click("取消",scroll=false);described("返回");find("想要去哪儿？");navigation(true)
        nav("行程");navigation(true);click("出行日历");navigation(false)
        back();find("我的出行");navigation(true)
        click("我的需求");click("07:13—08:14",scroll=true);find("修改这趟需求");navigation(false)
        back();find("我的出行");navigation(true)
        nav("我的");click("账号");find("退出登录",scroll=true);navigation(false)
        back();navigation(true);logout()
        login("13800000002");navigation(true)
        described("发布车主行程");find("发布行程");navigation(false)
        back();find("找乘客");navigation(true)
        nav("行程");find("我的行程");navigation(true)
        click("出行日历");navigation(false);back();navigation(true);logout()
        login("13800000009");navigation(true)
        click("成员管理");find("成员管理");navigation(false)
        back();find("管理");navigation(true)
        nav("申请");navigation(true);nav("管理");navigation(true)
        screenshot("root-only-navigation-admin")
        status("Passenger embedded picker/manual input, calendar, edit and account; driver publish/calendar; admin members all hide bottom navigation, and back restores root navigation")
    }
}
