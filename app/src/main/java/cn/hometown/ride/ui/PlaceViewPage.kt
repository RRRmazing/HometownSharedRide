package cn.hometown.ride.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.*

fun placeViewRoute(value:String)="place/"+Uri.encode(value)

@Composable fun PlaceStrip(region:String,value:String,start:Boolean,open:((String)->Unit)?=null) {
    val precise=displayPlace(value)
    Surface(color=if(start)OutboundSurface else ReturnSurface,shape=MaterialTheme.shapes.small,
        modifier=Modifier.fillMaxWidth().then(if(open!=null && precise.isNotBlank())Modifier.clickable {open(placeViewRoute(value))}else Modifier)) {
        Row(Modifier.padding(RideSpace.gap),horizontalArrangement=Arrangement.spacedBy(RideSpace.small),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(RideSpace.small).background(if(start)Success else Brand,CircleShape).semantics {contentDescription=if(start)"上车地点"else"下车地点"})
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                if(region.isNotBlank())Text(region,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(precise.ifBlank {"尚未填写精确地点"},style=if(region.isBlank())MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,color=if(region.isBlank())TextPrimary else TextSecondary,maxLines=if(region.isBlank())Int.MAX_VALUE else 2,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable fun PlaceViewPage(value:String,vm:RideViewModel,back:()->Unit) {
    val context=LocalContext.current
    val point=savedPlace(value)
    val consent by vm.mapConsent.collectAsState()
    Column(Modifier.fillMaxSize()) {
        val otherApps:@Composable RowScope.()->Unit = {TextButton(onClick={
            val uri=if(point!=null)Uri.parse("geo:${point.latitude},${point.longitude}").buildUpon().appendQueryParameter("q","${point.latitude},${point.longitude} (${point.title})").build()
                else Uri.parse("geo:0,0").buildUpon().appendQueryParameter("q",displayPlace(value)).build()
            runCatching {context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW,uri),"选择地图应用"))}.onFailure {vm.message("没有可打开此地点的地图应用")}
        },enabled=displayPlace(value).isNotBlank()) {Text("其他APP打开",maxLines=1)}}
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if(maxWidth<360.dp && LocalDensity.current.fontScale>1.2f)Column {
                PageBar("查看地点",back)
                Row(Modifier.fillMaxWidth().padding(horizontal=RideSpace.small),horizontalArrangement=Arrangement.End,content=otherApps)
            } else PageBar("查看地点",back,action=otherApps)
        }
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
            if(point==null)Text("该地点未保存坐标，可用其他地图应用搜索原地点",Modifier.padding(RideSpace.page))
            else if(!consent)TextButton(onClick=vm::acceptMapPrivacy) {Text("同意使用高德地图服务后查看地点")}
            else if(BuildConfig.AMAP_ANDROID_KEY.isBlank())Text("地图Key尚未配置，仍可使用其他地图应用打开")
            else NativeMap(Modifier.fillMaxSize(),parseMapPoint(value),0,preview=true,originLabel=point.title) {_,_->}
        }
        Surface(color=CardSurface) {Text(displayPlace(value),Modifier.fillMaxWidth().padding(RideSpace.page))}
    }
}
