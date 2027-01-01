package cn.hometown.ride

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.ui.LoginScreen
import cn.hometown.ride.ui.RideState
import cn.hometown.ride.ui.RideTheme
import cn.hometown.ride.ui.RideViewModel
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class LoginLayoutTest {
    @get:Rule val compose = createComposeRule()
    private fun vm() = RideViewModel(InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application)
    private val state = RideState(initialized = true, server = "http://127.0.0.1:18001/")

    @Test fun loginHasTwoRoleTabsAccountLinksAndForgotPasswordNotice() {
        compose.setContent { RideTheme { LoginScreen(state, vm()) } }
        compose.onNodeWithText("家乡顺风车").assertIsDisplayed()
        compose.onNodeWithText("家乡出行").assertDoesNotExist()
        compose.onNodeWithText("欢迎回来").assertDoesNotExist()
        compose.onNodeWithContentDescription("登录身份").assertExists()
        compose.onNodeWithText("乘客/车主").assertIsDisplayed()
        compose.onNodeWithText("管理员").assertIsDisplayed()
        compose.onNodeWithText("乘客").assertDoesNotExist()
        compose.onNodeWithText("车主").assertDoesNotExist()
        compose.onNodeWithTag("login-role-passenger_driver").assertIsSelected()
        compose.onNodeWithText("登录").assertIsDisplayed()
        compose.onNodeWithText("连接设置").assertDoesNotExist()
        compose.onNodeWithText("后端服务地址").assertDoesNotExist()
        compose.onNodeWithText("USB 验收：127.0.0.1:18001").assertDoesNotExist()
        compose.onNodeWithText("注册账号").assertIsDisplayed()
        compose.onNodeWithText("忘记密码？").assertIsDisplayed()
        val register = compose.onNodeWithText("注册账号").fetchSemanticsNode().boundsInRoot
        val forgot = compose.onNodeWithText("忘记密码？").fetchSemanticsNode().boundsInRoot
        check(abs(register.center.y - forgot.center.y) < 24f) { "注册账号 and 忘记密码？ must share one row: $register vs $forgot" }
        check(forgot.left >= register.right) { "忘记密码？ must sit to the right of 注册账号: $register vs $forgot" }

        compose.onNodeWithText("忘记密码？").performClick()
        compose.onNodeWithText("功能尚在开发").assertIsDisplayed()
        compose.onNodeWithText("知道了").performClick()
        compose.onNodeWithText("功能尚在开发").assertDoesNotExist()

        compose.onNodeWithText("管理员").performClick()
        compose.onNodeWithTag("login-role-admin").assertIsSelected()
        compose.onNodeWithText("怎么称呼你").assertDoesNotExist()
        compose.onNodeWithText("登录").assertIsDisplayed()
        compose.onNodeWithText("注册账号").performClick()
        compose.onNodeWithTag("login-role-passenger_driver").assertIsSelected()
        compose.onNodeWithText("怎么称呼你").assertIsDisplayed()
        compose.onNodeWithText("注册并进入").assertIsDisplayed()
        compose.onNodeWithText("已有账号？去登录").performClick()
        compose.onNodeWithText("怎么称呼你").assertDoesNotExist()
        compose.onNodeWithText("登录").assertIsDisplayed()

        compose.onNodeWithText("管理员").performClick()
        compose.onNodeWithTag("login-role-admin").assertIsSelected()
        compose.onNodeWithText("注册账号").assertIsDisplayed()
        compose.onNodeWithText("忘记密码？").assertIsDisplayed()
    }

    @Test fun demoAccountsAreScopedToTheSelectedRoleTab() {
        compose.setContent { RideTheme { LoginScreen(state, vm()) } }
        compose.onNodeWithText("演示账号").performScrollTo().performClick()
        // 乘客/车主 tab: passenger and driver demo accounts only.
        compose.onNodeWithText("13800000001").assertExists()
        compose.onNodeWithText("13800000003").assertExists()
        compose.onNodeWithText("13800000009").assertDoesNotExist()
        compose.onAllNodesWithText("使用").assertCountEquals(2)
        compose.onAllNodesWithText("密码：hometown123").assertCountEquals(2)

        // 管理员 tab: admin demo account only.
        compose.onNodeWithText("管理员").performClick()
        compose.onNodeWithTag("login-role-admin").assertIsSelected()
        compose.onNodeWithText("13800000009").assertExists()
        compose.onNodeWithText("13800000001").assertDoesNotExist()
        compose.onNodeWithText("13800000003").assertDoesNotExist()
        compose.onAllNodesWithText("使用").assertCountEquals(1)
        compose.onAllNodesWithText("密码：hometown123").assertCountEquals(1)
        compose.onAllNodesWithText("使用")[0].performScrollTo().performClick()
        compose.onNodeWithTag("login-role-admin").assertIsSelected()

        // Back to member tab: admin demo entry disappears and both member accounts return.
        compose.onNodeWithText("乘客/车主").performClick()
        compose.onNodeWithTag("login-role-passenger_driver").assertIsSelected()
        compose.onNodeWithTag("手机号").performTextClearance()
        compose.onNodeWithText("13800000001").assertExists()
        compose.onNodeWithText("13800000003").assertExists()
        compose.onNodeWithText("13800000009").assertDoesNotExist()
        compose.onAllNodesWithText("使用").assertCountEquals(2)
        compose.onAllNodesWithText("密码：hometown123").assertCountEquals(2)
        compose.onAllNodesWithText("使用")[1].performScrollTo().performClick()
        compose.onNodeWithTag("login-role-passenger_driver").assertIsSelected()
    }

    @Test fun narrowLargeTextKeepsTabsAndLinksOnOneRow() {
        compose.setContent {
            RideTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                    Box(Modifier.width(320.dp).height(640.dp)) { LoginScreen(state, vm()) }
                }
            }
        }
        for (label in listOf("乘客/车主", "管理员")) compose.onNodeWithText(label).assertIsDisplayed()
        compose.onNodeWithText("忘记密码？").assertIsDisplayed()
        compose.onNodeWithText("注册账号").assertIsDisplayed()
        val width = with(compose.density) { 320.dp.toPx() }
        val register = compose.onNodeWithText("注册账号").fetchSemanticsNode().boundsInRoot
        val forgot = compose.onNodeWithText("忘记密码？").fetchSemanticsNode().boundsInRoot
        check(register.left >= 0f && register.right <= width + 1f) { "注册账号 clipped: $register width=$width" }
        check(forgot.left >= 0f && forgot.right <= width + 1f) { "忘记密码？ clipped: $forgot width=$width" }
        check(register.right <= forgot.left) { "Account links overlap at 320dp/1.5x: $register vs $forgot" }
        check(abs(register.center.y - forgot.center.y) < 32f) { "Account links wrapped: $register vs $forgot" }
        compose.onNodeWithText("忘记密码？").performClick()
        compose.onNodeWithText("功能尚在开发").assertIsDisplayed()
        compose.onNodeWithText("知道了").performClick()
    }
}
