package cn.hometown.ride.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.MarkerOptions
import java.util.Locale

@Composable fun MapPicker(state: RideState, vm: RideViewModel, initialPlace: String, onSelect: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val consent by vm.mapConsent.collectAsState()
    var selected by remember { mutableStateOf<LatLng?>(null) }
    var label by remember { mutableStateOf(initialPlace.substringBeforeLast(" (", initialPlace)) }
    var searching by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf(parseMapPoint(initialPlace)) }
    var focusRevision by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf(false) }
    TaskPage(onDismissRequest = close, title = { Text("地图选点") }, text = {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (BuildConfig.AMAP_ANDROID_KEY.isBlank()) {
                Text("地图服务尚未配置。可以返回手动填写地址；配置安卓地图 Key 后即可在此地图选点。")
            } else if (!consent) {
                Text("打开地图将联网向高德地图请求地图资源，服务可能处理网络及设备信息。本页不请求你的实时定位。")
                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lbs.amap.com/pages/privacy/"))) }) { Text("查看高德地图开放平台隐私权政策") }
                ActionButton(onClick = vm::acceptMapPrivacy) { Text("同意并打开地图") }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { searching = true }, modifier = Modifier.fillMaxWidth()) { Text("搜索地点 / 村镇名称") }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        NativeMap(Modifier.fillMaxSize(), focus, focusRevision) { point, inMotion -> selected = point; moving = inMotion }
                        CenterPin(Modifier.align(Alignment.Center).offset(y = (-22).dp).size(32.dp, 44.dp))
                    }
                    Text(if (moving) "正在移动，停稳后可确认" else selected?.let { "针尖位置：%.6f, %.6f".format(Locale.US, it.latitude, it.longitude) } ?: "正在载入地图", color = TextSecondary)
                    Text("位置不准时，可点地图或拖动微调", color = TextSecondary)
                    Field("地点名称或接人说明", label, { label = it.take(200) })
                }
            }
        }
    }, confirmButton = { if (consent) ActionButton(enabled = selected != null && !moving, onClick = { selected?.let { onSelect("${label.ifBlank { "地图位置" }} (%.6f,%.6f)".format(Locale.US, it.latitude, it.longitude)) } }) { Text("使用此位置") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
    if (searching) PlaceSearchDialog(state, vm, select = {}, onPlaceSelected = { place ->
        label = "${place.title} ${place.address}".trim().take(200)
        focus = LatLng(place.latitude, place.longitude)
        focusRevision++
        searching = false
    }, close = { searching = false })
}

@Composable internal fun NativeMap(modifier: Modifier, focus: LatLng?, focusRevision: Int, preview: Boolean = false, onPoint: (LatLng, Boolean) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val map = remember {
        MapsInitializer.updatePrivacyShow(context.applicationContext, true, true)
        MapsInitializer.updatePrivacyAgree(context.applicationContext, true)
        MapView(context).apply {
            onCreate(null)
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(focus ?: LatLng(23.744, 114.700), if (focus == null) 10f else 17f))
        }
    }
    val callback by rememberUpdatedState(onPoint)
    var previewMarker by remember {mutableStateOf<com.amap.api.maps.model.Marker?>(null)}
    DisposableEffect(map, lifecycle) {
        map.map.setOnMapLoadedListener { callback(map.map.cameraPosition.target, false) }
        map.map.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
            override fun onCameraChange(position: CameraPosition) {
                callback(position.target, true)
            }
            override fun onCameraChangeFinish(position: CameraPosition) {
                callback(position.target, false)
            }
        })
        map.map.setOnMapClickListener { point ->
            map.map.moveCamera(CameraUpdateFactory.newLatLng(point))
            callback(point, false)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) map.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            map.map.setOnMapClickListener(null)
            map.map.setOnCameraChangeListener(null)
            map.map.setOnMapLoadedListener(null)
            map.onPause(); map.onDestroy()
        }
    }
    LaunchedEffect(focus, focusRevision) {
        if(preview) {
            previewMarker?.remove()
            previewMarker=focus?.let {map.map.addMarker(MarkerOptions().position(it).title("上车点"))}
        }
        focus?.let {
            map.map.moveCamera(CameraUpdateFactory.newLatLngZoom(it, 17f))
            callback(it, false)
        }
    }
    AndroidView(factory = { map }, modifier = modifier)
}

/** The bottom tip is aligned exactly to the map viewport center. */
@Composable private fun CenterPin(modifier: Modifier) {
    val pinColor = Brand
    Canvas(modifier.semantics { contentDescription = "选点大头针，针尖为选定位置" }) {
        val path = Path().apply {
            moveTo(size.width / 2, size.height)
            cubicTo(0f, size.height * .57f, 0f, size.height * .48f, 0f, size.height * .35f)
            cubicTo(0f, -size.height * .12f, size.width, -size.height * .12f, size.width, size.height * .35f)
            cubicTo(size.width, size.height * .48f, size.width, size.height * .57f, size.width / 2, size.height)
            close()
        }
        drawPath(path, pinColor)
        drawCircle(Color.White, size.width * .17f, Offset(size.width / 2, size.height * .32f))
    }
}

internal fun parseMapPoint(value: String): LatLng? {
    val match = Regex("""\((-?\d+(?:\.\d+)?),\s*(-?\d+(?:\.\d+)?)\)\s*$""").find(value) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull() ?: return null
    val lng = match.groupValues[2].toDoubleOrNull() ?: return null
    return if (lat in -90.0..90.0 && lng in -180.0..180.0) LatLng(lat, lng) else null
}
