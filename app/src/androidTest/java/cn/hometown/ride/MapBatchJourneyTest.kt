package cn.hometown.ride

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapBatchJourneyTest : MapUiHarness() {
    @Test fun independentBatchPrivateQuoteContactAndSeatJourney() {
        startApp();login("13800000001",configure=true);screenshot("01-map-home")
        place("上车地点","BatchVillage (23.75,114.69)");place("下车地点","BatchSchool (23.04,113.40)")
        time();note("第一趟带行李")
        click("再来一趟");find("第2趟 · 1人");time("下午可协商")
        var add=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="增加人数"}
        while(!add.isClickable && add.parent!=null)add=add.parent
        check(add.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK));note("第二趟两人")
        click("第1趟 · 1人");find("第一趟带行李",scroll=true);screenshot("02-two-journeys")
        click("发布 2 趟出行");find("核对 2 趟出行");find("第二趟两人",scroll=true);screenshot("03-batch-review")
        click("确认发布",scroll=false);find("这组出行")
        val rows=JSONArray(request("demands?mine=true",token()))
        val batch=(0 until rows.length()).map {rows.getJSONObject(it)}.filter {it.optString("note").startsWith("第")}
        check(batch.size==2 && batch.map {it.getInt("people")}.sorted()==listOf(1,2))
        check(batch.map {it.getInt("group_id")}.distinct().size==1)
        click("第一趟带行李",partial=true);find("这一次出行")
        click("为这趟找车主");find("可邀请的行程");click("邀请车主接我");tickAll();click("发送这次邀请",scroll=false)
        seats(1 to 0,2 to 0);logout()
        login("13800000002");nav("行程");click("已约 0 / 4 人");click("小谢 · 1 人")
        openContact();find("13800000001");click("复制号码")
        click("拨打电话",scroll=false);Thread.sleep(500)
        val dialer=shell("dumpsys activity activities | grep topResumedActivity")
        check(dialer.contains("contacts") || dialer.contains("dialer")) {"System dialer did not open"}
        shell("am start -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        Thread.sleep(500);click("关闭",scroll=false)
        click("报价并表示愿意搭载");sendQuote("120");find("¥120",partial=true);seats(1 to 0);logout()
        login("13800000001");nav("行程");click("阿林师傅 · 1 人");find("¥120",partial=true)
        openContact();find("13800000002");click("关闭",scroll=false)
        click("同意乘坐");click("确认",scroll=false);find("已约好 · 时间待补");seats(1 to 1);screenshot("04-priced-agreement");logout()
        login("13800000002");nav("行程");click("已约 1 / 4 人")
        repeat(2) {click("补记电话约车");fill("乘客称呼","PhoneGuest");fill("乘客手机号","13900000222");click("登记已约好",scroll=false);find("已约 2 人 · 余 2 座")}
        seats(1 to 2)
        click("小谢 · 1 人");click("交由车主接替");click("陈师傅 ·",partial=true);logout()
        login("13800000003");nav("行程");click("接替");click("1 人 · 待确认",partial=true);click("确认接替");click("确认",scroll=false)
        seats(1 to 1,2 to 1);logout()
        login("13800000001");nav("行程");click("陈师傅 · 1 人");find("联系对方 · 13800000003")
        click("取消这次约定");click("确认",scroll=false);seats(1 to 1,2 to 0)
        status("Independent batch, different people/notes, private quote, mutual contact, confirmation, offline dedup and transfer passed")
    }
}
