package cn.hometown.ride
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.RideViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Test
class PhysicalOrderContactTest:PhysicalConversationNetwork() {
    private fun backOnce() {shell("input keyevent 4");Thread.sleep(400)}
    private fun switch(label:String) {
        val row=find(label).parent
        val toggle=nodes(row).firstOrNull {it.isCheckable} ?: roots().flatMap(::nodes).filter {it.isCheckable}.let {it[if(label=="展示电话")0 else 1]}
        check(toggle.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(300)
    }
    @Test fun originalAccountSettingsAndOrder() {
        check(shell("getprop ro.kernel.qemu")!="1")
        startApp();awaitMainRoot()
        lateinit var vm:RideViewModel
        instrumentation.runOnMainSync {vm=ViewModelProvider(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single())[RideViewModel::class.java]}
        val repo=RideRepository(instrumentation.targetContext)
        val original=runBlocking {repo.initialize();repo.decode<User>(repo.get("me"))}
        val originalToken=repo.token
        val originalOrders=runBlocking {repo.get("agreements").toString()}
        fun restore() {runBlocking {repo.put("me/contact-settings",mapOf("phone" to original.order_phone,"wechat" to original.wechat,"show_phone" to original.show_phone,"show_wechat" to original.show_wechat))};instrumentation.runOnMainSync {vm.refresh()};Thread.sleep(1800)}
        try {
            nav("我的");click("账号",scroll=true);click("在订单中提供联系方式",scroll=true)
            find("联系电话");find("微信号");find("展示电话");find("展示微信号")
            screenshot("order-contact-settings-phone")
            fill("联系电话",original.order_phone)
            fill("微信号",if(original.wechat.isBlank()) "order_check_hidden" else original.wechat)
            if(original.show_phone)switch("展示电话")
            if(original.show_wechat)switch("展示微信号")
            click("保存联系方式",scroll=true)
            Thread.sleep(1800)
            val hidden=runBlocking {repo.decode<User>(repo.get("me"))}
            check(!hidden.show_phone && !hidden.show_wechat)
            check(hidden.phone==original.phone && hidden.order_phone==original.order_phone)
            backOnce();click("在订单中提供联系方式",scroll=true)
            find(if(original.wechat.isBlank()) "order_check_hidden" else original.wechat,scroll=true,partial=true)
            screenshot("order-contact-settings-reopened")
            restore();backOnce();nav("行程");find("有效订单")
            val rows=vm.state.value.agreements.filter {it.id !in vm.state.value.user!!.hidden_orders && it.status in listOf("pending","confirmed","completed")}
            check(rows.size==1) {"Expected one rebuilt demo order"}
            val a=rows.single();check(a.total_price_cents==15000)
            find("正在生效");find("¥150");find("车主：${a.driver_name}");find("1 人")
            find(a.pickup.ifBlank {a.origin});find(a.dropoff.ifBlank {a.destination})
            val bounds=android.graphics.Rect().also {find(a.driver_name,partial=true).getBoundsInScreen(it)}
            val screen=automation.takeScreenshot()!!;val width=screen.width;screen.recycle()
            shell("dumpsys gfxinfo $packageName reset")
            repeat(4) { round ->
                shell("input swipe ${(width*.85).toInt()} ${bounds.centerY()} ${(width*.25).toInt()} ${bounds.centerY()} 300")
                val remove=find("移除记录")
                if(round==0) screenshot("effective-order-remove-disabled")
                var removeButton=remove
                while(!removeButton.isClickable && removeButton.parent!=null) removeButton=removeButton.parent
                check(!removeButton.isEnabled) {"Valid order remove button must be greyed out"}
                check(roots().flatMap(::nodes).none {it.text?.toString()=="删除"}) {"Old delete label still visible"}
                if(round==0) screenshot("effective-order-remove-disabled")
                Thread.sleep(200)
                shell("input swipe ${(width*.25).toInt()} ${bounds.centerY()} ${(width*.85).toInt()} ${bounds.centerY()} 300")
                Thread.sleep(250)
            }
            screenshot("effective-order-phone")
            click(a.driver_name,partial=true)
            find("联系对方",scroll=true);find("点击拨打",scroll=true)
            check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()?.contains("约定 #")==true})
            check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="询问 / 联系"})
            check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.contentDescription?.toString()=="复制电话号码"})
            screenshot("effective-order-detail-phone")
            click("点击拨打",scroll=true);Thread.sleep(800)
            val top=shell("dumpsys activity activities")
            check(top.contains("dialer",ignoreCase=true) || top.contains("contacts",ignoreCase=true)) {"Dialer did not open"}
            shell("input keyevent 4");Thread.sleep(400)
            startApp()
            click("约定历史",scroll=true)
            find("】接单",partial=true,scroll=true)
            find("】转移订单给新车主",partial=true,scroll=true)
            check(roots().flatMap(::nodes).none {it.text?.toString()?.contains("seed_order_contact")==true}) {"Internal marker leaked into history"}
            check(roots().flatMap(::nodes).none {it.text?.toString()?.contains(":v1")==true}) {"Internal marker leaked into history"}
            screenshot("agreement-history-phone")
            backOnce()
            check(runBlocking {repo.get("agreements").toString()}==originalOrders)
            check(repo.token==originalToken)
            status("Real phone passed: original session; separate settings; edit/save/reopen; both hidden; preferences restored; one quoted order; new card layout; valid order remove greyed and labelled; dialer opened without placing a call; history shows Chinese label without internal marker; agreements unchanged.")
        } finally {restore()}
    }
}
