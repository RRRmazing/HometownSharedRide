package cn.hometown.ride

import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.MotionEvent
import android.view.InputDevice
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

@org.junit.Ignore("Historical 1.2 UI; replaced by MapReviewJourneyTest for the current navigation")
@RunWith(AndroidJUnit4::class)
class ReviewJourneyTest : NativeUiHarness() {
    private fun accountToken():String=JSONObject(request("auth/login",body=JSONObject().put("phone","13800000001").put("password","Hometown123!"))).getString("token")
    private fun swipeCard(text:String) {
        val bounds=Rect().also {find(text,scroll=true).getBoundsInScreen(it)}
        val start=bounds.right-10f
        val end=bounds.left+10f
        val down=SystemClock.uptimeMillis()
        fun emit(action:Int,x:Float) {
            val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,bounds.exactCenterY(),0)
            e.source=InputDevice.SOURCE_TOUCHSCREEN
            try { check(automation.injectInputEvent(e,true)) } finally {e.recycle()}
        }
        emit(MotionEvent.ACTION_DOWN,start)
        for(i in 1..8){Thread.sleep(25);emit(MotionEvent.ACTION_MOVE,start+(end-start)*i/8)}
        emit(MotionEvent.ACTION_UP,end);Thread.sleep(300)
    }
    @Test fun clearDateReuseAndDeleteMessage() {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("am start -W --activity-single-top -n $packageName/cn.hometown.ride.MainActivity")).use{it.readBytes()}
        if(roots().flatMap(::nodes).none {it.text?.toString()=="欢迎回来"})logout()
        login("13800000001")
        fill("上车地点", "村口小桥 (23.75,114.69)")
        fill("下车地点", "学校东门 (23.04,113.40)")
        click("查看候选行程"); find("候选行程")
        click("筛选")
        check(roots().flatMap(::nodes).none { it.text?.toString() in listOf("出发区域", "到达区域") })
        click("下午 14:00—16:00"); click("申请同行")
        find("村口小桥 (23.75,114.69)"); find("学校东门 (23.04,113.40)")
        click("关闭",scroll=false); back(); back()
        click("发布乘车需求"); find("村口小桥 (23.75,114.69)"); find("学校东门 (23.04,113.40)")
        back()
        click("按车主找车");find("不限")
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="全部日期"})
        click("不限")
        Thread.sleep(400)
        val confirm=roots().flatMap(::nodes).first {it.text?.toString() in listOf("OK","确定")}.text.toString()
        click(confirm,scroll=false);find("×");screenshot("40-driver-date-selected")
        click("×",scroll=false);find("不限")
        nav("我的");click("历史行程");find("一键返程")
        click("一键返程");find("返程需求");find("学校南门");find("镇中心广场东门")
        fill("出发时间范围","09:00—10:00")
        click("下一步");click("核对并发布");find("核对 1 次出行");click("确认发布",scroll=false)
        find("可邀请的行程");screenshot("41-reuse-matches")
        click("邀请车主接我");find("已邀请车主",partial=true)
        seats(1 to 2,2 to 0)
        nav("消息")
        val token=accountToken()
        val before=JSONArray(request("notices",token))
        val first=before.getJSONObject(0)
        val id=first.getInt("id");val text=first.getString("text")
        swipeCard(text);click("删除",scroll=false);find("消息已删除")
        val hidden=JSONArray(request("notices",token))
        check((0 until hidden.length()).none {hidden.getJSONObject(it).getInt("id")==id})
        click("撤销",scroll=false)
        find("消息已恢复")
        val restored=JSONArray(request("notices",token))
        check((0 until restored.length()).any {restored.getJSONObject(it).getInt("id")==id})
        screenshot("42-message-restored")
        status("Date clear, history return/reuse, post-publish invitation, swipe delete and undo passed")
    }
}
