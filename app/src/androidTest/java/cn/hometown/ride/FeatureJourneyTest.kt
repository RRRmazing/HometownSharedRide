package cn.hometown.ride

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@org.junit.Ignore("Historical 1.2 UI; replaced by MapFeatureJourneyTest for the current navigation")
@RunWith(AndroidJUnit4::class)
class FeatureJourneyTest : NativeUiHarness() {
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    private fun apiToken(phone: String): String = JSONObject(request("auth/login", body = JSONObject().put("phone", phone).put("password", "Hometown123!"))).getString("token")

    @Test fun editNoticeDriverAndPushJourney() {
        assumeTrue("Use an isolated acceptance package", packageName in listOf("cn.hometown.ride.debug", "cn.hometown.ride.devicecheck"))
        shell("am start -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        if (roots().flatMap(::nodes).none { it.text?.toString() == "欢迎回来" }) {
            val admin = roots().flatMap(::nodes).any { it.contentDescription?.toString()?.contains("导航：管理") == true }
            logout(admin)
        }
        click("第一次来？注册账号")
        fill("怎么称呼你", "FeatureUser")
        fill("手机号", "13900000222")
        fill("密码（至少 8 位）", "Hometown123!")
        click("注册并进入"); find("这次，去哪里？")

        click("发布乘车需求")
        fill("上车地点", "FeatureTown")
        fill("下车地点", "FeatureCity")
        click("下一步"); click("核对并发布"); find("核对 1 次出行")
        click("确认发布", scroll = false); rootPage()

        nav("行程"); click("需求"); click("单次出行"); find("这一次出行")
        click("编辑"); find("编辑需求")
        fill("下车地点", "FeatureCity2")
        click("下一步"); click("保存修改")
        find("需求已修改", partial = true); find("FeatureCity2", partial = true)
        rootPage(); nav("找车")

        click("按车主找车"); find("找车主"); find("阿林师傅"); screenshot("30-driver-list")
        click("阿林师傅"); find("活跃度", partial = true); screenshot("31-driver-schedule")
        click("推送我的需求"); find("推送我的需求"); click("推送需求", scroll = false)
        find("已推送给车主", partial = true); logout()

        login("13800000002")
        nav("消息"); click("约车请求", partial = true); screenshot("32-notice-category")
        click("全部已读", scroll = false); find("已将「约车请求」标为已读", partial = true)
        nav("行程"); click("已约 1 / 4 人"); find("乘客名单")
        click("编辑行程"); find("编辑行程"); fill("备注（选填）", "Feature trip note")
        click("保存修改"); find("行程已修改", partial = true); find("乘客名单")
        click("FeatureUser · 1 人"); find("乘客推送 · 等待你审核 · 暂不占座")
        click("纳入行程"); click("确认", scroll = false); find("已约好 · 时间待补")

        val driverToken = apiToken("13800000002")
        val driverTrips = JSONArray(request("trips?mine=true", driverToken))
        check((0 until driverTrips.length()).any { driverTrips.getJSONObject(it).getInt("id") == 1 && driverTrips.getJSONObject(it).getInt("reserved") == 2 }) { "Driver accepted demand did not reserve the seat" }
        val newToken = apiToken("13900000222")
        val demands = JSONArray(request("demands?mine=true", newToken))
        check((0 until demands.length()).any { demands.getJSONObject(it).getString("dropoff") == "FeatureCity2" && demands.getJSONObject(it).getString("status") == "matched" }) { "Edited demand was not matched after driver acceptance" }
        status("Edit demand/trip, remark, notice categories, driver list and push/accept passed")
    }
}
