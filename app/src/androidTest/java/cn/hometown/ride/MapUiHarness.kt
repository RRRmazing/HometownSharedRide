package cn.hometown.ride

import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

open class MapUiHarness : NativeUiHarness() {
    @get:org.junit.Rule val failureScreenshot=object:org.junit.rules.TestWatcher() {
        override fun failed(error:Throwable,description:org.junit.runner.Description) {runCatching {screenshot("failure-${description.methodName}")}}
    }
    protected fun shell(command:String)=ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use {it.readText().trim()}
    protected fun apiToken(phone:String)=JSONObject(request("auth/login",body=JSONObject().put("phone",phone).put("password","hometown123"))).getString("token")
    protected fun startApp() {shell("am start -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity");Thread.sleep(800)}
    protected fun tickAll() {
        roots().flatMap(::nodes).filter {it.isVisibleToUser && it.className?.toString()=="android.widget.CheckBox" && it.isCheckable && !it.isChecked}.forEach {check(it.performAction(AccessibilityNodeInfo.ACTION_CLICK))}
        Thread.sleep(300)
    }
    protected fun place(label:String,value:String) {click(label);fill("地点名称或地址",value);click("使用此地点",scroll=false)}
    protected fun note(value:String) {
        find("再来一趟",scroll=true)
        var field=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="本趟备注"}
        while(!field.isEditable && field.parent!=null)field=field.parent
        check(field.isEditable)
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value)}))
        Thread.sleep(350)
    }
    protected fun datePicker(label:String) {
        click(label);Thread.sleep(300)
        val ok=roots().flatMap(::nodes).first {it.text?.toString() in listOf("OK","确定")}.text.toString()
        click(ok,scroll=false)
    }
    protected fun time(value:String="14:00—16:00",flexible:Boolean=false) {
        click("选择出行时间",scroll=true)
        if(flexible)click("日期待定")
        datePicker(if(flexible)"最早日期" else "出发日期")
        if(flexible)datePicker("最晚日期")
        fill("时间范围",value);click("确定本趟时间",scroll=false)
    }
    protected fun sendQuote(value:String) {fill("本次总价（元）",value);tickAll();click("发送报价与意愿",scroll=false)}
    protected fun openContact() {click("询问 / 联系");tickAll();click("确认开放并查看",scroll=false)}
    protected fun touch(text:String) {
        val bounds=android.graphics.Rect().also {find(text).getBoundsInScreen(it)}
        val now=android.os.SystemClock.uptimeMillis()
        val down=android.view.MotionEvent.obtain(now,now,android.view.MotionEvent.ACTION_DOWN,bounds.exactCenterX(),bounds.exactCenterY(),0)
        val up=android.view.MotionEvent.obtain(now,now+80,android.view.MotionEvent.ACTION_UP,bounds.exactCenterX(),bounds.exactCenterY(),0)
        try {check(automation.injectInputEvent(down,true));check(automation.injectInputEvent(up,true))}finally {down.recycle();up.recycle()}
        Thread.sleep(500)
    }
}
