package cn.hometown.ride.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.hometown.ride.BuildConfig
import com.tencent.tencentmap.mapsdk.maps.CameraUpdateFactory
import com.tencent.tencentmap.mapsdk.maps.MapView
import com.tencent.tencentmap.mapsdk.maps.TencentMapInitializer
import com.tencent.tencentmap.mapsdk.maps.TencentMapOptions
import com.tencent.tencentmap.mapsdk.maps.model.LatLng
import com.tencent.tencentmap.mapsdk.maps.model.MarkerOptions

@Composable fun MapPicker(onSelect: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var consent by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LatLng?>(null) }
    var label by remember { mutableStateOf("") }
    TaskPage(onDismissRequest = close, title = { Text("地图选点") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (BuildConfig.TENCENT_MAP_KEY.isBlank()) {
                Text("地图服务尚未配置。可以返回手动填写地址；配置安卓地图 Key 后即可在此地图选点。")
            } else if (!consent) {
                Text("打开地图将联网向腾讯位置服务请求地图资源，服务可能处理网络及设备信息。本页不请求你的实时定位。")
                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lbs.qq.com/userAgreements/agreements/privacy"))) }) { Text("查看腾讯位置服务隐私政策") }
                ActionButton(onClick = { consent = true }) { Text("同意并打开地图") }
            } else {
                NativeMap(Modifier.fillMaxWidth().height(300.dp)) { selected = it }
                Text(selected?.let { "已选：%.5f, %.5f".format(it.latitude, it.longitude) } ?: "点击地图选择上车或下车位置", color = TextSecondary)
                Field("补充地点名称或接人说明", label, { label = it })
            }
        }
    }, confirmButton = { if (selected != null) TextButton(onClick = { selected?.let { onSelect("${label.ifBlank { "地图位置" }} (${it.latitude},${it.longitude})") } }) { Text("使用此位置") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}

@Composable private fun NativeMap(modifier: Modifier, onClick: (LatLng) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val map = remember {
        TencentMapInitializer.setAgreePrivacy(true)
        MapView(context, TencentMapOptions().setMapKey(BuildConfig.TENCENT_MAP_KEY).setForceHttps(true)).apply {
            this.map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(23.744, 114.700), 10f))
        }
    }
    val callback by rememberUpdatedState(onClick)
    DisposableEffect(map, lifecycle) {
        map.map.setOnMapClickListener { point ->
            map.map.clearAllOverlays()
            map.map.addMarker(MarkerOptions(point).title("接送位置"))
            callback(point)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> map.onStart()
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                Lifecycle.Event.ON_STOP -> map.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) map.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) map.onResume()
        onDispose { lifecycle.removeObserver(observer); map.onPause(); map.onStop(); map.onDestroy() }
    }
    AndroidView(factory = { map }, modifier = modifier)
}
