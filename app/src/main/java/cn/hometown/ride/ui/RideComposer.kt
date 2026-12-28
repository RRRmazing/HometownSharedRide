package cn.hometown.ride.ui

import android.app.DatePickerDialog
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.*
import com.google.gson.Gson
import java.time.LocalDate
import java.util.UUID

data class JourneyDraft(val id: String = UUID.randomUUID().toString(), val pickup: String = "", val dropoff: String = "",
    val date: String = "", val time: String = "时间可协商", val people: Int = 1, val note: String = "", val flexible: Boolean = false, val end: String = "") {
    fun valid() = pickup.isNotBlank() && dropoff.isNotBlank() && people in 1..7 && time.isNotBlank() && runCatching {
        val start = LocalDate.parse(date)
        start >= rideToday() && (!flexible || LocalDate.parse(end) >= start)
    }.getOrDefault(false)
    fun payload(): Map<String, Any> = buildMap {
        put("date",date); put("time_window",time); put("pickup",pickup); put("dropoff",dropoff); put("people",people); put("note",note)
        put("date_flexible",flexible); if(flexible)put("date_end",end)
    }
}
data class JourneyEnvelope(val key: String = UUID.randomUUID().toString(), val items: List<JourneyDraft> = listOf(JourneyDraft()))
fun limitedNote(value: String): String = value.codePoints().limit(80).toArray().let { String(it,0,it.size) }
fun placeTitle(value: String) = value.substringBeforeLast(" (",value).trim()
fun journeyDate(d: JourneyDraft) = if(d.date.isBlank()) "选择出行时间" else "${d.date}${if(d.flexible) " 至 ${d.end} · 日期待定" else " · ${d.time}"}"

