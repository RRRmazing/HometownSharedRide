package cn.hometown.ride
import androidx.test.ext.junit.runners.AndroidJUnit4
import cn.hometown.ride.data.rideToday
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated backend only; never submit to the shared cloud or the user's main application. */
@RunWith(AndroidJUnit4::class)
class DemandPairJourneyTest:MapUiHarness() {
    @Test fun addIndependentReturnShowPairAndConfirmRemoval() {
        check(packageName=="cn.hometown.ride.debug")
        check(backendUrl.contains(":18120/")) {"Use the dedicated pairing backend"}
        var token=apiToken("13800000001")
        val existing=org.json.JSONArray(request("demands?mine=true",token))
        (0 until existing.length()).map {existing.getJSONObject(it)}.filter {it.isNull("return_of_id")}.forEach {request("demands/${it.getInt("id")}/remove",token,JSONObject())}
        val day=rideToday().plusDays(1).toString()
        request("demands",token,JSONObject().put("items",org.json.JSONArray().put(JSONObject()
            .put("date",day).put("time_window","09:00—10:00").put("origin","配对出发地").put("destination","配对到达地")
            .put("pickup","配对出发地门口").put("dropoff","配对到达地门口").put("people",1).put("ride_mode","carpool"))))
        startApp();Thread.sleep(700)
        if(roots().flatMap(::nodes).none {it.text?.toString()=="欢迎回来"})logout()
        click("连接设置");fill("后端服务地址",backendUrl);fill("手机号","13800000001");fill("密码（至少 8 位）","hometown123");click("登录")
        Thread.sleep(1800)
        if(roots().flatMap(::nodes).any {it.text?.toString()=="暂不开启"})click("暂不开启",scroll=false)
        token=apiToken("13800000001")
        nav("行程");click("我的需求");find("配对出发地 → 配对到达地",scroll=true)
        click("+");screenshot("pair-00-left-options");click("添加回程",scroll=false)
        find("配对到达地门口");find("配对出发地门口");click("包整车")
        click("选择出行时间");click("明天");click("确定本趟时间",scroll=false)
        screenshot("pair-form-note-and-publish");click("发布需求找车",scroll=true);find("确认出行需求");find("1人 · 包整车",partial=true)
        click("确认发布",scroll=false)
        find("我的需求");find("去程",scroll=true);find("回程",scroll=true)
        find("1人 · 拼车",scroll=true);find("1人 · 包整车",scroll=true);screenshot("pair-01-outbound-and-return")
        val rows=org.json.JSONArray(request("demands?mine=true",token))
        check(rows.length()==2)
        val back=(0 until rows.length()).map {rows.getJSONObject(it)}.first {it.optInt("return_of_id")>0}
        check(back.getString("ride_mode")=="charter")
        click("−",scroll=true);find("删除去程和回程");screenshot("pair-02-remove-confirmation")
        click("确认",scroll=false)
        find("还没有出行需求，去找车页面填写")
        check(org.json.JSONArray(request("demands?mine=true",token)).length()==0)
        nav("找车");Thread.sleep(500)
        if(roots().flatMap(::nodes).any {it.text?.toString()=="暂不开启"})click("暂不开启",scroll=false)
        find("想要去哪儿？");find("选择出行时间");screenshot("pair-03-form-cleared")
        status("Independent return mode, side-by-side pairing, explicit pair removal and cleared form verified")
    }
}

