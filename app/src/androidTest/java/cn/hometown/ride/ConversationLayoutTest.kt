package cn.hometown.ride
import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test
import java.io.File
class ConversationLayoutTest {
 @get:Rule val compose=createComposeRule()
 private fun vm()=RideViewModel(InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application)
 private val conversation=Conversation(id=1,other_name="盛开的花",date="2026-12-31",time_window="15:00—16:00",origin="镇中心广场东门",destination="天河客运站B口",people=1,total_price_cents=13900,last_text="可以顺路接你",unread=2)
 private fun capture(name:String) {
  val bitmap=compose.onRoot().captureToImage().asAndroidBitmap()
  File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"$name.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
 }
 @Test fun narrowLargeTextChatKeepsSendAndRecordingVisible() {
  val model=vm()
  compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {
   Box(Modifier.width(320.dp).height(640.dp)) {ChatPage(1,RideState(user=User(id=1),conversations=listOf(conversation),chatId=1,chatMessages=listOf(ChatMessage(id=1,sender_id=2,text="可以顺路接你"))),model,{},{})}
  }}}
  compose.onNodeWithText("发送消息").assertIsDisplayed()
  compose.onNodeWithText("发送").assertIsDisplayed()
  compose.onNodeWithContentDescription("切换到语音模式").performClick()
  compose.onNodeWithText("按住 说话").assertIsDisplayed()
  compose.onNodeWithContentDescription("更多功能").performClick()
  compose.onNodeWithText("相册").assertIsDisplayed()
  compose.onNodeWithText("拍摄").assertIsDisplayed()
  compose.onNodeWithText("位置").performClick()
  compose.onNodeWithText("发送位置").assertIsDisplayed()
  compose.onNodeWithText("共享实时位置").assertIsDisplayed()
  capture("chat-320-large")
 }
 @Test fun narrowLargeTextIntentDetailsScrollToAllActions() {
  val model=vm();val i=Interest(id=1,driver_name="盛开的花",date="2026-12-31",time_window="15:00—16:00",origin="镇中心广场东门",destination="天河客运站B口",people=1,total_price_cents=13900,note="备注".repeat(40),contact_phone="13800000003",voices=listOf(IntentVoice(1,2300),IntentVoice(2,2300)))
  compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {Box(Modifier.width(320.dp).height(640.dp)) {DriverIntentDetails(i,RideState(user=User(id=1)),model,{},{})}}}}
  compose.onNodeWithText("¥139").assertIsDisplayed()
  compose.onNodeWithText("语音 2 · 3秒").performScrollTo().assertIsDisplayed()
  compose.onNodeWithText("点击进入APP内对话").performScrollTo().assertIsDisplayed()
  capture("intent-details-320-large")
 }
 @Test fun narrowConversationListShowsHumanThreadsOnly() {
  val model=vm()
  compose.setContent {RideTheme {val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)) {Box(Modifier.width(320.dp).height(640.dp)) {ConversationListPage(RideState(user=User(id=1),conversations=listOf(conversation)),model,{},false)}}}}
  compose.onNodeWithText("出行助手").assertDoesNotExist()
  compose.onNodeWithText("系统通知").assertDoesNotExist()
  compose.onNodeWithText("盛开的花").assertIsDisplayed()
  capture("conversations-320-large")
 }
}
