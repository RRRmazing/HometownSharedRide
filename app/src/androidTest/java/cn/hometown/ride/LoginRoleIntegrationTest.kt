package cn.hometown.ride

import android.app.Application
import android.content.Context
import cn.hometown.ride.ui.RideViewModel
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Dedicated emulator, dedicated PostgreSQL and seeded demo accounts only. */
class LoginRoleIntegrationTest : NativeUiHarness() {
    private class TestApplication(context: Context) : Application() {
        private val folder = File(context.filesDir, "login-role-${System.nanoTime()}")
        init { attachBaseContext(context) }
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = folder.apply { mkdirs() }
    }
    private fun await(condition: () -> Boolean) {
        val until = System.currentTimeMillis() + 60000
        while (!condition() && System.currentTimeMillis() < until) Thread.sleep(50)
        check(condition()) { "Local login state did not update" }
    }
    private fun login(model: RideViewModel, phone: String, role: String, name: String? = null) {
        instrumentation.runOnMainSync { model.login(backendUrl, phone, "hometown123", name, role) }
        await { ((!model.state.value.busy && model.state.value.message != null) || model.state.value.user != null) }
        await { !model.state.value.busy }
    }
    private fun logout(model: RideViewModel) {
        instrumentation.runOnMainSync { model.logout() }
        await { model.state.value.user == null && !model.state.value.busy }
    }

    @Test fun adminTabIsSeparateAndMemberTabAcceptsPassengerAndDriver() {
        check(backendUrl.startsWith("http://127.0.0.1:"))
        val app = TestApplication(instrumentation.targetContext)
        lateinit var model: RideViewModel
        instrumentation.runOnMainSync { model = RideViewModel(app) }
        await { model.state.value.initialized && !model.state.value.busy }

        login(model, "13800000003", "admin")
        assertNull(model.state.value.user)
        assertTrue(model.state.value.message.orEmpty().contains("不是管理员账号"))

        login(model, "13800000009", "passenger_driver")
        assertNull(model.state.value.user)
        assertTrue(model.state.value.message.orEmpty().contains("管理员标签"))

        // A failed tab check must not leave a saved session for the next start.
        lateinit var fresh: RideViewModel
        instrumentation.runOnMainSync { fresh = RideViewModel(app) }
        await { fresh.state.value.initialized && !fresh.state.value.busy }
        assertNull(fresh.state.value.user)

        login(model, "13800000003", "passenger_driver")
        assertEquals("driver", model.state.value.user?.role)
        logout(model)

        login(model, "13800000001", "passenger_driver")
        assertEquals("passenger", model.state.value.user?.role)
        logout(model)

        login(model, "13800000009", "admin")
        assertEquals("admin", model.state.value.user?.role)
        logout(model)

        login(model, "13900999031", "passenger_driver", name = "新注册乘客")
        assertEquals("passenger", model.state.value.user?.role)
        assertEquals("none", model.state.value.user?.driver_status)
        status("Member tab accepts passenger and driver accounts; admin tab accepts only admin; mismatched tabs rejected without saving a session; passenger registration succeeded on real backend")
    }
}
