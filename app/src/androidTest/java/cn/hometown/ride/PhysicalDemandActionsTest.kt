package cn.hometown.ride

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.data.RideRepository
import cn.hometown.ride.ui.RideViewModel
import cn.hometown.ride.ui.groupDemandSeries
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.math.abs

/** No real demand is added/deleted. Temporary per-source form drafts are restored. */
class PhysicalDemandActionsTest:MapUiHarness() {
    private fun absent(vararg labels:String)=check(roots().flatMap(::nodes).none {it.isVisibleToUser && (it.text?.toString() in labels || it.contentDescription?.toString() in labels)})
    private fun setNote(value:String) {
        val field=roots().flatMap(::nodes).first {it.isVisibleToUser && it.isEditable}
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)}))
        Thread.sleep(300)
    }
    private fun bound(n:AccessibilityNodeInfo)=Rect().also {n.getBoundsInScreen(it)}
    @Test fun actionsListDraftAndHistoryAreUsableWithoutChangingPhoneDemands() {
        check(shell("getprop ro.kernel.qemu")!="1")
        startApp()
        val readyUntil=android.os.SystemClock.elapsedRealtime()+45000
        while(android.os.SystemClock.elapsedRealtime()<readyUntil && roots().flatMap(::nodes).none {it.isVisibleToUser && it.contentDescription?.toString()?.startsWith("导航：")==true})Thread.sleep(250)
        nav("行程");click("我的需求",scroll=false)
        lateinit var vm:RideViewModel
        instrumentation.runOnMainSync {
            val activity=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single()
            vm=ViewModelProvider(activity)[RideViewModel::class.java]
        }
        val repo=RideRepository(instrumentation.targetContext);runBlocking {repo.initialize()}
        val owner=checkNotNull(vm.state.value.user).id
        fun snapshot()=runBlocking {repo.get("demands",mapOf("mine" to "true")).toString()}
        val before=snapshot()
        val series=groupDemandSeries(vm.state.value.myDemands)
        val root=series.first {it.activePairs.isNotEmpty()}.activePairs.first().outbound
        val key="${root.id}_repeat"
        val old=runBlocking {vm.readDemandForm(key)}
        try {
            absent("添加出行","取消去程","取消回程")
            click(root.date,scroll=true);find("修改这趟去程");find("保存这趟去程")
            absent("已保存的去程","添加回程")
            val mode=bound(find("拼车"))
            val plus=bound(roots().flatMap(::nodes).first {it.isVisibleToUser && it.contentDescription?.toString()=="增加人数"})
            check(abs(mode.centerY()-plus.centerY())<mode.height())
            screenshot("physical-demand-editor-actions")
            click("再来一趟",scroll=true);find("已保存的去程");find("添加",scroll=true)
            val deletes=roots().flatMap(::nodes).filter {it.isVisibleToUser && it.text?.toString()=="取消"}
            check(deletes.any {node->var n:AccessibilityNodeInfo?=node;var disabled=false;while(n!=null){disabled=disabled || !n.isEnabled;n=n.parent};disabled})
            setNote("测试草稿：退出再进入仍保留")
            screenshot("physical-demand-repeat-list")
            back();find("修改这趟去程");click("再来一趟",scroll=true);find("测试草稿：退出再进入仍保留")
            back();find("修改这趟去程");back();find("我的出行")
            click("【查看多趟】",scroll=true);find("多趟行程");absent("添加出行","已添加回程")
            screenshot("physical-demand-series-no-side-controls")
            click("添加回程",scroll=true);find("添加回程");find("保存这趟回程",scroll=true);find("取消这趟回程",scroll=true)
            absent("已添加回程","已保存的去程")
            screenshot("physical-demand-return-form")
            back();find("多趟行程");back();find("我的出行")
            nav("我的");click("历史行程",scroll=true);find("历史行程")
            check(snapshot()==before)
            status("Phone: no card side controls; people share mode row; editor actions; saved-list current delete disabled; draft survives re-entry; per-card return and history open; all real demands unchanged")
        } finally {
            runBlocking {repo.saveDemandForm(owner,key,old)}
        }
    }
}
