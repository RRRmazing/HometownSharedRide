package cn.hometown.ride

import android.app.Application
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.User
import cn.hometown.ride.ui.*
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AccountHomeLayoutTest {
    @get:Rule val compose=createComposeRule()
    private class LayoutApplication(context:Context):Application() {init {attachBaseContext(context)}}
    @Before fun emulatorOnly() {
        val command=InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("getprop ro.kernel.qemu")
        check(ParcelFileDescriptor.AutoCloseInputStream(command).bufferedReader().use {it.readText().trim()}=="1")
    }
    private fun verifyRole(role:String) {
        val model=RideViewModel(LayoutApplication(InstrumentationRegistry.getInstrumentation().context))
        var exits=0;var opened=""
        val snapshot=RideState(user=User(id=1,name="演示账号",role=role,driver_status=if(role=="driver")"approved"else"none"),server="https://private-api.example.test/")
        compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
            Box(Modifier.width(320.dp).height(640.dp)) {AccountHome(snapshot,model,{opened=it},{exits++})}
        }}}
        compose.onNodeWithText("账号").assertDoesNotExist()
        compose.onNodeWithText(snapshot.server).assertDoesNotExist()
        compose.onNodeWithText("当前服务").assertDoesNotExist()
        compose.onNodeWithText("退出登录").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("确定退出当前账号？").assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        compose.runOnIdle {assertEquals(0,exits);assertEquals("",opened)}
        compose.onNodeWithText("退出登录").performClick()
        compose.onNodeWithText("确认").performClick()
        compose.runOnIdle {assertEquals(1,exits);assertEquals("",opened)}
    }
    @Test fun passengerLogoutIsDirectAndDoesNotExposeServer()=verifyRole("passenger")
    @Test fun driverLogoutIsDirectAndDoesNotExposeServer()=verifyRole("driver")
    @Test fun adminLogoutIsDirectAndDoesNotExposeServer()=verifyRole("admin")
}
