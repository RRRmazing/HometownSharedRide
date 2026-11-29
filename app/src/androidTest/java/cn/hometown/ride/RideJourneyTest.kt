package cn.hometown.ride

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Requires a dedicated seeded backend on host port 8001; see scripts/Test-Android.ps1. */
class RideJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String, timeout: Long = 20000) {
        compose.waitUntil(timeout) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun login(phone: String, configure: Boolean) {
        waitFor("欢迎回来")
        if (configure) {
            compose.onNodeWithText("连接设置").performScrollTo().performClick()
            compose.onNodeWithTag("后端服务地址").performScrollTo().performTextReplacement("http://10.0.2.2:8001/")
        }
        compose.onNodeWithTag("手机号").performScrollTo().performTextReplacement(phone)
        compose.onNodeWithTag("password").performScrollTo().performTextReplacement("Hometown123!")
        compose.onNodeWithText("登录", substring = false).performScrollTo().performClick()
        waitFor("找顺风车")
    }

    private fun logout() {
        compose.onNodeWithText("我的", substring = false).performClick()
        waitFor("社区留言")
        compose.onNodeWithText("账号", substring = false).performClick()
        compose.onNodeWithText("退出登录", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("确认", substring = false).performClick()
        waitFor("欢迎回来")
    }

    @Test fun passengerAppliesDriverConfirmsAndPassengerSeesArrangement() {
        waitFor("欢迎回来")
        screenshot("01-login")
        login("13800000001", true)
        screenshot("02-explore")
        compose.onAllNodesWithText("查看 / 申请")[0].performClick()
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
        compose.onNodeWithText("安排", substring = false).performClick()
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
        screenshot("06-publish")
        compose.onNodeWithText("消息", substring = false).performClick()
        waitFor("出行消息")
        screenshot("07-notices")
        compose.onNodeWithText("我的", substring = false).performClick()
        waitFor("家乡留言墙")
        screenshot("08-community")
    }
}
