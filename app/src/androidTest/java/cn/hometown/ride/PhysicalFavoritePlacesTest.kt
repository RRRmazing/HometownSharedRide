package cn.hometown.ride

import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.RideViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Real installed app and logged-in account; local fixtures restored by outer runner. No business writes. */
class PhysicalFavoritePlacesTest:MapUiHarness() {
    private fun described(label:String) {
        val end=SystemClock.elapsedRealtime()+10000
        do {
            var n=roots().flatMap(::nodes).firstOrNull {it.isVisibleToUser && it.contentDescription?.toString()==label}
            if(n!=null) {
                while(!n!!.isClickable && n.parent!=null)n=n.parent
                check(n!!.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(350);return
            }
            Thread.sleep(150)
        } while(SystemClock.elapsedRealtime()<end)
        error("Missing described control: $label")
    }
    private fun buttonEnabled(text:String):Boolean {
        var n=find(text)
        while(!n.isClickable && n.parent!=null)n=n.parent
        return n.isEnabled
    }
    private fun longPress(text:String) {
        var n=find(text,scroll=true)
        while(!n.isLongClickable && n.parent!=null)n=n.parent
        check(n.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK));Thread.sleep(450)
    }
    private fun remark(text:String) {
        val n=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text)
        }));Thread.sleep(300)
    }
    private fun checked(label:String):Boolean = roots().flatMap(::nodes).first {
        it.isVisibleToUser && it.contentDescription?.toString()=="勾选$label"
    }.isChecked
    @Test fun existingAccountFavoriteAddressFlow() {
        check(shell("getprop ro.kernel.qemu")!="1")
        startApp()
        val loadedBy=SystemClock.elapsedRealtime()+130000
        while(roots().flatMap(::nodes).none {it.contentDescription?.toString()?.contains("导航：")==true} && SystemClock.elapsedRealtime()<loadedBy)Thread.sleep(300)
        nav("找车")
        lateinit var vm:RideViewModel
        instrumentation.runOnMainSync {
            val activity=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single()
            vm=ViewModelProvider(activity)[RideViewModel::class.java]
        }
        val owner=checkNotNull(vm.state.value.user) {"Existing account must stay logged in"}.id
        val repo=RideRepository(instrumentation.targetContext)
        val draft=vm.draft.value
        val points=listOf(
            Place("核验上车点·广州南站","广州市番禺区石壁街道广州南站",22.9888,113.2695,id="local-check-a"),
            Place("核验到达点·大学北门","广州市番禺区大学城外环东路",23.056,113.407,id="local-check-b"))
        runBlocking {
            repo.rememberPlace(owner,points[1]);repo.rememberPlace(owner,points[0])
            repo.rememberPlace(owner,points[0].copy(latitude=22.98881,id=null))
            check(repo.recentPlaces(owner).count {it.title==points[0].title}==1)
        }
        try {
            described("上车地点");click("常用地址",scroll=false);described("返回");find("最近选择",scroll=true)
            find(points[0].title,scroll=true)
            check(roots().flatMap(::nodes).count {it.isVisibleToUser && it.text?.toString()==points[0].title}==1)
            check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="找不到地点？手动填写"})
            longPress(points[0].title);find("设为常用地址")
            check(!buttonEnabled("确认"))
            remark("   ");check(!buttonEnabled("确认"))
            remark("家😀".repeat(12));find("18/18");check(buttonEnabled("确认"))
            screenshot("favorite-address-dialog")
            remark("核验甲");click("确认",scroll=false);find("最近选择")
            longPress(points[1].title);remark("核验乙");click("确认",scroll=false)
            click("常用地址",scroll=false);find("核验甲");find("核验乙")
            check(!buttonEnabled("使用此地址"))
            click("核验甲",scroll=false);check(checked("核验甲") && !checked("核验乙"))
            described("勾选核验乙");check(checked("核验乙") && !checked("核验甲"))
            described("勾选核验乙");check(!checked("核验乙") && !buttonEnabled("使用此地址"))
            click("核验甲",scroll=false);screenshot("favorite-address-list")
            click("使用此地址",scroll=false)
            val deadline=SystemClock.elapsedRealtime()+5000
            while(!vm.draft.value.contains(points[0].title) && SystemClock.elapsedRealtime()<deadline)Thread.sleep(100)
            check(vm.draft.value.contains(points[0].title))
            described("上车地点");click("常用地址",scroll=false);find("核验甲")
            check(runBlocking {RideRepository(instrumentation.targetContext).favoritePlaces(owner)}.any {it.remark=="核验甲"})
            click("核验甲",scroll=false);described("删除核验甲")
            check(!buttonEnabled("使用此地址"));find("核验乙")
            described("删除核验乙")
            check(runBlocking {repo.favoritePlaces(owner)}.none {it.remark in listOf("核验甲","核验乙")})
            screenshot("favorite-address-after-delete")
            described("返回");described("返回")
            check(vm.state.value.user?.id==owner)
            status("Real phone passed: original login; recent dedup; no manual entry; long press dialog; blank disabled; 18 Unicode limit; save/reopen; whole-row and checkbox exclusive selection; deselect; apply to draft; external deletion and clear selection. No business submissions.")
        } finally {
            instrumentation.runOnMainSync {vm.saveDraft(draft)}
            Thread.sleep(700)
        }
    }
}
