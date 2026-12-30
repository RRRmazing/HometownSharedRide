package cn.hometown.ride.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.*
import com.amap.api.maps.model.LatLng
import kotlinx.coroutines.launch

@Composable fun ConfirmDemandDatePage(d:Demand,state:RideState,vm:RideViewModel,back:()->Unit) {
    var day by rememberSaveable(d.id) {mutableStateOf(maxOf(d.date,rideToday().toString()))}
    var window by rememberSaveable(d.id) {mutableStateOf(d.time_window)}
    Column(Modifier.fillMaxSize()) {
        PageBar("确定时间",back)
        Column(Modifier.padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            RouteLine(d.origin,d.destination)
            Text("${d.date} 至 ${d.date_end}",color=TextSecondary)
            DateField(day,{day=it},"确定出发日期")
            Field("出发时间 / 时段",window,{window=it.take(50)})
            Text("确定后会通知所有对这趟需求有意向的车主，请他们重新核对行程和报价。",color=TextSecondary)
            ActionButton(onClick={vm.confirmDemandDate(d.id,day,window,back)},enabled=!state.busy && day>=d.date && day<=d.date_end && window.isNotBlank(),modifier=Modifier.fillMaxWidth()) {Text("确定并通知车主")}
        }
    }
}

@Composable internal fun SharedChatMap(id:Int,state:RideState,vm:RideViewModel,close:()->Unit) {
    val context=LocalContext.current
    val consent by vm.mapConsent.collectAsState()
    val own=state.chatLocations.firstOrNull {it.user_id==state.user?.id}
    val other=state.chatLocations.firstOrNull {it.user_id!=state.user?.id}
    var local by remember {mutableStateOf(vm.recentDevicePlace())}
    var error by remember {mutableStateOf("")}
    var locating by remember {mutableStateOf(false)}
    var stop by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val joined=state.sharingChatId==id
    fun locate() {if(locating)return;locating=true;scope.launch {try {local=vm.locatePlace()}catch(e:Exception){error=e.message ?: "定位失败"}finally{locating=false}}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {grants->if(grants.values.any {it}){locate()}else error="未获得位置权限，无法加入共享"}
    fun requestLocation() {if(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)locate() else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))}
    LaunchedEffect(consent) {if(consent)requestLocation()}
    BackHandler {close()}
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.navigationBarsPadding()) {
            PageBar("共享实时位置",close,action={IconButton(onClick={stop=true},enabled=joined) {Icon(Icons.Outlined.PowerSettingsNew,"退出位置共享")}})
            Row(Modifier.fillMaxWidth().padding(horizontal=RideSpace.page,vertical=RideSpace.small),verticalAlignment=Alignment.CenterVertically) {
                Text(if(joined && other!=null)"你和对方在共享位置"else if(joined)"你正在共享位置"else if(other!=null)"对方正在共享位置"else"尚未加入共享",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                TextButton(onClick=close) {Text("回到对话")}
            }
            if(!consent)Column(Modifier.padding(RideSpace.page)) {Text("位置功能使用高德地图。加入后，你的实时位置仅向本次对话的对方提供；离开会话会结束共享。");TextButton(onClick=vm::acceptMapPrivacy) {Text("同意并使用地图")}}
            val point=own?.let {LatLng(it.latitude,it.longitude)} ?: local?.let {LatLng(it.latitude,it.longitude)}
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if(consent && BuildConfig.AMAP_ANDROID_KEY.isNotBlank())NativeMap(Modifier.fillMaxSize(),point ?: other?.let {LatLng(it.latitude,it.longitude)},0,true,
                    destination=if(point!=null)other?.let {LatLng(it.latitude,it.longitude)}else null,originLabel=if(point!=null)"我"else other?.name.orEmpty(),destinationLabel=other?.name.orEmpty(),connectPoints=false,personMarkers=true,onPoint={_,_->})
                else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {Text(if(!consent)"同意地图服务后可查看位置"else"地图尚未配置，暂不能展示地图",color=TextSecondary)}
                FilledTonalIconButton(onClick={requestLocation()},enabled=consent && !locating,modifier=Modifier.align(Alignment.BottomStart).padding(16.dp).size(48.dp)) {Icon(Icons.Outlined.MyLocation,"显示我的位置")}
            }
            if(error.isNotBlank())Text(error,Modifier.padding(horizontal=RideSpace.page),color=Danger)
            if(!joined)ActionButton(onClick={vm.startChatSharing(id)},enabled=consent && !locating && local!=null && !state.busy,modifier=Modifier.fillMaxWidth().padding(RideSpace.page)) {Text(if(state.busy)"正在定位并加入…"else"加入位置共享")}
        }
    }
    if(stop)ConfirmDialog("退出共享位置","退出后，对方将看不到你的实时位置。",{stop=false}) {vm.stopChatSharing(id);stop=false;close()}
}
