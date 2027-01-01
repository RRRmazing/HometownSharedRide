package cn.hometown.ride

import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.Test
import java.io.File

/** Explicit opt-in, existing account, navigation and read-only checks only. */
class SafePhoneReviewTest:NativeUiHarness() {
    private fun visible()=roots().flatMap(::nodes).filter {it.isVisibleToUser}
    private fun action(description:String) {
        var node=visible().first {it.contentDescription?.toString()==description}
        while(!node.isClickable && node.parent!=null)node=node.parent
        check(node.packageName?.toString()==packageName && node.isEnabled)
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        Thread.sleep(600)
    }
    private fun capture(name:String) {
        check(roots().isNotEmpty())
        val image=checkNotNull(automation.takeScreenshot())
        File(instrumentation.targetContext.filesDir,"phone-review-$name.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
    @Test fun reviewRoleSpaceEntryAndReturnToOriginalSpace() {
        check(arguments.getString("allowPhoneRoleSpace")=="yes")
        check(packageName=="cn.hometown.ride.devicecheck")
        ParcelFileDescriptorReader.run(automation,"am start --user 0 -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        fun waitUntilReady(condition:()->Boolean) {
            val end=System.currentTimeMillis()+90000
            while(!condition() && System.currentTimeMillis()<end)Thread.sleep(300)
            check(condition()) {"Own app role-space screen not ready; stop without any fallback taps"}
        }
        fun hasNavigation(label:String)=visible().any {it.contentDescription?.toString()=="导航：$label"}
        fun hasText(label:String)=visible().any {it.text?.toString()==label}
        waitUntilReady {hasNavigation("我的")}
        action("导航：我的")
        val wasDriver=hasText("切换成用户")
        check(wasDriver || hasText("切换成车主"))
        capture("role-space-before")
        click(if(wasDriver)"切换成用户"else"切换成车主",scroll=false)
        fun applicationHint()=visible().any {it.text?.toString()?.contains("请先申请成为车主")==true}
        val targetNavigation=if(wasDriver)"找车"else"找乘客"
        waitUntilReady {hasNavigation(targetNavigation) || applicationHint()}
        if(applicationHint()) {
            check(!wasDriver && hasText("切换成车主"))
            capture("role-space-application-hint")
            status("Passenger role-space entry checked: application hint shown, original account and space retained; no application, logout or business changes")
            return
        }
        action("导航：我的")
        val returnLabel=if(wasDriver)"切换成车主"else"切换成用户"
        find(returnLabel)
        capture("role-space-switched")
        click(returnLabel,scroll=false)
        waitUntilReady {hasNavigation(if(wasDriver)"找乘客"else"找车")}
        action("导航：我的")
        find(if(wasDriver)"切换成用户"else"切换成车主")
        capture("role-space-returned")
        status("Role spaces switched and returned to original ${if(wasDriver)"driver"else"passenger"} space; same login account retained; no orders, demands, messages or other-app data modified")
    }
    @Test fun reviewDirectLogoutWithoutLoggingOut() {
        check(arguments.getString("allowPhoneReadOnly")=="yes")
        check(packageName=="cn.hometown.ride.devicecheck")
        ParcelFileDescriptorReader.run(automation,"am start --user 0 -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        val until=System.currentTimeMillis()+90000
        val labels=listOf("导航：我的","导航：管理")
        while(visible().none {it.contentDescription?.toString() in labels} && System.currentTimeMillis()<until)Thread.sleep(400)
        val navigation=visible().firstOrNull {it.contentDescription?.toString() in labels}
        org.junit.Assume.assumeTrue("Existing account not ready; no login or account switch performed",navigation!=null)
        action(navigation!!.contentDescription.toString())
        check(visible().none {it.text?.toString()=="账号" || it.text?.toString()=="当前服务" || it.text?.toString()?.contains("onrender.com")==true})
        click("退出登录",scroll=true)
        find("确定退出当前账号？")
        capture("direct-logout-confirmation")
        click("返回",scroll=false)
        check(visible().none {it.text?.toString()=="确定退出当前账号？"})
        status("Direct logout entry and confirmation checked; cancelled without logging out; server address is absent")
    }
    @Test fun reviewRestoredDemoIntentWithoutAccepting() {
        check(arguments.getString("allowPhoneReadOnly")=="yes")
        check(packageName=="cn.hometown.ride.devicecheck")
        ParcelFileDescriptorReader.run(automation,"am start --user 0 -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        val end=System.currentTimeMillis()+30000
        while(visible().none {it.contentDescription?.toString()=="导航：对话"} && System.currentTimeMillis()<end)Thread.sleep(300)
        action("导航：对话")
        click("【盛开的花】",scroll=false)
        find("查看搭载意向")
        check(visible().none {it.text?.toString()=="查看行程订单"})
        capture("restored-chat")
        click("查看搭载意向",scroll=false)
        find("车主搭载意向")
        find("同意报价并约好",scroll=true)
        capture("restored-intent")
        action("返回")
        status("Restored demo remains a driver intent; existing entry opens the original intent details; acceptance button was inspected but never clicked")
    }
    @Test fun reviewConversationPinActionsWithoutChangingData() {
        check(arguments.getString("allowPhoneReadOnly")=="yes")
        check(packageName=="cn.hometown.ride.devicecheck")
        ParcelFileDescriptorReader.run(automation,"am start --user 0 -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        // Existing account may need a cloud cold start; never sign in or modify settings here.
        val until=System.currentTimeMillis()+90000
        while(visible().none {it.contentDescription?.toString()=="导航：对话"} && System.currentTimeMillis()<until)Thread.sleep(300)
        check(visible().any {it.contentDescription?.toString()=="导航：对话"}) {"Existing account not ready; stop without signing in or modifying settings"}
        action("导航：对话")
        val loaded=System.currentTimeMillis()+90000
        fun controlsReady()=visible().any {node->node.actionList.any {it.label?.toString() in listOf("置顶对话","取消置顶")}}
        while(!controlsReady() && System.currentTimeMillis()<loaded)Thread.sleep(300)
        check(controlsReady()) {"Conversation pin control not available"}
        check(visible().any {node->node.actionList.any {it.label?.toString()=="删除对话"}})
        capture("conversation-pin-controls")
        action("筛选对话性质")
        for(option in listOf("全部","有效订单","车主意向","我的邀请"))find(option)
        check(visible().none {it.text?.toString()=="指定行程"}) {"Driver-only trip filter must not appear for passenger account"}
        click("全部",scroll=false)
        status("Original phone account: conversation list exposes independent pin/unpin and delete actions; passenger filter keeps the original four options and hides driver-only trip filter; no pin, delete, account switch or order action was performed")
    }
    @Test fun reviewExistingPassengerPagesWithoutBusinessWrites() {
        check(arguments.getString("allowPhoneReadOnly")=="yes")
        check(packageName=="cn.hometown.ride.devicecheck")
        // Start only this app; never send generic Back, tap coordinates or open another app.
        ParcelFileDescriptorReader.run(automation,"am start --user 0 -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")
        Thread.sleep(1800)
        val end=System.currentTimeMillis()+30000
        while(visible().none {it.contentDescription?.toString()=="导航：行程"} && System.currentTimeMillis()<end)Thread.sleep(300)
        check(visible().any {it.contentDescription?.toString()=="导航：行程"}) {"Existing account not ready; stop without signing in or modifying settings"}
        action("导航：行程")
        find("有效订单");capture("orders")
        if(visible().any {it.text?.toString()=="正在生效"}) {
            click("正在生效",scroll=false)
            find("本次总价",partial=true)
            capture("order-detail")
            action("上车地点")
            find("其他APP打开")
            check(visible().none {it.text?.toString() in listOf("使用此地点","保存地点","搜索地点")})
            Thread.sleep(1800)
            capture("map")
            action("返回")
            find("本次总价",partial=true)
            action("返回")
            status("Existing confirmed order: exact location strips and read-only map opened without editing the order or launching another app")
        }
        action("导航：对话")
        find("全部");capture("dialogs")
        action("筛选对话性质")
        for(option in listOf("全部","有效订单","车主意向","我的邀请"))find(option)
        check(visible().none {it.text?.toString() in listOf("熟人认证","乘客意向","我的意向")})
        click("有效订单",scroll=false)
        capture("filtered-dialogs")
        action("导航：行程")
        status("Existing passenger account: journey page, conversation categories and filtering verified; no business writes, account changes, settings changes, other-app actions or coordinate taps")
    }
}

private object ParcelFileDescriptorReader {
    fun run(automation:android.app.UiAutomation,command:String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {it.readBytes()}
}