@Composable fun JourneyComposer(state: RideState, vm: RideViewModel, open: (String)->Unit, back: (() -> Unit)? = null,
    seed: JourneyDraft? = null, source: String = "", edit: Demand? = null) {
    val stored by vm.draft.collectAsState()
    val gson = remember { Gson() }
    var localJson by rememberSaveable { mutableStateOf("") }
    val json = if(seed == null && edit == null) stored else localJson
    val envelope = remember(json) { runCatching { gson.fromJson(json,JourneyEnvelope::class.java) }.getOrNull()?.takeIf { it.items.isNotEmpty() }
        ?: JourneyEnvelope(items=listOf(seed ?: JourneyDraft())) }
    fun save(next: JourneyEnvelope) {
        val encoded=gson.toJson(next)
        if(seed==null && edit==null)vm.saveDraft(encoded) else localJson=encoded
    }
    // Persist the initial request key before any write so retry after a lost
    // response or process restart refers to the same batch.
    LaunchedEffect(json) { if(json.isBlank())save(envelope) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index=selected.coerceIn(0,envelope.items.lastIndex)
    val current=envelope.items[index]
    fun change(next:JourneyDraft) = save(envelope.copy(key=UUID.randomUUID().toString(),items=envelope.items.toMutableList().also {it[index]=next}))
    var placeTarget by remember {mutableStateOf("")}
    var timeOpen by remember {mutableStateOf(false)}
    var review by remember {mutableStateOf(false)}
    var remove by remember {mutableStateOf(false)}
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val mapHeight=(maxHeight.value*.34f).coerceIn(110f,260f).dp
        Column(Modifier.fillMaxSize().background(Canvas)) {
            Box(Modifier.fillMaxWidth().height(mapHeight)) {
                ComposerMap(current.pickup,vm,Modifier.fillMaxSize())
                Row(Modifier.fillMaxWidth().background(CardSurface.copy(alpha=.93f)).padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(back!=null)IconButton(onClick=back) {Icon(Icons.Outlined.ArrowBack,"返回")}
                    Text(if(edit!=null)"修改这趟需求" else "家乡顺风车",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                    IconButton(onClick=vm::refresh,enabled=!state.busy) {Icon(Icons.Outlined.Refresh,"刷新")}
                }
            }
            Surface(Modifier.weight(1f).fillMaxWidth(),color=CardSurface,shape=androidx.compose.foundation.shape.RoundedCornerShape(topStart=20.dp,topEnd=20.dp),shadowElevation=3.dp) {
                Column {
                    Box(Modifier.padding(top=8.dp,bottom=4.dp).size(32.dp,4.dp).background(Border,CircleShape).align(Alignment.CenterHorizontally))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        if(source.isNotBlank())Text(source,color=Brand,style=MaterialTheme.typography.labelLarge)
                        if(envelope.items.size>1) {
                            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                items(envelope.items.size) {i -> FilterChip(selected=i==index,onClick={selected=i},label={Text("第${i+1}趟 · ${envelope.items[i].people}人")})}
                            }
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                AddressRow("上车地点",current.pickup,Brand) {placeTarget="pickup"}
                                HorizontalDivider(Modifier.padding(start=20.dp),color=Border)
                                AddressRow("下车地点",current.dropoff,Success) {placeTarget="dropoff"}
                            }
                            IconButton(onClick={change(current.copy(pickup=current.dropoff,dropoff=current.pickup))},modifier=Modifier.size(48.dp)) {Icon(Icons.Outlined.SwapVert,"交换起终点",tint=Brand)}
                        }
                        HorizontalDivider(color=Border)
                        TextButton(onClick={timeOpen=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),contentPadding=PaddingValues(0.dp)) {
                            Icon(Icons.Outlined.CalendarMonth,null,Modifier.size(21.dp)); Text(journeyDate(current),Modifier.weight(1f).padding(start=12.dp),color=if(current.date.isBlank()) TextSecondary else TextPrimary)
                            Icon(Icons.Outlined.ChevronRight,null)
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PersonOutline,null,Modifier.size(21.dp));Text("同行人数",Modifier.weight(1f).padding(start=12.dp))
                            IconButton(onClick={change(current.copy(people=current.people-1))},enabled=current.people>1) {Icon(Icons.Outlined.Remove,"减少人数")}
                            Text("${current.people}人",fontWeight=FontWeight.SemiBold)
                            IconButton(onClick={change(current.copy(people=current.people+1))},enabled=current.people<7) {Icon(Icons.Outlined.Add,"增加人数")}
                        }
                        PassengerNote(current.note) {change(current.copy(note=it))}
                        if(edit==null)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            TextButton(onClick={save(envelope.copy(key=UUID.randomUUID().toString(),items=envelope.items+JourneyDraft(pickup=current.pickup,dropoff=current.dropoff)));selected=envelope.items.size},enabled=envelope.items.size<60) {Icon(Icons.Outlined.Add,null);Text("再来一趟")}
                            Spacer(Modifier.weight(1f))
                            if(envelope.items.size>1)TextButton(onClick={remove=true}) {Text("删除这趟",color=Danger)}
                        }
                    }
                    Column(Modifier.padding(horizontal=20.dp,vertical=8.dp)) {
                        ActionButton(onClick={review=true},enabled=!state.busy && envelope.items.all {it.valid()},modifier=Modifier.fillMaxWidth()) {Text(if(edit!=null)"保存这趟需求" else if(envelope.items.size==1)"发布需求 · 找车" else "发布 ${envelope.items.size} 趟出行")}
                        if(edit==null)TextButton(onClick={open("drivers")},modifier=Modifier.align(Alignment.CenterHorizontally)) {Text("先看车主计划")}
                    }
                }
            }
        }
    }
    if(placeTarget.isNotBlank())PlaceEditor(state,vm,if(placeTarget=="pickup")current.pickup else current.dropoff,if(placeTarget=="pickup")"选择上车地点" else "选择下车地点",{value->change(if(placeTarget=="pickup")current.copy(pickup=value) else current.copy(dropoff=value));placeTarget=""}) {placeTarget=""}
    if(timeOpen)JourneyTimeEditor(current,{change(it);timeOpen=false}) {timeOpen=false}
    if(remove)ConfirmDialog("删除第${index+1}趟", "仅移除这趟未发布草稿，其他趟保留。",{remove=false}) {save(envelope.copy(key=UUID.randomUUID().toString(),items=envelope.items.filterIndexed {i,_->i!=index}));selected=(index-1).coerceAtLeast(0);remove=false}
    if(review)TaskPage(onDismissRequest={review=false},title={Text(if(edit!=null)"核对修改" else "核对 ${envelope.items.size} 趟出行")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            envelope.items.forEachIndexed {i,d -> Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("第${i+1}趟 · ${d.people}人",fontWeight=FontWeight.SemiBold);RouteLine(placeTitle(d.pickup),placeTitle(d.dropoff));Text(journeyDate(d));if(d.note.isNotBlank())Text(d.note);HorizontalDivider(color=Border)
            } }
            Text("仅双方约好后占座",color=TextSecondary)
        }
    },confirmButton={ActionButton(onClick={
        if(edit!=null)vm.put("demands/${edit.id}",current.payload()+mapOf("origin" to "","destination" to "","visibility" to edit.visibility,"selected_drivers" to edit.selected_drivers),"这趟需求已修改") {review=false;back?.invoke()}
        else vm.publishJourneys(mapOf("title" to "出行需求","items" to envelope.items.map {it.payload()},"request_key" to envelope.key)) {items ->
            review=false;save(JourneyEnvelope());open(if(items.size==1)"matches/${items.first().id}" else "plan/${items.first().group_id}")
        }
    },enabled=!state.busy) {Text(if(edit!=null)"确认修改" else "确认发布")}},dismissButton={TextButton(onClick={review=false}) {Text("返回修改")}})
}

