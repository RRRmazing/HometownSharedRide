package cn.hometown.ride

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.data.RideRepository
import cn.hometown.ride.data.savedValue
import cn.hometown.ride.data.savedPlaceTitle
import cn.hometown.ride.ui.JourneyEnvelope
import cn.hometown.ride.ui.RideViewModel
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Short native-app check. Original account draft is restored in finally. */
class PhysicalHomeResetTest:MapUiHarness() {
    private fun described(label:String) {
        var n=roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()==label}
        while(!n.isClickable && n.parent!=null)n=n.parent
        check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(200)
    }
    private fun await(timeout:Long,ready:()->Boolean) {
        val end=SystemClock.elapsedRealtime()+timeout
        while(!ready() && SystemClock.elapsedRealtime()<end)Thread.sleep(100)
        check(ready()) {"Expected home state was not ready within ${timeout}ms"}
    }
    @Test fun devicePickupReturnsQuicklyAndOriginalDraftIsRestored() {
        check(shell("getprop ro.kernel.qemu")!="1")
        startApp();nav("找车");find("清除已填信息",scroll=true)
        lateinit var vm:RideViewModel
        instrumentation.runOnMainSync {
            val activity=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single()
            vm=ViewModelProvider(activity)[RideViewModel::class.java]
        }
        val owner=checkNotNull(vm.state.value.user).id
        val repo=RideRepository(instrumentation.targetContext)
        val original=vm.draft.value
        runBlocking {repo.initialize()}
        val before=runBlocking {repo.get("demands",mapOf("mine" to "true")).toString()}
        fun current()=Gson().fromJson(vm.draft.value,JourneyEnvelope::class.java).items.first()
        try {
            described("定位并设为上车点")
            await(25000) {vm.recentDevicePlace()!=null}
            described("上车地点");click("找不到地点？手动填写",scroll=false)
            fill("地点名称或地址","手选起点不能当作当前位置");click("使用此地点",scroll=false)
            Thread.sleep(1200)
            check(savedPlaceTitle(current().pickup)=="手选起点不能当作当前位置")
            repeat(3) {index->
                val device=checkNotNull(vm.recentDevicePlace()).savedValue()
                val started=SystemClock.elapsedRealtime()
                click("清除已填信息",scroll=false)
                await(2500) {current().pickup==device && current().dropoff.isBlank()}
                val elapsed=SystemClock.elapsedRealtime()-started
                check(elapsed<2500)
                check(current().date.isBlank() && current().people==1 && current().note.isBlank())
                find("想要去哪儿？");find("查看车主")
                status("Device pickup restored on clear ${index+1}: ${elapsed}ms")
            }
            Thread.sleep(800)
            check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString() in listOf("正在定位…","定位未成功，请点击定位重试或手动选点","无法识别此处地址，请重试或点击填写地点")})
            screenshot("physical-home-clear-native")
            check(runBlocking {repo.get("demands",mapOf("mine" to "true")).toString()}==before)
            status("Actual phone location succeeded; manual place stayed selected; three clears restored device pickup quickly; all demands unchanged")
        } finally {
            instrumentation.runOnMainSync {vm.saveDraft(original)}
            runBlocking {repo.saveDraft(owner,original)}
        }
    }
}
