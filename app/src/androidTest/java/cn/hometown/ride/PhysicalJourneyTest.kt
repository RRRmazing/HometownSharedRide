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

/** Physical-variant acceptance using platform actions, preserving the user's IME and display. */
@org.junit.Ignore("Legacy 1.0.0 navigation; use RedesignJourneyTest")
@RunWith(AndroidJUnit4::class)
class PhysicalJourneyTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val packageName get() = instrumentation.targetContext.packageName
    private val arguments get() = InstrumentationRegistry.getArguments()
    private val backendUrl get() = arguments.getString("backendUrl", "http://127.0.0.1:18001/")
    private var assertionToken: String? = null

    private fun request(path: String, token: String? = null, body: JSONObject? = null): String {
        val connection = URL(backendUrl + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            check(connection.responseCode in 200..299) { "Assertion API failed: $path (${connection.responseCode})" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }

    private fun token(): String = assertionToken ?: JSONObject(request("auth/login", body = JSONObject()
        .put("phone", "13800000001").put("password", "hometown123"))).getString("token").also { assertionToken = it }

    private fun seats(vararg expected: Pair<Int, Int>) {
        val trips = JSONArray(request("trips", token()))
        val actual = (0 until trips.length()).map { trips.getJSONObject(it) }.associate { it.getInt("id") to it.getInt("reserved") }
        check(expected.all { actual[it.first] == it.second }) { "Seat ledger mismatch: $actual" }
        status("Server seat ledger verified: ${expected.toMap()}")
    }

    private fun nodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = buildList {
        add(root)
        for (index in 0 until root.childCount) root.getChild(index)?.let { addAll(nodes(it)) }
    }

    private fun roots(): List<AccessibilityNodeInfo> {
        val info = automation.serviceInfo
        val windowFlag = android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if (info.flags and windowFlag == 0) {
            info.flags = info.flags or windowFlag
            automation.serviceInfo = info
        }
        return listOfNotNull(automation.rootInActiveWindow).filter { it.packageName?.toString() == packageName }
            .ifEmpty { automation.windows.mapNotNull { it.root }.filter { it.packageName?.toString() == packageName } }
    }

    private fun find(text: String, partial: Boolean = false, scroll: Boolean = false): AccessibilityNodeInfo {
        val deadline = System.currentTimeMillis() + 30000
        var attempt = 0
        while (System.currentTimeMillis() < deadline) {
            val roots = roots()
            for (root in roots) {
                nodes(root).firstOrNull {
                    it.isVisibleToUser && if (partial) it.text?.toString()?.contains(text) == true else it.text?.toString() == text
                }?.let { return it }
            }
            if (scroll && attempt < 8) {
                val scrollable = roots.flatMap(::nodes).filter { it.isScrollable }
                scrollable.lastOrNull()?.performAction(if (attempt < 4) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            }
            Thread.sleep(300)
            attempt++
        }
        screenshot("failure")
        error("Visible control not found: $text")
    }

    private fun click(text: String, partial: Boolean = false, scroll: Boolean = true) {
        val deadline = System.currentTimeMillis() + 15000
        while (System.currentTimeMillis() < deadline) {
            var node = find(text, partial, scroll)
            while (!node.isClickable && node.parent != null) node = node.parent
            if (node.isClickable && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Thread.sleep(300)
                return
            }
            Thread.sleep(250)
        }
        screenshot("failure")
        error("Click failed: $text")
    }

    private fun fill(label: String, value: String) {
        var node = find(label, scroll = true)
        while (!node.isEditable && node.parent != null) node = node.parent
        check(node.isEditable) { "Editable field not found: $label" }
        check(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        })) { "Text replacement failed: $label" }
        Thread.sleep(150)
    }

    private fun screenshot(name: String) {
        check(roots().isNotEmpty()) { "Acceptance app is not visible; screenshot skipped" }
        Thread.sleep(200)
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        val bitmap = checkNotNull(automation.takeScreenshot())
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun status(message: String) {
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "\n$message\n") })
    }

    private fun login(phone: String, configure: Boolean = false) {
        find("忘记密码？")
        val role = if (phone == "13800000009") "管理员" else "乘客/车主"
        click(role, scroll = false)
        if (configure) {
            instrumentation.runOnMainSync { cn.hometown.ride.ui.DebugServerBridge.change?.invoke(backendUrl) }
            Thread.sleep(1000)
        }
        fill("手机号", phone)
        fill("密码（至少 8 位）", "hometown123")
        click("登录")
        find(if (phone == "13800000009") "社区留言" else if (phone in listOf("13800000002", "13800000003", "13900000111")) "找乘客" else "找顺风车")
        status("UI login passed: $phone")
    }

    private fun logout(admin: Boolean = false) {
        val alreadyOnAccountPage = roots().flatMap(::nodes).any { it.isVisibleToUser && it.text?.toString() == "账号" }
        // The admin flow is already in management; a selected nav item need not expose CLICK.
        if (!admin && !alreadyOnAccountPage) click("我的", scroll = false)
        click("账号")
        click("退出登录")
        click("确认", scroll = false)
        find("忘记密码？")
        // Logout revokes all sessions, including the independent assertion token.
        assertionToken = null
    }

    private fun clickInCard(anchor: String, button: String) {
        var node = find(anchor, scroll = true)
        while (true) {
            nodes(node).firstOrNull { it.text?.toString() == button }?.let {
                var action = it
                while (!action.isClickable && action.parent != null) action = action.parent
                check(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                return
            }
            node = node.parent ?: error("$button is not in the card $anchor")
        }
    }

    @Test fun passengerDriverOfflineTransferCancellationAndAdmission() {
        assumeTrue("Use only the isolated physical acceptance package", packageName == "cn.hometown.ride.devicecheck")
        // OEM background-start restrictions also apply to instrumentation context launches.
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(
            "am start -W -n $packageName/cn.hometown.ride.MainActivity"
        )).use { it.readBytes() }
        find("忘记密码？")
        screenshot("01-login")
        login("13800000001", configure = true)
        screenshot("02-passenger-home")
        seats(1 to 0, 2 to 0)
        click("查看 / 申请")
        click("需求 #1", partial = true)
        val consent = find("车主接受后，我就确定乘坐；申请尚未确认时不占座。", scroll = true)
        val consentBounds = Rect().also { consent.getBoundsInScreen(it) }
        val checkbox = roots().flatMap(::nodes).filter { it.isCheckable && it.isVisibleToUser }.minByOrNull {
            val bounds = Rect().also { rect -> it.getBoundsInScreen(rect) }
            kotlin.math.abs(bounds.centerY() - consentBounds.centerY())
        }
        check(checkNotNull(checkbox).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        Thread.sleep(250)
        click("发送申请", scroll = false)
        click("安排", scroll = false)
        find("等待车主确认，申请暂不占座。")
        screenshot("03-pending-no-seat")
        seats(1 to 0)
        status("Passenger application remains pending without reserving seats")
        logout()
        login("13800000002")
        screenshot("04-driver-home")
        click("车主管理", scroll = false)
        click("可以接")
        click("确认", scroll = false)
        find("接人时间：待补充，已约好的承诺仍然有效", scroll = true)
        screenshot("05-confirmed-time-pending")
        seats(1 to 1)
        click("补充接人安排")
        fill("具体接人时间", "14:30")
        click("保存并通知", scroll = false)
        find("接人时间：14:30", scroll = true)
        logout()
        login("13800000001")
        click("安排", scroll = false)
        find("接人时间：14:30")
        find("上车：镇中心广场东门")
        screenshot("06-passenger-pickup")
        click("消息", scroll = false)
        find("出行消息")
        screenshot("07-notices")
        status("Driver confirmation and passenger pickup details passed")
        logout()
        login("13800000002")
        click("车主管理", scroll = false)
        click("行程与余座")
        for (attempt in 0..1) {
            click("补记电话约车")
            fill("乘客称呼", "PhoneGuest")
            fill("乘客手机号", "13900000222")
            click("登记已约好", scroll = false)
            find("已约 2 人 / 可载 4 人 · 余 2 座", scroll = true)
            seats(1 to 2)
        }
        screenshot("08-offline-deduplicated")
        click("乘客名单")
        clickInCard("乘客 小谢 · 1 人", "交由车主接替")
        click("陈师傅 ·", partial = true)
        seats(1 to 2, 2 to 0)
        status("Duplicate offline registration preserves the two-seat total")
        logout()
        login("13800000003")
        click("车主管理", scroll = false)
        click("接替请求")
        click("确认接替")
        click("确认", scroll = false)
        find("已接替", partial = true)
        seats(1 to 1, 2 to 1)
        screenshot("09-transfer-accepted")
        logout()
        login("13800000001")
        click("安排", scroll = false)
        find("车主 陈师傅 · 1 人")
        find("电话联系 · 13800000003")
        screenshot("10-passenger-new-driver")
        click("取消这次约定")
        click("确认", scroll = false)
        find("已取消", partial = true)
        seats(1 to 1, 2 to 0)
        check(JSONArray(request("demands?mine=true", token())).getJSONObject(0).getString("status") == "open")
        click("我的需求")
        find("寻找中")
        screenshot("11-cancelled-demand-restored")
        status("Driver transfer, passenger contact change and demand recovery passed")
        logout()
        click("注册账号")
        fill("怎么称呼你", "PhoneDriver")
        fill("手机号", "13900000111")
        fill("密码（至少 8 位）", "hometown123")
        click("注册并进入")
        find("找顺风车")
        click("我的", scroll = false)
        click("申请成为车主")
        fill("车辆说明", "White seven seat car")
        fill("车辆核查说明", "Show vehicle papers to admin offline")
        click("提交准入申请")
        find("申请已提交", partial = true)
        logout()
        for (phone in listOf("13800000002", "13800000003")) {
            login(phone)
            click("我的", scroll = false)
            click("车辆与准入")
            click("我认识这位车主")
            fill("认识依据，例如同村、一起出行过", "Same hometown for years")
            click("提交认识依据")
            find("认识依据已记录", partial = true)
            logout()
        }
        login("13800000009")
        click("申请", scroll = false)
        click("PhoneDriver")
        click("通过", scroll = false)
        click("确认", scroll = false)
        find("已通过车主准入", partial = true)
        screenshot("12-admin-approved")
        logout(admin = true)
        login("13900000111")
        click("发布", scroll = false)
        find("发布车主行程")
        screenshot("13-converted-driver")
        status("New passenger registration, two vouches and exclusive driver conversion passed")
        logout()
        login("13800000001")
        screenshot("14-ready-for-manual-check")
    }
}