@Composable private fun AddressRow(label:String,value:String,color:androidx.compose.ui.graphics.Color,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=58.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(8.dp).background(color,CircleShape));Text(if(value.isBlank())label else placeTitle(value),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,color=if(value.isBlank())TextSecondary else TextPrimary,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}

@Composable fun PassengerNote(value:String,change:(String)->Unit) {
    Surface(shape=MaterialTheme.shapes.small,border=androidx.compose.foundation.BorderStroke(1.dp,Border),modifier=Modifier.fillMaxWidth()) {
        Box(Modifier.padding(12.dp)) {
            BasicTextField(value,{change(limitedNote(it))},Modifier.fillMaxWidth().padding(bottom=24.dp).testTag("本趟备注").semantics {contentDescription="本趟备注"},textStyle=TextStyle(color=TextPrimary,fontSize=16.sp,lineHeight=23.sp),minLines=2,maxLines=4,
                decorationBox={inner->Box {if(value.isBlank())Text("备注（选填）",color=TextSecondary);inner()}})
            Text("${value.codePointCount(0,value.length)}/80",Modifier.align(Alignment.BottomEnd),style=MaterialTheme.typography.labelMedium,color=TextSecondary)
        }
    }
}

@Composable private fun ComposerMap(place:String,vm:RideViewModel,modifier:Modifier) {
    val context=LocalContext.current
    val native=Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("arm")==true
    val consent by vm.mapConsent.collectAsState()
    var privacy by remember {mutableStateOf(false)}
    Box(modifier.background(SkyMist),contentAlignment=Alignment.Center) {
        if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank() && native && consent)NativeMap(Modifier.fillMaxSize(),parseMapPoint(place),0,preview=true) {_,_->}
        else Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.Map,null,tint=Brand,modifier=Modifier.size(32.dp))
            if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank() && native) {
                Text("高德地图",color=TextSecondary)
                TextButton(onClick={privacy=true}) {Text("启用地图")}
            } else Text("搜索或手填上下车地点",color=TextSecondary)
        }
    }
    if(privacy)AlertDialog(onDismissRequest={privacy=false},title={Text("地图服务")},text={Column {
        Text("地图由高德提供，加载时会联网处理网络及设备信息。本页不请求你的实时定位；也可继续搜索或手填地点。")
        TextButton(onClick={context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://lbs.amap.com/pages/privacy/")))}) {Text("查看高德隐私权政策")}
    }},confirmButton={TextButton(onClick={vm.acceptMapPrivacy();privacy=false}) {Text("同意并显示地图")}},dismissButton={TextButton(onClick={privacy=false}) {Text("暂不启用")}})
}

@Composable fun PlaceEditor(state:RideState,vm:RideViewModel,initial:String,title:String,select:(String)->Unit,close:()->Unit) {
    var text by rememberSaveable {mutableStateOf(initial)}
    var search by remember {mutableStateOf(false)}
    var map by remember {mutableStateOf(false)}
    TaskPage(onDismissRequest=close,title={Text(title)},text={Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Field("地点名称或地址",text,{text=it.take(300)})
        TextButton(onClick={search=true}) {Icon(Icons.Outlined.Search,null);Text("搜索地点")}
        if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank() && Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("arm")==true)TextButton(onClick={map=true}) {Icon(Icons.Outlined.PinDrop,null);Text("地图选点")}
    }},confirmButton={ActionButton(onClick={select(text)},enabled=text.isNotBlank()) {Text("使用此地点")}},dismissButton={TextButton(onClick=close) {Text("返回")}})
    if(search)PlaceSearchDialog(state,vm,{text=it;search=false;select(it)}) {search=false}
    if(map)MapPicker(state,vm,text,{text=it;map=false;select(it)}) {map=false}
}

