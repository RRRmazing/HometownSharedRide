package cn.hometown.ride.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.*
import com.google.gson.Gson
import com.amap.api.maps.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun JourneyComposer(state: RideState, vm: RideViewModel, open: (String)->Unit, back: (() -> Unit)? = null,
    seed: JourneyDraft? = null, source: String = "", edit: Demand? = null, mapHolder:HomeMapHolder?=null) {
    val stored by vm.draft.collectAsState()
    val gson=remember {Gson()}
    var localJson by rememberSaveable {mutableStateOf("")}
    val json=if(seed==null && edit==null)stored else localJson
    val envelope=remember(json) {runCatching {gson.fromJson(json,JourneyEnvelope::class.java)}.getOrNull()?.takeIf {it.items.isNotEmpty()}
        ?: JourneyEnvelope(items=listOf(seed ?: JourneyDraft()))}
    fun save(next:JourneyEnvelope) {val value=gson.toJson(next);if(seed==null && edit==null)vm.saveDraft(value) else localJson=value}
    LaunchedEffect(json) {if(json.isBlank())save(envelope)}
    var selected by rememberSaveable {mutableIntStateOf(0)}
    val index=selected.coerceIn(0,envelope.items.lastIndex)
    val current=envelope.items[index]
    fun change(next:JourneyDraft) = save(envelope.copy(key=UUID.randomUUID().toString(),items=envelope.items.toMutableList().also {it[index]=next}))
    val latest by rememberUpdatedState(current)
    var placeTarget by rememberSaveable {mutableStateOf("")}
    var timeOpen by rememberSaveable {mutableStateOf(false)}
    var review by rememberSaveable {mutableStateOf(false)}
    var noteOpen by rememberSaveable {mutableStateOf(false)}
    var remove by remember {mutableStateOf(false)}
    var privacy by remember {mutableStateOf(false)}
    val consent by vm.mapConsent.collectAsState()
    val native=BuildConfig.AMAP_ANDROID_KEY.isNotBlank() && Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("arm")==true
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var locating by remember {mutableStateOf(false)}
    var locationError by remember {mutableStateOf("")}
    var locationRequested by remember {mutableStateOf(false)}
    var mapFocus by remember {mutableStateOf(parseMapPoint(current.pickup))}
    var revision by remember {mutableIntStateOf(0)}
    var pendingPoint by remember {mutableStateOf<LatLng?>(null)}
    var resolving by remember {mutableStateOf(false)}
    var mapMoving by remember {mutableStateOf(false)}
    var mapError by remember {mutableStateOf("")}
    var pickerMap by remember {mutableStateOf(false)}
    val sheet=rememberBottomSheetScaffoldState(bottomSheetState=rememberStandardBottomSheetState(initialValue=SheetValue.Expanded,skipHiddenState=true))
    LaunchedEffect(current.dropoff.isNotBlank()) {if(current.dropoff.isNotBlank())sheet.bottomSheetState.partialExpand()}
    fun locate(force:Boolean=false) {
        if(locating)return
        locating=true;locationError=""
        scope.launch {
            try {val p=vm.locatePlace();if(force || latest.pickup.isBlank()) {change(latest.copy(pickup=p.savedValue()));mapFocus=LatLng(p.latitude,p.longitude);revision++;vm.rememberPlace(p)}}
            catch(e:CancellationException) {throw e}
            catch(e:Exception) {locationError=e.message ?: "定位未成功，可搜索或地图选点"}
            finally {locating=false}
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if(grants.values.any {it})locate(locationRequested)
        else locationError="未开启定位，可搜索或地图选点"
    }
    fun requestLocation(force:Boolean=false) {
        locationRequested=force
        if(!consent)privacy=true
        else if(context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED || context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)locate(force)
        else permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION))
    }
    LaunchedEffect(consent,current.id) {
        if(native && latest.pickup.isBlank())requestLocation()
    }
    LaunchedEffect(current.id) {mapFocus=parseMapPoint(current.pickup);revision++;pendingPoint=null;mapError=""}
    LaunchedEffect(pendingPoint) {
        val point=pendingPoint ?: return@LaunchedEffect
        resolving=true;mapError=""
        delay(450)
        try {val resolved=vm.resolvePlace(point.latitude,point.longitude);change(latest.copy(pickup=resolved.point.savedValue()))}
        catch(e:CancellationException) {throw e}
        catch(_:Exception) {mapError="无法识别此处地址，请重试或点击填写地点"}
        finally {resolving=false}
    }
    fun next() {
        when {current.pickup.isBlank()->placeTarget="pickup";current.dropoff.isBlank()->placeTarget="dropoff";!current.valid()->timeOpen=true;else->review=true}
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density=LocalDensity.current
        val ready=current.dropoff.isNotBlank()
        val peek=((if(ready) {if(envelope.items.size>1)450f else 400f} else 248f)*density.fontScale.coerceAtMost(1.4f)).dp.coerceAtMost(maxHeight*.75f)
        val panelHeight=if(ready)maxHeight*.9f else (maxHeight*.49f*density.fontScale.coerceAtMost(1.35f)).coerceAtLeast(peek)
        val offset=runCatching {with(density) {sheet.bottomSheetState.requireOffset().toDp()}}.getOrDefault(maxHeight-peek)
        val mapHeight=(offset+12.dp).coerceIn(100.dp,maxHeight)
        BottomSheetScaffold(scaffoldState=sheet,sheetPeekHeight=peek,
            sheetShape=RoundedCornerShape(topStart=RideShape.sheet,topEnd=RideShape.sheet),sheetContainerColor=Canvas,sheetShadowElevation=0.dp,
            sheetDragHandle={
                Box(Modifier.fillMaxWidth().height(48.dp).testTag("出行面板拖动柄").semantics {contentDescription="出行面板拖动柄"}.clickable {scope.launch {if(sheet.bottomSheetState.currentValue==SheetValue.Expanded)sheet.bottomSheetState.partialExpand() else sheet.bottomSheetState.expand()}},contentAlignment=Alignment.Center) {
                    Box(Modifier.size(36.dp,4.dp).background(Border,CircleShape))
                }
            },sheetContent={
                Column(Modifier.fillMaxWidth().height(panelHeight).verticalScroll(rememberScrollState()).padding(horizontal=16.dp)) {
                    Surface(shape=RoundedCornerShape(RideShape.sheet),color=CardSurface,shadowElevation=1.dp) {
                    Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(if(source.isNotBlank())source else "顺风车",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(bottom=4.dp))
                    if(envelope.items.size>1)LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(envelope.items) {i,d -> FilterChip(selected=i==index,onClick={selected=i},label={Text("第${i+1}趟 · ${d.people}人")})}
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth().heightIn(min=54.dp).semantics {contentDescription="上车地点";stateDescription=placeTitle(current.pickup)}.clickable {placeTarget="pickup"},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(8.dp).background(Success,CircleShape))
                                Column(Modifier.weight(1f)) {
                                    Text(if(locating)"正在定位…" else placeTitle(current.pickup).ifBlank {"上车地点"},style=MaterialTheme.typography.bodyLarge,maxLines=1,overflow=TextOverflow.Ellipsis,color=if(current.pickup.isBlank())TextSecondary else Success)
                                }
                                Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=TextSecondary)
                            }
                            Surface(onClick={placeTarget="dropoff"},shape=RoundedCornerShape(RideShape.field),color=if(ready)Canvas else CardSurface,
                                border=if(!ready)androidx.compose.foundation.BorderStroke(1.5.dp,TextPrimary) else null,modifier=Modifier.fillMaxWidth().heightIn(min=64.dp).semantics {contentDescription="下车地点"}) {
                                Row(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(8.dp).background(if(ready)Brand else TextPrimary,CircleShape))
                                    Text(placeTitle(current.dropoff).ifBlank {"想要去哪儿？"},Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if(ready)IconButton(onClick={pendingPoint=null;change(current.copy(pickup=current.dropoff,dropoff=current.pickup));mapFocus=parseMapPoint(current.dropoff);revision++}) {Icon(Icons.Outlined.SwapVert,"交换起终点")}
                    }
                    if(ready) {
                        TextButton(onClick={timeOpen=true},modifier=Modifier.fillMaxWidth().heightIn(min=54.dp),contentPadding=PaddingValues(0.dp)) {
                            Icon(Icons.Outlined.Schedule,null,Modifier.size(20.dp));Text(journeyDate(current),Modifier.weight(1f).padding(start=10.dp),color=TextPrimary,maxLines=2)
                            Text("${current.people}人",color=TextPrimary);Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp))
                        }
                        ActionButton(onClick=::next,enabled=!state.busy && !resolving && !mapMoving && mapError.isBlank(),modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) {
                            Text(if(!current.valid())"选择时间和人数" else if(edit!=null)"保存这趟需求" else if(envelope.items.size>1)"发布 ${envelope.items.size} 趟出行" else "发布需求 · 找车")
                        }
                    }
                    }
                    }
                    Spacer(Modifier.height(16.dp))
                    if(ready) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            SoftHomeAction("行程备注",current.note.ifBlank {"行李、同行说明"},Icons.Outlined.EditNote,Modifier.weight(1f),ButterSoft) {noteOpen=true}
                            if(edit==null)SoftHomeAction("再来一趟","其他日期或回程",Icons.Outlined.Add,Modifier.weight(1f),LavenderSoft) {
                                if(envelope.items.size>=60) {vm.message("一次最多安排60趟出行");return@SoftHomeAction}
                                save(envelope.copy(key=UUID.randomUUID().toString(),items=envelope.items+JourneyDraft(pickup=current.pickup,dropoff=current.dropoff)))
                                selected=envelope.items.size;timeOpen=true
                            }
                        }
                        if(envelope.items.size>1) {
                            Spacer(Modifier.height(16.dp));Text("每一趟单独安排",style=MaterialTheme.typography.titleMedium)
                            envelope.items.forEachIndexed {i,d ->
                                Row(Modifier.fillMaxWidth().clickable {selected=i;timeOpen=true}.padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {Text("第${i+1}趟 · ${d.people}人");Text(journeyDate(d),style=MaterialTheme.typography.bodySmall,color=TextSecondary)}
                                    Icon(Icons.Outlined.ChevronRight,null,tint=TextSecondary)
                                }
                            }
                            TextButton(onClick={remove=true}) {Text("删除当前这趟",color=Danger)}
                        }
                    } else {
                        Surface(shape=RoundedCornerShape(RideShape.sheet),color=CardSurface) {
                            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=18.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                HomeFeature("查看车主",Icons.Outlined.DirectionsCar,Brand,BrandSoft,Modifier.weight(1f)) {open("drivers")}
                                HomeFeature("出行日历",Icons.Outlined.CalendarMonth,Success,MintSoft,Modifier.weight(1f)) {open("calendar")}
                            }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }) {
            Box(Modifier.fillMaxSize().background(Canvas)) {
                Box(Modifier.fillMaxWidth().height(mapHeight)) {
                    if(native && consent) {
                        NativeMap(Modifier.fillMaxSize(),mapFocus,revision,preview=ready,destination=if(ready)parseMapPoint(current.dropoff)else null,retained=mapHolder,
                            onUserPoint={point,moving ->
                                if(!ready) {mapMoving=moving;if(!moving)pendingPoint=point}
                            },onTouch={scope.launch {sheet.bottomSheetState.partialExpand()}}) {_,_->}
                        if(!ready) {
                            CenterPin(Modifier.align(Alignment.Center).offset(y=(-22).dp).size(32.dp,44.dp))
                            Surface(onClick={pickerMap=true},shape=RoundedCornerShape(RideShape.bubble),shadowElevation=3.dp,
                                modifier=Modifier.align(Alignment.Center).offset(y=(-82).dp).widthIn(max=240.dp)) {
                                Row(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Text(when {mapMoving->"移动地图选择上车点";resolving->"正在查找地点…";mapError.isNotBlank()->"点击填写上车地点";else->placeTitle(current.pickup).ifBlank {"请选择上车地点"}},Modifier.weight(1f,false),maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp))
                                }
                            }
                        }
                    } else Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Map,null,Modifier.size(36.dp),tint=Brand)
                        if(native)TextButton(onClick={privacy=true}) {Text("开启地图和定位")}
                        else Text("搜索地点，开始这趟出行",color=TextSecondary)
                    }
                    Surface(shape=CircleShape,shadowElevation=2.dp,modifier=Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                        IconButton(onClick={if(native)requestLocation(true)else placeTarget="pickup"},enabled=!locating) {Icon(Icons.Outlined.MyLocation,"回到当前位置")}
                    }
                    if(locationError.isNotBlank())Surface(shape=RoundedCornerShape(12.dp),modifier=Modifier.align(Alignment.BottomStart).padding(start=16.dp,end=76.dp,bottom=20.dp)) {
                        Text(locationError,Modifier.padding(10.dp),color=TextSecondary,style=MaterialTheme.typography.bodySmall)
                    }
                }
                Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(back!=null)Surface(shape=CircleShape) {IconButton(onClick=back) {Icon(Icons.Outlined.ArrowBack,"返回")}}
                    Surface(shape=RoundedCornerShape(18.dp),color=CardSurface.copy(alpha=.94f)) {
                        Text(if(edit!=null)"修改这趟需求" else vm.lastPlaceCity.removeSuffix("市").ifBlank {"选点"},Modifier.padding(horizontal=14.dp,vertical=10.dp),style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium)
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(shape=CircleShape,color=CardSurface.copy(alpha=.94f)) {IconButton(onClick=vm::refresh,enabled=!state.busy) {Icon(Icons.Outlined.Refresh,"刷新")}}
                }
            }
        }
    }
    if(placeTarget.isNotBlank()) {
        val target=placeTarget
        LocationPickerPage(state,vm,if(target=="pickup")current.pickup else current.dropoff,if(target=="pickup")"选择上车地点"else"选择下车地点",
            near=savedPlace(current.pickup),selected={p ->
                pendingPoint=null;mapError="";change(if(target=="pickup")latest.copy(pickup=p.savedValue()) else latest.copy(dropoff=p.savedValue()))
                if(target=="pickup") {mapFocus=LatLng(p.latitude,p.longitude);revision++}
                placeTarget="";if(target=="dropoff" && latest.date.isBlank())timeOpen=true
            },manual={value ->pendingPoint=null;mapError="";change(if(target=="pickup")latest.copy(pickup=value)else latest.copy(dropoff=value));placeTarget="";if(target=="dropoff" && latest.date.isBlank())timeOpen=true},close={placeTarget=""})
    }
    if(pickerMap)MapPicker(state,vm,current.pickup,{value->pendingPoint=null;mapError="";change(latest.copy(pickup=value));mapFocus=parseMapPoint(value);revision++;pickerMap=false}) {pickerMap=false}
    if(timeOpen)JourneyScheduleSheet(current,{change(it);timeOpen=false}) {timeOpen=false}
    if(noteOpen)ModalBottomSheet(onDismissRequest={noteOpen=false},containerColor=CardSurface) {
        var note by rememberSaveable {mutableStateOf(current.note)}
        Column(Modifier.padding(24.dp).imePadding(),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("本趟备注",style=MaterialTheme.typography.titleLarge);PassengerNote(note) {note=it}
            ActionButton(onClick={change(current.copy(note=note));noteOpen=false},modifier=Modifier.fillMaxWidth()) {Text("保存备注")}
        }
    }
    if(remove)ConfirmDialog("删除第${index+1}趟","仅删除这趟草稿，其他趟保留。",{remove=false}) {
        save(envelope.copy(key=UUID.randomUUID().toString(),items=envelope.items.filterIndexed {i,_->i!=index}));selected=(index-1).coerceAtLeast(0);remove=false
    }
    if(privacy)AlertDialog(onDismissRequest={privacy=false},title={Text("地图与当前位置")},text={Column {
        Text("高德提供地图、地点搜索和定位服务，会联网处理设备及位置信息。允许定位后，将当前位置作为默认上车点；也可拒绝定位，自己搜索或在地图上选择。")
        TextButton(onClick={context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://lbs.amap.com/pages/privacy/")))}) {Text("查看高德隐私政策")}
    }},confirmButton={TextButton(onClick={vm.acceptMapPrivacy();privacy=false}) {Text("同意并继续")}},dismissButton={TextButton(onClick={privacy=false}) {Text("暂不开启")}})
    if(review)JourneyReviewSheet(envelope,edit!=null,state.busy,{review=false},{i->selected=i;review=false;timeOpen=true}) {
        if(edit!=null)vm.put("demands/${edit.id}",current.payload()+mapOf("origin" to "","destination" to "","visibility" to edit.visibility,"selected_drivers" to edit.selected_drivers),"这趟需求已修改") {review=false;back?.invoke()}
        else vm.publishJourneys(mapOf("title" to "出行需求","items" to envelope.items.map {it.payload()},"request_key" to envelope.key)) {items->
            review=false;save(JourneyEnvelope());open(if(items.size==1)"matches/${items.first().id}"else"plan/${items.first().group_id}")
        }
    }
}

@Composable private fun SoftHomeAction(title:String,detail:String,icon:androidx.compose.ui.graphics.vector.ImageVector,modifier:Modifier,color:androidx.compose.ui.graphics.Color,click:()->Unit) {
    Surface(onClick=click,shape=RoundedCornerShape(RideShape.field),color=color,modifier=modifier) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Icon(icon,null,Modifier.size(24.dp),tint=Brand);Text(title,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium)
            Text(detail,style=MaterialTheme.typography.bodySmall,color=TextSecondary,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable private fun HomeFeature(title:String,icon:androidx.compose.ui.graphics.vector.ImageVector,ink:androidx.compose.ui.graphics.Color,tint:androidx.compose.ui.graphics.Color,modifier:Modifier,click:()->Unit) {
    Column(modifier.clickable(onClick=click).padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Surface(shape=RoundedCornerShape(18.dp),color=tint,modifier=Modifier.size(56.dp)) {
            Box(contentAlignment=Alignment.Center) {Icon(icon,null,Modifier.size(30.dp),tint=ink)}
        }
        Text(title,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun JourneyReviewSheet(envelope:JourneyEnvelope,editing:Boolean,busy:Boolean,close:()->Unit,edit:(Int)->Unit,publish:()->Unit) {
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=CardSurface) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.86f).padding(horizontal=24.dp)) {
            Text(if(editing)"确认这趟出行"else"确认出行需求",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Text("${envelope.items.size}趟 · 仅双方约好后占座",color=TextSecondary,modifier=Modifier.padding(top=8.dp,bottom=16.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                envelope.items.forEachIndexed {i,d ->
                    Surface(shape=RoundedCornerShape(RideShape.field),color=Canvas) {
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("第${i+1}趟 · ${d.people}人",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                                TextButton(onClick={edit(i)}) {Text(if(d.valid())"修改"else"补充时间")}
                            }
                            Text(journeyDate(d),color=if(d.valid())TextPrimary else Danger)
                            Text("上车  ${placeTitle(d.pickup)}");Text("下车  ${placeTitle(d.dropoff)}")
                            if(d.note.isNotBlank())Text(d.note,color=TextSecondary)
                        }
                    }
                }
            }
            ActionButton(onClick=publish,enabled=!busy && envelope.items.all {it.valid()},modifier=Modifier.fillMaxWidth().padding(vertical=16.dp).heightIn(min=52.dp)) {Text(if(busy)"正在发布…"else if(editing)"确认修改"else"确认发布")}
        }
    }
}
