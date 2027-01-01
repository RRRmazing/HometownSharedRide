package cn.hometown.ride

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.ui.DebugServerBridge
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Requires a dedicated seeded backend; emulator and physical-device scripts supply it. */
class RideJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val arguments get() = InstrumentationRegistry.getArguments()

    private fun waitFor(text: String, timeout: Long = 20000) {
        compose.waitUntil(timeout) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForLogin(timeout: Long = 20000) {
        compose.waitUntil(timeout) { compose.onAllNodesWithContentDescription("登录身份").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun roleTab(phone: String) = if (phone == "13800000009") "admin" else "passenger_driver"

    private fun screenshot(name: String) {
        compose.waitUntil(15000) {
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        // Wait for SurfaceFlinger to present the frame whose semantics we checked.
        Thread.sleep(250)
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun checkTextFits(text: String) {
        compose.onAllNodesWithText(text, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>()
            check(action(layouts) && layouts.isNotEmpty())
            // Compose can reuse a wider paragraph for centered text; its glyph
            // coordinates retain that paragraph's alignment offset. Measure the
            // visible span per line instead of counting the cached blank margin.
            for (layout in layouts) {
                val lines = layout.layoutInput.text.text.indices.filter { !layout.layoutInput.text.text[it].isWhitespace() }.groupBy { layout.getLineForOffset(it) }
                for (indices in lines.values) {
                    val boxes = indices.map { layout.getBoundingBox(it) }
                    val span = boxes.maxOf { it.right } - boxes.minOf { it.left }
                    check(span <= layout.size.width + 1f && boxes.minOf { it.top } >= -1f && boxes.maxOf { it.bottom } <= layout.size.height + 1f) {
                        "Text clipped: $text visibleWidth=$span size=${layout.size}"
                    }
                }
            }
        }
    }

    private fun checkResponsiveHome(driver: Boolean = false) {
        // Physical phones retain their owner's display and font settings.
        if (arguments.getString("responsiveCheck", "true") != "true") return
        val density = compose.activity.resources.displayMetrics.density
        try {
            for ((width, scale) in listOf(360 to 1f, 320 to 1f, 320 to 1.3f)) {
                shell("wm size ${(width * density).toInt()}x${(820 * density).toInt()}")
                shell("settings put system font_scale $scale")
                compose.waitUntil(15000) {
                    val config = compose.activity.resources.configuration
                    kotlin.math.abs(config.screenWidthDp - width) <= 2 && kotlin.math.abs(config.fontScale - scale) < .02f
                }
                waitFor(if (driver) "找乘客" else "找顺风车")
                if (!driver) compose.onAllNodesWithText("查看 / 申请")[0].performScrollTo()
                screenshot("responsive-${if (driver) "driver" else "passenger"}-${width}-${scale}")
                val texts = if (driver) listOf("车主行程", "车主管理", "我的") else listOf("河源 · 家乡镇", "广州 · 大学城", "查看 / 申请", "我的")
                for (text in texts) checkTextFits(text)
            }
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm size reset")
            compose.waitUntil(15000) { compose.activity.resources.configuration.screenWidthDp > 360 && compose.activity.resources.configuration.fontScale < 1.02f }
            compose.waitForIdle()
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(350)
        }
    }

    private fun login(phone: String, configure: Boolean) {
        waitForLogin()
        if (configure) {
            val url = arguments.getString("backendUrl", "http://10.0.2.2:8001/")
            InstrumentationRegistry.getInstrumentation().runOnMainSync { DebugServerBridge.change?.invoke(url) }
            compose.waitUntil(15000) { DebugServerBridge.current?.invoke()?.trimEnd('/') == url.trimEnd('/') }
        }
        compose.onNodeWithTag("login-role-${roleTab(phone)}").performClick()
        compose.onNodeWithTag("手机号").performScrollTo().performTextReplacement(phone)
        compose.onNodeWithTag("password").performScrollTo().performTextReplacement("hometown123")
        compose.onNodeWithText("登录", substring = false).performScrollTo().performClick()
        waitFor(if (phone == "13800000009") "社区留言" else if (phone in listOf("13800000002", "13800000003", "13900000111")) "找乘客" else "找顺风车")
    }

    private fun logout() {
        if (compose.onAllNodesWithText("我的", substring = false).fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithText("我的", substring = false).performClick()
        else compose.onNodeWithText("管理", substring = false).performClick()
        waitFor("社区留言")
        compose.onNodeWithText("账号", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("退出登录", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("确认", substring = false).performClick()
        waitForLogin()
    }

    @Test fun passengerAppliesDriverConfirmsAndPassengerSeesArrangement() {
        waitForLogin()
        screenshot("01-login")
        login("13800000001", true)
        screenshot("02-explore")
        checkResponsiveHome()
        compose.waitUntil(15000) { !compose.onAllNodesWithText("查看 / 申请")[0].fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) }
        compose.onAllNodesWithText("查看 / 申请")[0].performScrollTo().performClick()
        waitFor("需求 #1")
        compose.onNodeWithText("需求 #1", substring = true).performScrollTo().performClick()
        compose.onNodeWithTag("applicationConsent").performScrollTo().performClick()
        compose.onNodeWithText("发送申请").performClick()
        waitFor("已发送，等待车主确认")
        compose.onNodeWithText("安排", substring = false).performClick()
        waitFor("等待车主确认，申请暂不占座。")
        screenshot("03-pending")
        logout()
        login("13800000002", false)
        compose.onNodeWithText("找顺风车", substring = false).assertDoesNotExist()
        screenshot("09-driver-home")
        checkResponsiveHome(driver = true)
        compose.onNodeWithText("发布", substring = false).performClick()
        waitFor("发布车主行程")
        compose.onNodeWithText("往返与定期出行").assertDoesNotExist()
        screenshot("10-driver-publish")
        compose.onNodeWithText("车主管理", substring = false).performClick()
        waitFor("可以接")
        compose.onNodeWithText("可以接").performScrollTo().performClick()
        compose.onNodeWithText("确认", substring = false).performClick()
        waitFor("已约好，接人时间可以稍后补充")
        screenshot("04-confirmed")
        compose.onNodeWithText("补充接人安排").performScrollTo().performClick()
        compose.onNodeWithTag("具体接人时间").performTextReplacement("14:30")
        compose.onNodeWithTag("上车地点").performTextReplacement("镇中心广场东门")
        compose.onNodeWithText("保存并通知").performClick()
        waitFor("已更新并通知乘客")
        logout()
        login("13800000001", false)
        compose.onNodeWithText("安排", substring = false).performClick()
        waitFor("接人时间：14:30")
        compose.onNodeWithText("接人时间：14:30").assertExists()
        screenshot("05-pickup")
        compose.onNodeWithText("发布", substring = false).performClick()
        waitFor("一次发布，清楚安排每一程")
        compose.onNodeWithText("我要出车").assertDoesNotExist()
        screenshot("06-publish")
        compose.onNodeWithText("消息", substring = false).performClick()
        waitFor("出行消息")
        screenshot("07-notices")
        compose.onNodeWithText("我的", substring = false).performClick()
        waitFor("家乡留言墙")
        screenshot("08-community")
        logout()
        compose.onNodeWithText("注册账号").performScrollTo().performClick()
        compose.onNodeWithTag("怎么称呼你").performScrollTo().performTextReplacement("转为车主测试")
        compose.onNodeWithTag("手机号").performScrollTo().performTextReplacement("13900000111")
        compose.onNodeWithTag("password").performScrollTo().performTextReplacement("hometown123")
        compose.onNodeWithText("注册并进入").performScrollTo().performClick()
        waitFor("找顺风车")
        compose.onNodeWithText("我的", substring = false).performClick()
        compose.onNodeWithText("申请成为车主", substring = false).performClick()
        compose.onNodeWithTag("车辆说明（车型、颜色、车牌部分信息）").performScrollTo().performTextReplacement("白色七座商务车")
        compose.onNodeWithTag("车辆核查说明（如何向管理员出示人车关系资料）").performScrollTo().performTextReplacement("线下向管理员出示证件核查")
        compose.onNodeWithText("提交准入申请").performScrollTo().performClick()
        waitFor("申请已提交")
        logout()
        for (phone in listOf("13800000002", "13800000003")) {
            login(phone, false)
            compose.onNodeWithText("我的", substring = false).performClick()
            compose.onNodeWithText("车辆与准入").performClick()
            compose.onNodeWithText("我认识这位车主").performScrollTo().performClick()
            compose.onNodeWithTag("认识依据，例如同村、一起出行过").performTextReplacement("同村认识多年")
            compose.onNodeWithText("提交认识依据").performClick()
            waitFor("认识依据已记录")
            logout()
        }
        login("13800000009", false)
        compose.onNodeWithText("出行", substring = false).assertDoesNotExist()
        compose.onNodeWithText("申请", substring = false).performClick()
        compose.onNodeWithText("PhoneDriver").performClick()
        compose.onNodeWithText("通过", substring = false).performClick()
        compose.onNodeWithText("确认", substring = false).performClick()
        waitFor("已通过车主准入")
        screenshot("11-admin-approval")
        logout()
        login("13900000111", false)
        compose.onNodeWithText("找顺风车", substring = false).assertDoesNotExist()
        compose.onNodeWithText("发布", substring = false).performClick()
        waitFor("发布车主行程")
        screenshot("12-converted-driver")
    }
}
