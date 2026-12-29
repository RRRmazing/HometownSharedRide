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
import com.amap.api.maps.TextureMapView
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.LatLngBounds
import java.util.Locale
import cn.hometown.ride.data.savedValue

@Composable fun MapPicker(state: RideState, vm: RideViewModel, initialPlace: String, onSelect: (String) -> Unit, close: () -> Unit) {
    val consent by vm.mapConsent.collectAsState()
    var choice by remember { mutableStateOf(cn.hometown.ride.data.savedPlace(initialPlace)) }
    var focus by remember { mutableStateOf(parseMapPoint(initialPlace)) }
    var revision by remember { mutableIntStateOf(0) }
    var pin by remember { mutableStateOf<LatLng?>(null) }
    var nearby by remember { mutableStateOf(emptyList<cn.hometown.ride.data.Place>()) }
    var moving by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(initialPlace) {
        val initial=cn.hometown.ride.data.savedPlace(initialPlace)
        if(initial!=null && consent) {
            try {nearby=vm.resolvePlace(initial.latitude,initial.longitude).nearby}
            catch(e:kotlinx.coroutines.CancellationException) {throw e}
            catch(_:Exception) { /* Keep the explicit selected name when nearby lookup fails. */ }
        }
    }
    LaunchedEffect(pin) {
        val point=pin ?: return@LaunchedEffect
        choice=null;resolving=true;error=""
        kotlinx.coroutines.delay(450)
        try {
            val resolved=vm.resolvePlace(point.latitude,point.longitude)
            choice=resolved.point;nearby=resolved.nearby
        } catch(e:kotlinx.coroutines.CancellationException) {throw e}
        catch(_:Exception) {error="此处地址暂未识别，可重试或手动填写名称"}
        finally {resolving=false}
    }
    androidx.activity.compose.BackHandler(onBack=close)
    Surface(Modifier.fillMaxSize(),color=cn.hometown.ride.ui.Canvas) {
        Column(Modifier.fillMaxSize()) {
            PageBar("确认上下车位置",close) {TextButton(onClick={searching=true}) {Text("搜索")}}
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if(consent && BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) {
                    NativeMap(Modifier.fillMaxSize(),focus,revision,onUserPoint={point,inMotion->moving=inMotion;if(!inMotion) {choice=null;resolving=true;pin=point}}) {_,_->}
                    CenterPin(Modifier.align(Alignment.Center).offset(y=(-22).dp).size(32.dp,44.dp))
                    Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(RideShape.bubble),shadowElevation=3.dp,
                        modifier=Modifier.align(Alignment.Center).offset(y=(-84).dp).padding(horizontal=36.dp)) {
                        Text(if(moving)"移动地图选择位置"else if(resolving)"正在查找地点…"else choice?.title ?: "移动地图选择位置",Modifier.padding(horizontal=18.dp,vertical=12.dp),maxLines=2)
                    }
                } else Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text("开启地图后可拖动选点")
                    TextButton(onClick=vm::acceptMapPrivacy) {Text("同意使用高德地图服务")}
                    Text("地图服务会联网处理设备与位置信息",style=MaterialTheme.typography.bodySmall,color=TextSecondary)
                }
            }
            Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(topStart=RideShape.sheet,topEnd=RideShape.sheet),shadowElevation=5.dp) {
                Column(Modifier.fillMaxWidth().heightIn(max=310.dp).padding(horizontal=24.dp,vertical=16.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("确认地点",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                        TextButton(onClick={naming=true}) {Text("补充名称")}
                    }
                    if(error.isNotBlank())Text(error,color=TextSecondary,style=MaterialTheme.typography.bodySmall)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f,false)) {
                        choice?.let { p -> item {PlaceResultRow(p,selected=true,onClick={})} }
                        items(nearby.size) { i -> val p=nearby[i];PlaceResultRow(p,onClick={pin=null;choice=p;focus=LatLng(p.latitude,p.longitude);revision++;error=""}) }
                    }
                    ActionButton(onClick={choice?.let {vm.rememberPlace(it);onSelect(it.savedValue())}},enabled=choice!=null && !moving && !resolving,
                        modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) {Text("使用此位置")}
                }
            }
        }
    }
    if(searching)LocationPickerPage(state,vm,initialPlace,allowMap=false,selected={p->pin=null;choice=p;focus=LatLng(p.latitude,p.longitude);revision++;error="";searching=false},manual={value->
        searching=false;onSelect(value)
    },close={searching=false})
    if(naming) {
        var name by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(choice?.title.orEmpty())}
        AlertDialog(onDismissRequest={naming=false},title={Text("地点名称")},text={Field("地点名称或接人说明",name,{name=it.take(120)})},
            confirmButton={TextButton(onClick={val point=choice;val coordinate=pin ?: focus
                if(point!=null)choice=point.copy(title=name.trim()) else if(coordinate!=null)choice=cn.hometown.ride.data.Place(name.trim(),"",coordinate.latitude,coordinate.longitude)
                error="";naming=false
            },enabled=name.isNotBlank() && (choice!=null || pin!=null || focus!=null)) {Text("确定名称")}},dismissButton={TextButton(onClick={naming=false}) {Text("取消")}})
    }
}

