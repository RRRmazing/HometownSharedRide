package cn.hometown.ride
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
class PhysicalChatSendVoiceTest:PhysicalConversationNetwork() {
 @Test fun sendTextUploadProvidedVoiceAndPlayReceivedVoice() {
  startApp();awaitMainRoot()
  val repo=RideRepository(instrumentation.targetContext)
  runBlocking {repo.initialize()}
  val owner=runBlocking {repo.decode<User>(repo.get("me"))};check(owner.id==1)
  val c=runBlocking {repo.decode<List<Conversation>>(repo.get("conversations"))}.single {it.other_name=="盛开的花"}
  nav("对话");click("盛开的花",scroll=true);find("发送消息")
  val text="收到语音了，我们出发前再联系。"
  val before=runBlocking {repo.decode<List<ChatMessage>>(repo.get("conversations/${c.id}/messages"))}.count {it.text==text}
  fill("发送消息",text);click("发送",scroll=false)
  val deadline=android.os.SystemClock.elapsedRealtime()+45000
  var sent=false
  while(android.os.SystemClock.elapsedRealtime()<deadline) {
   if(runBlocking {repo.decode<List<ChatMessage>>(repo.get("conversations/${c.id}/messages"))}.count {it.text==text}>before){sent=true;break}
   Thread.sleep(500)
  }
  check(sent) {"UI text send did not reach cloud"}
  status("Actual phone UI text reached the cloud")
  lateinit var vm:RideViewModel
  instrumentation.runOnMainSync {vm=ViewModelProvider(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single())[RideViewModel::class.java]}
  val file=File(instrumentation.targetContext.filesDir,"network-demo-voice.m4a");check(file.exists());check(file.length()==184535L) {"Provided voice fixture is incomplete; refusing upload"}
  val uploaded=AtomicBoolean(false)
  instrumentation.runOnMainSync {vm.sendChatVoice(c.id,IntentDraftVoice(path=file.absolutePath,durationMs=7211)) {uploaded.set(true)}}
  val end=android.os.SystemClock.elapsedRealtime()+45000
  while(!uploaded.get() && android.os.SystemClock.elapsedRealtime()<end)Thread.sleep(250)
  check(uploaded.get()) {"Phone voice upload did not complete"}
  val voices=runBlocking {repo.decode<List<ChatMessage>>(repo.get("conversations/${c.id}/messages"))}.filter {it.duration_ms==7211}
  check(voices.any {it.sender_id==owner.id} && voices.any {it.sender_id!=owner.id})
  val incoming=voices.first {it.sender_id!=owner.id}
  val complete=CountDownLatch(1);var error:String?=null;var player:MediaPlayer?=null
  try {
   instrumentation.runOnMainSync {
    player=MediaPlayer().apply {
     setVolume(0f,0f)
     setDataSource(instrumentation.targetContext,Uri.parse(repo.baseUrl+"conversations/${c.id}/messages/${incoming.id}/voice"),mapOf("Authorization" to "Bearer ${repo.token}"))
     setOnPreparedListener {it.start()}
     setOnCompletionListener {complete.countDown()}
     setOnErrorListener {_,what,extra->error="$what/$extra";complete.countDown();true}
     prepareAsync()
    }
   }
   check(complete.await(40,TimeUnit.SECONDS)) {"Voice playback timed out"};check(error==null) {"Voice playback failed: $error"}
  } finally {instrumentation.runOnMainSync {player?.release()}}
  screenshot("provided-voice-phone-send")
  status("Phone public UI text send, production voice upload and received M4A playback completed. Test player muted itself; system volume unchanged; no microphone used.")
 }
}
