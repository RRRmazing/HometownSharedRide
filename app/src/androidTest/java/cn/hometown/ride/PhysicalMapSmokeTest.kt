package cn.hometown.ride

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Read-only map/selection smoke on the real installed user app. No reset. */
@RunWith(AndroidJUnit4::class)
class PhysicalMapSmokeTest : MapUiHarness() {
    @Test fun realArmMapAndPinDragWithoutPublishing() {
        assumeTrue(packageName=="cn.hometown.ride.devicecheck")
        startApp()
        val readyDeadline=System.currentTimeMillis()+120000
        while(System.currentTimeMillis()<readyDeadline && roots().flatMap(::nodes).none {
            it.contentDescription?.toString()=="登录身份" || it.contentDescription?.toString()?.contains("导航：")==true
        })Thread.sleep(500)
        val visible=roots().flatMap(::nodes)
        if(visible.any {it.contentDescription?.toString()=="登录身份"}) {
            val password=arguments.getString("cloudPassword") ?: error("Login needed; no password provided")
            configureBackend(backendUrl)
            fill("手机号","13800000001");fill("密码（至少 8 位）",password);click("登录")
            find("先看车主计划")
        }
        assumeTrue("Passenger login is needed for the map home", roots().flatMap(::nodes).none {it.text?.toString()=="找乘客"})
        nav("找车");find("先看车主计划")
        if(roots().flatMap(::nodes).any {it.text?.toString()=="启用地图"}) {
            click("启用地图");click("同意并显示地图",scroll=false)
        }
        Thread.sleep(5000);screenshot("40-physical-map-home")
        // The draft may contain a saved pickup; click the observed first route
        // row through its public accessible text, not fixed screen coordinates.
        val all=roots().flatMap(::nodes)
        val pickup=all.firstOrNull {it.isVisibleToUser && it.text?.toString()=="上车地点"}
        if(pickup!=null)click("上车地点") else {
            val swap=all.first {it.contentDescription?.toString()=="交换起终点"}
            val swapRect=Rect().also {swap.getBoundsInScreen(it)}
            val row=all.filter {it.isVisibleToUser && it.text?.isNotBlank()==true}.filter {
                val r=Rect().also {r->it.getBoundsInScreen(r)}
                r.top < swapRect.centerY() && r.bottom > swapRect.top-200 && r.right < swapRect.left
            }.lastOrNull() ?: error("Pickup row not found")
            click(row.text.toString())
        }
        click("地图选点");find("地图选点")
        Thread.sleep(4000)
        fun point()=roots().flatMap(::nodes).firstOrNull {it.text?.toString()?.startsWith("针尖位置：")==true}?.text?.toString()
        val before=point() ?: error("Map did not report a selected coordinate")
        val pin=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="选点大头针，针尖为选定位置"}
        val bounds=Rect().also {pin.getBoundsInScreen(it)}
        val start=bounds.exactCenterX()-100f;val end=bounds.exactCenterX()+100f;val y=bounds.bottom.toFloat()+40f
        val down=SystemClock.uptimeMillis()
        fun emit(action:Int,x:Float) {val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);event.source=InputDevice.SOURCE_TOUCHSCREEN;try {check(automation.injectInputEvent(event,true))}finally {event.recycle()}}
        emit(MotionEvent.ACTION_DOWN,start);repeat(15){SystemClock.sleep(20);emit(MotionEvent.ACTION_MOVE,start+(end-start)*(it+1)/15)};emit(MotionEvent.ACTION_UP,end)
        Thread.sleep(1500)
        val after=point();check(after!=null && after!=before) {"Dragging map did not change the selected coordinate"}
        screenshot("41-physical-pin-drag")
        click("返回",scroll=false);click("返回",scroll=false);find("先看车主计划")
        status("Real ARM device: native map loaded and drag changed coordinates; returned without selecting or publishing. Screenshots require map-tile visual inspection.")
    }
}
