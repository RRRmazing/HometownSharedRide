package cn.hometown.ride
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.data.RideRepository
import cn.hometown.ride.ui.RideViewModel
import kotlinx.coroutines.runBlocking
open class PhysicalConversationNetwork:MapUiHarness() {
 private val originalProxy=java.net.ProxySelector.getDefault()
 @org.junit.Before fun useTemporaryUsbNetwork() {
  check(shell("getprop ro.kernel.qemu")!="1")
  if(arguments.getString("directNetwork")=="true")return
  java.net.ProxySelector.setDefault(object:java.net.ProxySelector() {
   override fun select(uri:java.net.URI):List<java.net.Proxy> = if(uri.host=="hometown-shared-ride-api.onrender.com")listOf(java.net.Proxy(java.net.Proxy.Type.HTTP,java.net.InetSocketAddress("127.0.0.1",18092))) else originalProxy.select(uri)
   override fun connectFailed(uri:java.net.URI,address:java.net.SocketAddress,error:java.io.IOException) {}
  })
 }
 @org.junit.After fun restoreOriginalTransport() {
  java.net.ProxySelector.setDefault(originalProxy)
  var repo:RideRepository?=null
  instrumentation.runOnMainSync {
   val activity=(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)+ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.STARTED)).filterIsInstance<MainActivity>().firstOrNull()
   if(activity!=null) {
    val model=ViewModelProvider(activity)[RideViewModel::class.java]
    val field=RideViewModel::class.java.getDeclaredField("repository");field.isAccessible=true
    repo=field.get(model) as RideRepository
   }
  }
  runBlocking {repo?.initialize()}
 }
 protected fun awaitMainRoot() {
  val end=android.os.SystemClock.elapsedRealtime()+130000
  while(android.os.SystemClock.elapsedRealtime()<end) {
   val all=roots().flatMap(::nodes)
   if(all.any {it.contentDescription?.toString()?.startsWith("导航：")==true})return
   var arrow=all.firstOrNull {it.contentDescription?.toString() in listOf("返回","返回上一页")}
   if(arrow!=null) {
    var button:android.view.accessibility.AccessibilityNodeInfo=requireNotNull(arrow)
    while(!button.isClickable && button.parent!=null)button=button.parent
    button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
   }
   Thread.sleep(300)
  }
  error("Original account did not reach navigation")
 }
}
