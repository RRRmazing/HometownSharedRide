package cn.hometown.ride

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapFeatureJourneyTest : MapUiHarness() {
    @Test fun futureInquiryPrivateQuoteAndPerJourneyEdit() {
        startApp();logout();click("第一次来？注册账号");fill("怎么称呼你","FeatureUser");fill("手机号","13900000222");fill("密码（至少 8 位）","Hometown123!");click("注册并进入");find("先看车主计划")
        place("上车地点","FeatureTown");place("下车地点","FeatureSchool");time("时间可协商",flexible=true);note("未来日期待沟通")
        click("发布需求 · 找车");find("核对 1 趟出行");Thread.sleep(500)
        click("确认发布",scroll=false)
        Thread.sleep(1000)
        status("After single publish: "+roots().flatMap(::nodes).filter {it.isVisibleToUser}.mapNotNull {it.text?.toString()}.joinToString(" | "))
        find("日期待定，可先询问车主未来安排")
        click("查看车主未来计划");find("找车主");click("阿林师傅");click("询问未来安排");tickAll();click("发送询问",scroll=false)
        find("已询问未来安排",partial=true);logout()
        login("13800000002");nav("行程");click("意向");find("FeatureUser")
        openContact();find("13900000222");click("关闭",scroll=false)
        click("修改报价");sendQuote("88.50");find("¥88.5",partial=true);screenshot("20-driver-private-quote");logout()
        login("13900000222");nav("行程");click("意向");find("¥88.5",partial=true);openContact();find("13800000002");click("关闭",scroll=false)
        click("协商后确定日期");find("修改这趟需求")
        // Editing this journey keeps the private points and note; closing makes no writes.
        find("FeatureTown",partial=true);find("FeatureSchool",partial=true);back();nav("行程");click("需求");click("单次出行");find("这一次出行");find("未来日期待沟通",partial=true)
        val driver=apiToken("13800000003")
        check(JSONArray(request("interests",driver)).length()==0)
        screenshot("21-passenger-private-quote")
        status("Flexible-date publishing, future inquiry, mutual phone, private total quote and isolated edit draft verified")
    }
}
