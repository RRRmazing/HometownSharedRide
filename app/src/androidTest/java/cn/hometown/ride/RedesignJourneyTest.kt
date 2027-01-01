package cn.hometown.ride

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

@org.junit.Ignore("Historical 1.2 UI; replaced by MapBatchJourneyTest for the current navigation")
@RunWith(AndroidJUnit4::class)
class RedesignJourneyTest : NativeUiHarness() {
    @Test fun nativeRedesignJourney() {
        assumeTrue("Use an isolated acceptance package", packageName in listOf("cn.hometown.ride.debug", "cn.hometown.ride.devicecheck"))
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("am start -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")).use { it.readBytes() }
        waitForLoginPage(); screenshot("01-login")
        login("13800000001", configure = true)
        screenshot("02-search-home"); nav("我的"); find("账号"); nav("找车")
        click("查看候选行程"); find("候选行程"); screenshot("03-timetable-results")
        click("阿林师傅"); find("熟人认识依据")
        screenshot("03b-driver-profile")
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("input keyevent 3")).use { it.readBytes() }
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("am start -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")).use { it.readBytes() }
        find("熟人认识依据")
        back(); find("候选行程")
        click("下午 14:00—16:00"); find("这趟顺风车"); click("申请同行")
        click("需求 #1", partial = true); consent(); click("发送申请", scroll = false)
        find("这趟顺风车"); nav("行程"); click("阿林师傅 · 1 人")
        find("等待车主确认 · 暂不占座"); screenshot("04-pending")
        seats(1 to 0, 2 to 0); logout()
        login("13800000002"); screenshot("05-driver-discovery")
        nav("行程"); click("已约 0 / 4 人"); find("乘客名单")
        click("小谢 · 1 人"); click("可以接"); click("确认", scroll = false)
        find("已约好 · 时间待补"); screenshot("06-confirmed")
        seats(1 to 1); click("补充接人安排"); fill("具体接人时间", "14:30"); click("保存并通知", scroll = false)
        find("14:30"); back(); find("乘客名单")
        for (attempt in 0..1) {
            click("补记电话约车"); fill("乘客称呼", "PhoneGuest"); fill("乘客手机号", "13900000222")
            click("登记已约好", scroll = false); find("已约 2 人 · 余 2 座"); seats(1 to 2)
        }
        screenshot("07-driver-roster")
        click("小谢 · 1 人"); click("交由车主接替"); click("陈师傅 ·", partial = true)
        find("乘车约定"); seats(1 to 2, 2 to 0); logout()
        login("13800000003"); nav("行程"); click("接替"); click("1 人 · 待确认", partial = true)
        find("车主接替"); screenshot("08-handover")
        click("确认接替"); click("确认", scroll = false); find("1 人 · 已接替"); seats(1 to 1, 2 to 1); logout()
        login("13800000001"); nav("行程"); click("陈师傅 · 1 人")
        find("联系对方 · 13800000003"); find("镇中心广场东门"); screenshot("09-passenger-details")
        click("约定历史"); find("约定历史"); find("接替", partial = true); screenshot("10-history"); back()
        click("取消这次约定"); click("确认", scroll = false); find("已取消", partial = true); seats(1 to 1, 2 to 0)
        check(JSONArray(request("demands?mine=true", token())).getJSONObject(0).getString("status") == "open")
        nav("找车"); click("发布乘车需求")
        fill("上车地点", "TownA"); fill("下车地点", "CityB")
        click("下一步"); fill("重复周数（1—12）", "2")
        val switches = roots().flatMap(::nodes).filter { it.isCheckable && it.isVisibleToUser }
        check(switches.first().performAction(AccessibilityNodeInfo.ACTION_CLICK))
        screenshot("11-publish-step")
        click("核对并发布"); find("核对 4 次出行"); screenshot("12-publish-review")
        click("确认发布", scroll = false); rootPage()
        val list = JSONArray(request("demands?mine=true", token()))
        val recurring = (0 until list.length()).map { list.getJSONObject(it) }.filter { it.optString("pickup") in listOf("TownA", "CityB") }
        check(recurring.size == 4); check(recurring.map { it.getInt("group_id") }.distinct().size == 1)
        nav("行程"); click("需求"); click("定期往返日历"); find("定期往返"); screenshot("13-recurring-calendar")
        click("上车区域 → 下车区域 · 1 人"); find("这一次出行"); click("取消这一次"); click("确认", scroll = false)
        val after = JSONArray(request("demands?mine=true", token()))
        val groupIds = recurring.map { it.getInt("id") }
        val statuses = (0 until after.length()).map { after.getJSONObject(it) }.filter { it.getInt("id") in groupIds }.map { it.getString("status") }
        check(statuses.count { it == "cancelled" } == 1 && statuses.count { it == "open" } == 3)
        status("Calendar cancellation affects exactly one of four occurrences")
        nav("消息"); screenshot("14-notices"); logout()
        click("注册账号"); fill("怎么称呼你", "PhoneDriver"); fill("手机号", "13900000111")
        fill("密码（至少 8 位）", "hometown123"); click("注册并进入"); find("这次，去哪里？")
        nav("我的"); click("申请成为车主"); fill("车辆说明", "White seven seat car")
        fill("车辆核查说明", "Show vehicle papers to admin offline"); click("提交准入申请"); find("申请已提交", partial = true); logout()
        for (phone in listOf("13800000002", "13800000003")) {
            login(phone); nav("我的"); click("车辆与准入"); click("我认识这位车主")
            fill("认识依据", "Same hometown for years"); click("提交认识依据")
            find("认识依据已记录", partial = true); logout()
        }
        login("13800000009"); click("申请", scroll = false); click("PhoneDriver")
        click("通过", scroll = false); click("确认", scroll = false); find("已通过车主准入", partial = true); screenshot("15-admin-approved"); logout(admin = true)
        login("13900000111"); click("发布车主行程")
        fill("出发地（大致地点）", "NewTown"); fill("目的地（大致地点）", "NewCity")
        fill("备注（选填）", "Small bags welcome"); click("发布车主行程")
        rootPage(); nav("行程"); find("NewTown"); screenshot("16-converted-driver")
        status("Native navigation, confirmation, offline de-duplication, transfer, calendar, publishing and role admission passed")
    }
}
