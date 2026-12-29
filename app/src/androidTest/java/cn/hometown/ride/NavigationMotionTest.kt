package cn.hometown.ride

import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Test
import java.util.Collections

/** Read-only on the currently signed-in phone; no login or business API mutations. */
class NavigationMotionTest:MapUiHarness() {
    @Test fun repeatedBottomTabsAndMessageSwipe() {
        startApp();find("找车")
        val durations=Collections.synchronizedList(mutableListOf<Long>())
        var window:Window?=null
        instrumentation.runOnMainSync {window=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).first().window}
        val thread=HandlerThread("ride-frame-metrics").apply {start()}
        val listener=Window.OnFrameMetricsAvailableListener {_,metrics,_->durations.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION))}
        instrumentation.runOnMainSync {window!!.addOnFrameMetricsAvailableListener(listener,Handler(thread.looper))}
        fun select(label:String) {
            val node=roots().flatMap(::nodes).first {it.contentDescription?.toString()=="导航：$label"}
            var action=node
            while(!action.isClickable && action.parent!=null)action=action.parent
            check(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        }
        val times=mutableListOf<Long>()
        val mapInstances=mutableSetOf<Int>()
        try {
            repeat(3) {
                listOf("行程" to "我的出行","消息" to "全部已读","我的" to "账号","找车" to "顺风车").forEach {(label,ready)->
                    val at=android.os.SystemClock.elapsedRealtime();select(label);find(ready)
                    times.add(android.os.SystemClock.elapsedRealtime()-at)
                    if(label=="找车") {
                        val all=roots().flatMap(::nodes)
                        check(all.none {it.className?.toString()=="android.view.SurfaceView"}) {"Map must not use a separately composed SurfaceView"}
                        instrumentation.runOnMainSync {
                            fun visit(view:android.view.View) {
                                if(view is com.amap.api.maps.TextureMapView)mapInstances.add(System.identityHashCode(view))
                                if(view is android.view.ViewGroup)(0 until view.childCount).forEach {visit(view.getChildAt(it))}
                            }
                            visit(window!!.decorView)
                        }
                    }
                    Thread.sleep(160)
                }
            }
            select("消息");find("出行动态")
            val title=find("出行动态")
            val rect=Rect().also {title.getBoundsInScreen(it)}
            shell("input touchscreen swipe 1100 ${rect.centerY()+90} 650 ${rect.centerY()+90} 500")
            find("删除");screenshot("motion-message-delete-revealed")
            shell("input touchscreen swipe 650 ${rect.centerY()+90} 1150 ${rect.centerY()+90} 500")
            select("找车");find("顺风车");screenshot("motion-home-texture")
        } finally {
            instrumentation.runOnMainSync {window!!.removeOnFrameMetricsAvailableListener(listener)}
            thread.quitSafely()
        }
        val frames=synchronized(durations) {durations.map {it/1_000_000.0}.sorted()}
        check(mapInstances.size==1) {"Returning home recreated the map engine: ${mapInstances.size} instances"}
        status("12 bottom-tab switches: median=${times.sorted()[times.size/2]}ms, max=${times.max()}ms; rendered frames=${frames.size}, p95=${frames.getOrElse((frames.size*.95).toInt()) {0.0}}ms. Message swipe revealed and closed without deleting data.")
    }
}
