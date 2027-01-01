package cn.hometown.ride

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.hometown.ride.ui.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real Compose actions and API requests, dedicated emulator/local PostgreSQL only. */
class RoleSpaceIntegrationTest:NativeUiHarness() {
    @get:Rule val compose=createComposeRule()
    private class TestApplication(context:Context):Application() {
        private val folder=File(context.filesDir,"role-space-${System.nanoTime()}")
        init {attachBaseContext(context)}
        override fun getApplicationContext():Context=this
        override fun getFilesDir():File=folder.apply {mkdirs()}
    }
    private fun await(condition:()->Boolean) {
        val until=System.currentTimeMillis()+45000
        while(!condition() && System.currentTimeMillis()<until)Thread.sleep(50)
        check(condition()) {"Role-space state did not update"}
    }
    private fun requireEmulator() {
        val command=automation.executeShellCommand("getprop ro.kernel.qemu")
        check(android.os.ParcelFileDescriptor.AutoCloseInputStream(command).bufferedReader().use {it.readText().trim()}=="1")
    }
    @Test fun driverSwitchesToEmptyPassengerSpaceAndBackWithoutLosingTrips() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        requireEmulator()
        lateinit var model:RideViewModel
        instrumentation.runOnMainSync {model=RideViewModel(TestApplication(instrumentation.targetContext))}
        await {model.state.value.initialized}
        instrumentation.runOnMainSync {model.login(backendUrl,"13800000003","hometown123",null)}
        await {model.state.value.user?.isDriver==true && !model.state.value.busy}
        val original=model.state.value.user!!
        val trips=model.state.value.myTrips.map {it.id}
        compose.setContent {val state by model.state.collectAsState();RideTheme {AccountHome(state,model,{})}}
        compose.onNodeWithText("切换成用户").performClick()
        compose.waitUntil(45000) {model.state.value.user?.isPassenger==true && !model.state.value.busy}
        assertNotEquals(original.id,model.state.value.user!!.id)
        assertEquals(original.phone,model.state.value.user!!.phone)
        assertTrue(model.state.value.myDemands.isEmpty())
        assertTrue(model.state.value.agreements.isEmpty())
        assertTrue(model.state.value.conversations.isEmpty())
        val passengerId=model.state.value.user!!.id
        compose.onNodeWithText("切换成车主").performClick()
        compose.waitUntil(45000) {model.state.value.user?.id==original.id && !model.state.value.busy}
        assertEquals(trips,model.state.value.myTrips.map {it.id})
        compose.onNodeWithText("切换成用户").performClick()
        compose.waitUntil(45000) {model.state.value.user?.id==passengerId && !model.state.value.busy}
    }

    @Test fun unapprovedPassengerStaysInPassengerSpaceWithApplicationHint() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        requireEmulator()
        val phone="139"+(System.currentTimeMillis()%100000000).toString().padStart(8,'0')
        request("auth/register",body=JSONObject().put("phone",phone).put("name","未申请车主").put("password","hometown123"))
        lateinit var model:RideViewModel
        instrumentation.runOnMainSync {model=RideViewModel(TestApplication(instrumentation.targetContext))}
        await {model.state.value.initialized}
        instrumentation.runOnMainSync {model.login(backendUrl,phone,"hometown123",null)}
        await {model.state.value.user?.isPassenger==true && !model.state.value.busy}
        val id=model.state.value.user!!.id
        compose.setContent {val state by model.state.collectAsState();RideTheme {AccountHome(state,model,{})}}
        compose.onNodeWithText("切换成车主").performClick()
        compose.waitUntil(45000) {model.state.value.message?.contains("请先申请成为车主")==true && !model.state.value.busy}
        assertEquals(id,model.state.value.user!!.id)
        assertTrue(model.state.value.user!!.isPassenger)
    }
}
