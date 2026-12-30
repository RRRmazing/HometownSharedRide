package cn.hometown.ride

import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cn.hometown.ride.ui.NativeMap
import cn.hometown.ride.ui.RideTheme
import cn.hometown.ride.ui.HomeMapHolder
import com.amap.api.maps.TextureMapView
import com.amap.api.maps.model.LatLng
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** A separate test Activity; never reads or writes the user's account or draft. */
class NativeRoutePreviewTest:MapUiHarness() {
    @get:Rule val compose=createComposeRule()
    @Test fun armEndpointsRemainVisibleAfterViewportResize() {
        assumeTrue(Build.SUPPORTED_ABIS.first().startsWith("arm"))
        val height=mutableStateOf(420.dp)
        val routeVisible=mutableStateOf(true)
        val start=LatLng(23.75,114.69)
        val end=LatLng(23.04,113.40)
        // The instrumentation process owns the SDK engine; Activity teardown only pauses it.
        val holder=HomeMapHolder()
        compose.setContent {RideTheme {
            NativeMap(Modifier.size(340.dp,height.value),if(routeVisible.value)start else null,if(routeVisible.value)1 else 2,preview=routeVisible.value,destination=if(routeVisible.value)end else null,
                originLabel="起点广场",destinationLabel="终点学校",retained=holder) {_,_->}
        }}
        fun mapView():TextureMapView? {
            fun visit(view:View):TextureMapView? {
                if(view is TextureMapView)return view
                if(view is ViewGroup)(0 until view.childCount).forEach {visit(view.getChildAt(it))?.let {map ->return map}}
                return null
            }
            return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .firstNotNullOfOrNull {visit(it.window.decorView)}
        }
        fun verify() {
            compose.waitUntil(45000) {
                var visible=false
                instrumentation.runOnMainSync {
                    val view=mapView()
                    if(view!=null) {
                        val markers=view.map.mapScreenMarkers.orEmpty()
                        visible=markers.size==2 && listOf(start,end).all {
                            val p=view.map.projection.toScreenLocation(it)
                            p.x in 1 until view.width && p.y in 1 until view.height
                        }
                    }
                }
                visible
            }
        }
        fun capture(name:String) {
            val finished=java.util.concurrent.CountDownLatch(1)
            var result=-1
            var bitmap:android.graphics.Bitmap?=null
            instrumentation.runOnMainSync {
                val view=checkNotNull(mapView())
                val activity=ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).first {it.window.decorView.rootView==view.rootView}
                val position=IntArray(2);view.getLocationInWindow(position)
                val image=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
                bitmap=image
                android.view.PixelCopy.request(activity.window,android.graphics.Rect(position[0],position[1],position[0]+view.width,position[1]+view.height),image,{code ->result=code;finished.countDown()},android.os.Handler(android.os.Looper.getMainLooper()))
            }
            check(finished.await(10,java.util.concurrent.TimeUnit.SECONDS) && result==android.view.PixelCopy.SUCCESS)
            java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"$name.png").outputStream().use {
                checkNotNull(bitmap).compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            bitmap?.recycle()
        }
        verify();Thread.sleep(1500);capture("refinement-arm-route-preview")
        compose.runOnIdle {height.value=240.dp}
        compose.waitForIdle()
        verify();capture("refinement-arm-route-resized")
        compose.runOnIdle {routeVisible.value=false}
        compose.waitUntil(15000) {
            var cleared=false
            instrumentation.runOnMainSync {
                mapView()?.let {cleared=it.map.mapScreenMarkers.orEmpty().isEmpty() && kotlin.math.abs(it.map.cameraPosition.zoom-4f)<.1f}
            }
            cleared
        }
        capture("refinement-arm-route-cleared")
        status("ARM native endpoints remain visible after resize; clearing removes markers and restores default zoom; no account or draft changed")
    }
}
