package cn.hometown.ride

import android.graphics.Rect
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Isolated emulator only: dedicated database seeded with the demo accounts. */
class AdminManagementTest : MapUiHarness() {
    private val photoPng = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    private fun texts() = roots().flatMap(::nodes).filter { it.isVisibleToUser }.mapNotNull { it.text?.toString() }
    private fun application(note: String) = JSONObject().put("note", note).put("photos", JSONArray().apply {
        for (kind in listOf("id_card", "driving_license", "vehicle_license", "vehicle")) {
            put(JSONObject().put("kind", kind).put("data_base64", photoPng))
        }
    })

    @Test fun adminHomeMembersApplicationsAndRejectReason() {
        check(shell("getprop ro.kernel.qemu") == "1")
        val passengerToken = apiToken("13800000001")
        request("drivers/apply", passengerToken, application("白色七座车，周末往返河源广州，可带行李。"))
        val registration = JSONObject(request("auth/register", body = JSONObject()
            .put("phone", "13900000333").put("name", "新车主甲").put("password", "hometown123")))
        val newDriverToken = registration.getString("token")
        request("drivers/apply", newDriverToken, application("银色轿车，已上传证件与车辆照片。"))

        startApp(); login("13800000009", configure = true)

        // Bottom navigation order is 申请 then 管理.
        val navNodes = roots().flatMap(::nodes).associateBy { it.contentDescription?.toString() }
        val applyNav = checkNotNull(navNodes["导航：申请"]).let { Rect().also { r -> navNodes["导航：申请"]!!.getBoundsInScreen(r) } }
        val manageNav = checkNotNull(navNodes["导航：管理"]).let { Rect().also { r -> navNodes["导航：管理"]!!.getBoundsInScreen(r) } }
        check(applyNav.centerX() < manageNav.centerX()) { "申请 should sit before 管理: $applyNav, $manageNav" }

        // Admin home header shows the 管 avatar and 管理员, with 社区留言 below 成员管理.
        find("管理员", scroll = false)
        find("管", scroll = false)
        check(texts().none { it == "圈管理员" || it == "查看公开主页" || it == "家乡圈里的消息" }) { "Old admin home labels remain: ${texts()}" }
        val membersRow = Rect().also { find("成员管理", scroll = false).getBoundsInScreen(it) }
        val communityRow = Rect().also { find("社区留言", scroll = false).getBoundsInScreen(it) }
        check(membersRow.top < communityRow.top) { "社区留言 should be below 成员管理" }
        find("在订单中提供联系方式", scroll = false)
        click("在订单中提供联系方式", scroll = false)
        find("联系电话", scroll = true)
        back()
        click("账号", scroll = false)
        find("退出登录", scroll = true)
        check(texts().none { it == "在订单中提供联系方式" }) { "Order contact settings should no longer sit inside 账号" }
        back()
        find("成员管理", scroll = false)
        screenshot("admin-home")

        // Pending applications live in 申请, not 成员管理; seed demo includes photos and note.
        nav("申请")
        find("小谢", scroll = true)
        find("新车主甲", scroll = true)
        find("返乡小杨", scroll = true)
        click("返乡小杨", scroll = true)
        find("车主申请", scroll = false)
        find("白色五菱宏光 · 粤P · 尾号 618，周末往返河源和广州，可带一个行李箱。")
        find("身份证", scroll = true)
        find("车辆照片", scroll = true)
        screenshot("admin-demo-application")
        back()
        click("小谢", scroll = true)
        find("车主申请", scroll = false)
        find("白色七座车，周末往返河源广州，可带行李。")
        find("身份证", scroll = true)
        find("车辆照片", scroll = true)
        screenshot("admin-application")
        click("驳回", scroll = true)
        fill("驳回原因", "车辆资料不清晰")
        click("确认驳回", scroll = false)
        find("已驳回车主申请", partial = true)
        val notices = JSONArray(request("notices", passengerToken))
        check((0 until notices.length()).any {
            val text = notices.getJSONObject(it).getString("text")
            text.contains("被驳回") && text.contains("车辆资料不清晰")
        }) { "Rejection notice with reason was not delivered" }
        screenshot("admin-rejected")

        click("新车主甲", scroll = true)
        find("银色轿车，已上传证件与车辆照片。")
        click("通过", scroll = true)
        click("确认", scroll = false)
        find("已通过车主准入", partial = true)
        val approved = JSONObject(request("me", newDriverToken))
        check(approved.getString("role") == "driver") { "Approved applicant should become driver" }
        screenshot("admin-approved")

        // Member management lists only drivers, sorted by initial letter.
        nav("管理")
        click("成员管理")
        find("搜索车主昵称", scroll = false)
        check(texts().none { it == "管理员" || it == "尚未申请" || it == "待确认" }) { "Member list shows excluded rows: ${texts()}" }
        val liu = Rect().also { find("刘建国", scroll = false).getBoundsInScreen(it) }
        val sheng = Rect().also { find("盛开的花", scroll = false).getBoundsInScreen(it) }
        val xin = Rect().also { find("新车主甲", scroll = false).getBoundsInScreen(it) }
        check(liu.top < sheng.top && sheng.top < xin.top) { "Member order should be L, S, X" }
        screenshot("admin-members")
        click("盛开的花", scroll = false)
        find("车主信息", scroll = false)
        check(texts().none { it == "停用账号" || it == "恢复账号" }) { "Removed account actions remain" }
        back()

        click("刘建国")
        find("车主信息", scroll = false)
        check(texts().none { it.contains("#") || it == "成员与车主审核" }) { "Member detail still shows old labels: ${texts()}" }
        back(); find("搜索车主昵称", scroll = false)
        fill("搜索车主昵称", "刘")
        find("刘建国", scroll = false)
        check(texts().none { it == "盛开的花" || it == "新车主甲" }) { "Search did not filter members: ${texts()}" }
        screenshot("admin-member-search")
        status("Admin home, swapped tabs, member sorting/search and application approve/reject with reason passed")
    }
}