/** Owned by the signed-in navigation, so tab switches don't restart the map engine. */
class HomeMapHolder {
    internal var view:TextureMapView?=null
    internal fun destroy() {view?.onDestroy();view=null}
}

@Composable internal fun NativeMap(modifier: Modifier, focus: LatLng?, focusRevision: Int, preview: Boolean = false,
    destination: LatLng? = null, onUserPoint: ((LatLng, Boolean) -> Unit)? = null,
    onTouch: (() -> Unit)? = null, retained:HomeMapHolder?=null, onPoint: (LatLng, Boolean) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val map = remember(retained) {
        MapsInitializer.updatePrivacyShow(context.applicationContext, true, true)
        MapsInitializer.updatePrivacyAgree(context.applicationContext, true)
        // TextureView follows Compose clipping and page visibility; SurfaceView can
        // leave its separately composed surface visible during navigation.
        retained?.view ?: TextureMapView(context).apply {
            onCreate(null)
            map.uiSettings.isZoomControlsEnabled = false
            map.uiSettings.isRotateGesturesEnabled = false
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(focus ?: LatLng(34.3, 108.9), if (focus == null) 4f else 17f))
        }.also {retained?.view=it}
    }
    val callback by rememberUpdatedState(onPoint)
    val userCallback by rememberUpdatedState(onUserPoint)
    val touchCallback by rememberUpdatedState(onTouch)
    var gesture by remember { mutableStateOf(false) }
    var lastUserTouch by remember { mutableLongStateOf(0L) }
    var previewMarker by remember {mutableStateOf<com.amap.api.maps.model.Marker?>(null)}
    var destinationMarker by remember {mutableStateOf<com.amap.api.maps.model.Marker?>(null)}
    DisposableEffect(map, lifecycle) {
        map.map.setOnMapLoadedListener { callback(map.map.cameraPosition.target, false) }
        map.map.setOnMapTouchListener { event ->
            lastUserTouch=android.os.SystemClock.elapsedRealtime()
            if(event.actionMasked == android.view.MotionEvent.ACTION_DOWN) { gesture=true; touchCallback?.invoke() }
            if(event.actionMasked == android.view.MotionEvent.ACTION_MOVE)gesture=true
        }
        map.map.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
            override fun onCameraChange(position: CameraPosition) {
                callback(position.target, true)
                if(gesture || (lastUserTouch>0 && android.os.SystemClock.elapsedRealtime()-lastUserTouch<1800))userCallback?.invoke(position.target,true)
            }
            override fun onCameraChangeFinish(position: CameraPosition) {
                callback(position.target, false)
                if(gesture || (lastUserTouch>0 && android.os.SystemClock.elapsedRealtime()-lastUserTouch<1800))userCallback?.invoke(position.target,false)
                gesture=false
            }
        })
        map.map.setOnMapClickListener { point ->
            map.map.moveCamera(CameraUpdateFactory.newLatLng(point))
            callback(point, false)
            userCallback?.invoke(point,false)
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
            map.map.setOnMapTouchListener(null)
            previewMarker?.remove();destinationMarker?.remove()
            map.onPause()
            if(retained==null)map.onDestroy()
        }
    }
    LaunchedEffect(focus, focusRevision, destination) {
        gesture=false
        lastUserTouch=0L
        if(preview) {
            previewMarker?.remove()
            previewMarker=focus?.let {map.map.addMarker(MarkerOptions().position(it).title("上车点"))}
            destinationMarker?.remove()
            destinationMarker=destination?.let {map.map.addMarker(MarkerOptions().position(it).title("下车点").icon(com.amap.api.maps.model.BitmapDescriptorFactory.defaultMarker(com.amap.api.maps.model.BitmapDescriptorFactory.HUE_GREEN)))}
        }
        focus?.let {
            if(destination!=null)map.post {runCatching {map.map.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().include(it).include(destination).build(),80))}}
            else map.map.moveCamera(CameraUpdateFactory.newLatLngZoom(it, 17f))
            callback(it, false)
        }
    }
    AndroidView(factory = {
        (map.parent as? android.view.ViewGroup)?.removeView(map)
        map
    }, modifier = modifier)
}

/** The bottom tip is aligned exactly to the map viewport center. */
@Composable internal fun CenterPin(modifier: Modifier) {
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
