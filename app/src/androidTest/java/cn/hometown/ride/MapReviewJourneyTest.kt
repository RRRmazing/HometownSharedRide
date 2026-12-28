package cn.hometown.ride

import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.InputDevice
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapReviewJourneyTest : MapUiHarness() {
    @Test fun driverDateAndMessageSwipeUndo() {
        startApp();logout();login("13800000001");click("先看车主计划");find("不限")
        click("不限");Thread.sleep(300)
        val ok=roots().flatMap(::nodes).first {it.text?.toString() in listOf("OK","确定")}.text.toString()
        click(ok,scroll=false);find("×");click("×",scroll=false);find("不限")
        nav("消息");val auth=apiToken("13800000001");val first=JSONArray(request("notices",auth)).getJSONObject(0);val text=first.getString("text");val id=first.getInt("id")
        val bounds=Rect().also {find(text,scroll=true).getBoundsInScreen(it)}
        val start=bounds.right-10f;val end=bounds.left+10f;val down=SystemClock.uptimeMillis()
        fun emit(action:Int,x:Float) {val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,bounds.exactCenterY(),0);event.source=InputDevice.SOURCE_TOUCHSCREEN;try {check(automation.injectInputEvent(event,true))}finally {event.recycle()}}
        emit(MotionEvent.ACTION_DOWN,start);repeat(12){SystemClock.sleep(16);emit(MotionEvent.ACTION_MOVE,start+(end-start)*(it+1)/12)};emit(MotionEvent.ACTION_UP,end);Thread.sleep(300)
        click("删除",scroll=false);find("消息已删除")
        val hidden=JSONArray(request("notices",auth));check((0 until hidden.length()).none {hidden.getJSONObject(it).getInt("id")==id})
        click("撤销",scroll=false);find("消息已恢复")
        val restored=JSONArray(request("notices",auth));check((0 until restored.length()).any {restored.getJSONObject(it).getInt("id")==id})
        screenshot("30-date-and-message-regression")
        status("Optional driver date clear and actual swipe-delete/undo regression passed")
    }
}