@Composable private fun JourneyTimeEditor(d:JourneyDraft,save:(JourneyDraft)->Unit,close:()->Unit) {
    var day by rememberSaveable {mutableStateOf(d.date)}
    var end by rememberSaveable {mutableStateOf(d.end)}
    var time by rememberSaveable {mutableStateOf(d.time)}
    var flexible by rememberSaveable {mutableStateOf(d.flexible)}
    TaskPage(onDismissRequest=close,title={Text("出行时间")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Choices(listOf("确定日期","日期待定"),if(flexible)1 else 0) {flexible=it==1}
        JourneyDatePicker(if(flexible)"最早日期" else "出发日期",day) {day=it}
        if(flexible)JourneyDatePicker("最晚日期",end) {end=it}
        Field("时间范围",time,{time=it.take(50)})
        TextButton(onClick={time="时间可协商"}) {Text("时间可协商")}
    }},confirmButton={ActionButton(onClick={save(d.copy(date=day,end=if(flexible)end else "",time=time,flexible=flexible))},enabled=time.isNotBlank() && runCatching {LocalDate.parse(day)>=rideToday() && (!flexible || LocalDate.parse(end)>=LocalDate.parse(day))}.getOrDefault(false)) {Text("确定本趟时间")}},dismissButton={TextButton(onClick=close) {Text("返回")}})
}

@Composable private fun JourneyDatePicker(label:String,value:String,change:(String)->Unit) {
    val context=LocalContext.current
    TextButton(onClick={val date=runCatching {LocalDate.parse(value)}.getOrDefault(rideToday().plusDays(1));DatePickerDialog(context,{_,y,m,d->change(LocalDate.of(y,m+1,d).toString())},date.year,date.monthValue-1,date.dayOfMonth).apply {datePicker.minDate=System.currentTimeMillis()-1000;show()}},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
        Icon(Icons.Outlined.CalendarMonth,null);Text(label,Modifier.weight(1f).padding(start=12.dp),color=TextPrimary);Text(value.ifBlank {"请选择"});Icon(Icons.Outlined.ChevronRight,null)
    }
}
