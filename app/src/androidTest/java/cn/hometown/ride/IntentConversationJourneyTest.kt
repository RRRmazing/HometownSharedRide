package cn.hometown.ride
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject
import org.json.JSONArray
import org.junit.Test
class IntentConversationJourneyTest:MapUiHarness() {
    private fun describedAction(contains:String,action:String) {
        find(contains,partial=true,scroll=true)
        repeat(10) {
            val target=roots().flatMap(::nodes).firstOrNull {it.isVisibleToUser && it.contentDescription?.toString()?.let {label->label.contains(contains) && label.contains(action)}==true}
            if(target!=null) {
                var n:AccessibilityNodeInfo=target
                while(!n.isClickable && n.parent!=null)n=n.parent
                check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(500);return
            }
            roots().flatMap(::nodes).lastOrNull {it.isScrollable && !it.isEditable}?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            Thread.sleep(250)
        }
        error("Missing target action")
    }
    private fun quoteCard() = describedAction("语音专项起点","报价")
    private fun inviteForOrigin() = describedAction("语音专项起点","邀请车主")
    private fun record() {click("录一条语音",scroll=true);Thread.sleep(1300);click("完成录音",partial=true,scroll=true);Thread.sleep(400)}
    private fun sendChatVoice() {
        val bounds=android.graphics.Rect().also {find("按住 说话").getBoundsInScreen(it)}
        val start=android.os.SystemClock.uptimeMillis()
        val down=android.view.MotionEvent.obtain(start,start,android.view.MotionEvent.ACTION_DOWN,bounds.exactCenterX(),bounds.exactCenterY(),0)
        val up=android.view.MotionEvent.obtain(start,start+1300,android.view.MotionEvent.ACTION_UP,bounds.exactCenterX(),bounds.exactCenterY(),0)
        try {check(automation.injectInputEvent(down,true));Thread.sleep(1300);check(automation.injectInputEvent(up,true))} finally {down.recycle();up.recycle()}
        Thread.sleep(1000)
    }
    @Test fun quoteNotesMultipleVoiceConversationAndInvitationFilter() {
        check(shell("getprop ro.kernel.qemu")=="1")
        val passengerToken=apiToken("13800000001")
        val driverToken=apiToken("13800000003")
        val date=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(1).toString()
        val d=JSONObject().put("date",date).put("time_window","14:00—16:00").put("origin","语音专项起点").put("destination","语音专项终点").put("pickup","语音专项起点").put("dropoff","语音专项终点").put("people",1)
        val oid=JSONArray(request("demands",passengerToken,JSONObject().put("items",JSONArray().put(d)))).getJSONObject(0).getInt("id")
        request("drivers/3/inquiries",passengerToken,JSONObject().put("occurrence_id",oid).put("share_contact",true))
        shell("pm grant $packageName android.permission.RECORD_AUDIO")
        startApp();login("13800000003",true)
        nav("找乘客");quoteCard();find("发送搭载意向")
        fill("本次总价（元）","139")
        fill("备注（选填，最多80字）","备注".repeat(41));find("80/80",scroll=true)
        record();record();find("语音备注 · 2/5",scroll=true)
        click("语音 1",partial=true,scroll=true);find("停止播放",scroll=true);click("停止播放",scroll=false)
        tickAll();screenshot("intent-compose-two-voice")
        click("发送报价与搭载意向",scroll=true)
        Thread.sleep(1500)
        val quoteRows=JSONArray(request("interests",driverToken))
        val interest=(0 until quoteRows.length()).map {quoteRows.getJSONObject(it)}.single {it.getInt("occurrence_id")==oid}
        check(interest.getString("note").length==80 && interest.getJSONArray("voices").length()==2 && interest.getInt("total_price_cents")==13900)
        val conversations=JSONArray(request("conversations",passengerToken))
        val cid=(0 until conversations.length()).map {conversations.getJSONObject(it)}.single {it.getInt("occurrence_id")==oid}.getInt("id")
        check(JSONArray(request("conversations/$cid/messages",passengerToken)).length()==3)
        nav("对话");check(roots().flatMap(::nodes).mapNotNull {it.contentDescription?.toString()}.filter {it.startsWith("导航：")}.toSet()==setOf("导航：找乘客","导航：行程","导航：对话","导航：我的"));click("小谢",scroll=true)
        find("发送消息");fill("发送消息","我会提前电话联系。");click("发送",scroll=false)
        find("我会提前电话联系。",scroll=true)
        val voice=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="切换到语音模式"}
        check(voice.performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(300)
        sendChatVoice();sendChatVoice()
        check(JSONArray(request("conversations/$cid/messages",passengerToken)).length()==6)
        screenshot("driver-conversation-multiple-voice")
        logout();login("13800000001")
        nav("行程");find("有效订单");find("车主意向");check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="我的意向"})
        click("车主意向",scroll=false);find("¥139");click("盛开的花",scroll=true)
        find("车主搭载意向");find("¥139");find("车主备注",scroll=true)
        find("语音 1",partial=true,scroll=true);find("语音 2",partial=true,scroll=true)
        click("语音 1",partial=true,scroll=true);find("停止播放",scroll=true);click("停止播放",scroll=false)
        screenshot("passenger-intent-detail")
        click("点击进入APP内对话",scroll=true);find("我会提前电话联系。",scroll=true)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="播放失败，点击重试"})
        nav("对话");check(roots().flatMap(::nodes).none {it.text?.toString() in listOf("出行助手","系统通知")})
        nav("行程");click("我的需求",scroll=false)
        inviteForOrigin()
        find("仅查看已邀请");find("已发送邀请",scroll=true)
        val checks=roots().flatMap(::nodes).filter {it.isVisibleToUser && it.isCheckable}
        check(checks.first().performAction(AccessibilityNodeInfo.ACTION_CLICK));Thread.sleep(400)
        check(roots().flatMap(::nodes).none {it.isVisibleToUser && it.text?.toString()=="刘建国"})
        screenshot("invited-driver-filter")
        status("Isolated native UI passed: quote required; text truncated at80; two intent recordings; initial notes and voices in conversation; driver sent text and multiple voice; passenger intent detail; four navigation tabs; assistant notices retained; invited marker/filter.")
    }
}
