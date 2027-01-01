package cn.hometown.ride

import android.content.pm.ApplicationInfo
import cn.hometown.ride.data.RideRepository
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.security.MessageDigest

/** Explicit opt-in; only a dedicated emulator, the actual non-debuggable classroom APK. */
class ClassroomInstallationJourneyTest:NativeUiHarness() {
    @Test fun verifyFreshInstallationAndPersistedIndependentCopy() {
        check(arguments.getString("allowClassroomEmulator")=="yes")
        check(packageName=="cn.hometown.ride.devicecheck")
        check(instrumentation.targetContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE==0)
        val prop=automation.executeShellCommand("getprop ro.kernel.qemu")
        check(android.os.ParcelFileDescriptor.AutoCloseInputStream(prop).bufferedReader().use {it.readText().trim()}=="1")
        val phase=arguments.getString("phase")!!
        check(phase in listOf("A","B"))
        val repository=RideRepository(instrumentation.targetContext)
        runBlocking {
            repository.initialize()
            val user=repository.authenticate("13800000003","hometown123",null,"passenger_driver")
            check(user.id==3 && user.isDriver)
            val credential=checkNotNull(repository.authHeaders()["X-Demo-Installation"])
            check(credential.length==64)
            val orders=repository.get("agreements").asJsonArray
            check(orders.any {it.asJsonObject.get("id").asInt==42 && it.asJsonObject.get("status").asString=="pending"})
            check(orders.any {it.asJsonObject.get("id").asInt==43 && it.asJsonObject.get("status").asString=="confirmed"})
            val chats=repository.get("conversations").asJsonArray
            check(chats.size()>0 && chats.none {it.asJsonObject.get("pinned").asBoolean})
            if(phase=="A") {
                val cid=chats[0].asJsonObject.get("id").asInt
                repository.put("conversations/$cid/pin",mapOf("pinned" to true))
                repository.authenticate("13800000003","hometown123",null,"passenger_driver")
                check(repository.get("conversations").asJsonArray.any {it.asJsonObject.get("id").asInt==cid && it.asJsonObject.get("pinned").asBoolean})
            }
            val fingerprint=MessageDigest.getInstance("SHA-256").digest(credential.toByteArray()).joinToString("") {"%02x".format(it)}.take(16)
            status("CLASSROOM_$phase installation=$fingerprint; fixed master orders 42 pending / 43 confirmed; ${if(phase=="A")"pin persists after login" else "fresh copy unaffected by A pin"}")
        }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("am start --user 0 -W -n $packageName/cn.hometown.ride.MainActivity")).use {it.readBytes()}
        val until=System.currentTimeMillis()+100000
        while(System.currentTimeMillis()<until) {
            val all=roots().flatMap(::nodes).filter {it.isVisibleToUser}
            if(all.any {it.text?.toString()=="暂不开启"})click("暂不开启",scroll=false)
            val nav=all.firstOrNull {it.contentDescription?.toString()=="导航：我的"}
            if(nav!=null) {
                var node=nav
                while(!node!!.isClickable && node.parent!=null)node=node.parent
                check(node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                find("切换成用户")
                screenshot("classroom-$phase")
                status("Classroom $phase native UI and blue role switch entry displayed")
                return
            }
            Thread.sleep(300)
        }
        error("Classroom native UI not ready")
    }
}
