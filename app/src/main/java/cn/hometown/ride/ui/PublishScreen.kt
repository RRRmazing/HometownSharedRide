package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.*

@Composable fun PublishScreen(state: RideState, vm: RideViewModel, close: () -> Unit = {}, editTrip: Trip? = null, editDemand: Demand? = null,
    reuse: Agreement? = null, returning: Boolean = false, initialPickup: String = "", initialDropoff: String = "", initialDate: String? = null, initialPeople: Int = 1, onPublished: ((Int) -> Unit)? = null) {
    val user=state.user ?: return
    val driver=user.isDriver
    val editing=editTrip!=null || editDemand!=null
    var step by rememberSaveable {mutableIntStateOf(0)}
    var date by rememberSaveable {mutableStateOf(editTrip?.date ?: editDemand?.date ?: initialDate ?: rideToday().plusDays(1).toString())}
    var time by rememberSaveable {mutableStateOf(editTrip?.time_window ?: editDemand?.time_window ?: reuse?.time_window?.ifBlank { "下午" } ?: "下午")}
    var origin by rememberSaveable {mutableStateOf(editTrip?.origin ?: "")}
    var destination by rememberSaveable {mutableStateOf(editTrip?.destination ?: "")}
    var pickup by rememberSaveable {mutableStateOf(editDemand?.pickup?.ifBlank {editDemand.origin} ?: (if (returning) reuse?.dropoff?.ifBlank {reuse.destination} else reuse?.pickup?.ifBlank {reuse.origin}) ?: initialPickup)}
    var dropoff by rememberSaveable {mutableStateOf(editDemand?.dropoff?.ifBlank {editDemand.destination} ?: (if (returning) reuse?.pickup?.ifBlank {reuse.origin} else reuse?.dropoff?.ifBlank {reuse.destination}) ?: initialDropoff)}
    var people by rememberSaveable {mutableStateOf((editTrip?.capacity ?: editDemand?.people ?: reuse?.people ?: if(driver)3 else initialPeople).toString())}
    var note by rememberSaveable {mutableStateOf(editTrip?.note ?: "")}
    var weeks by rememberSaveable {mutableStateOf("1")}
    var roundTrip by rememberSaveable {mutableStateOf(false)}
    var returnDate by rememberSaveable {mutableStateOf(rideToday().plusDays(2).toString())}
    var returnTime by rememberSaveable {mutableStateOf("下午")}
    var placeTarget by remember {mutableStateOf("")}
    var mapTarget by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf<List<Map<String,Any>>?>(null)}
    val back:()->Unit={if(step>0)step-- else close()}
    BackHandler(onBack=back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        PageBar(when { editTrip!=null->"编辑行程";editDemand!=null->"编辑需求";reuse!=null->if(returning)"返程需求" else "再来一单";driver->"发布行程";else->"发布需求" },back)
        Text(if (step==1) "往返安排" else "路线与时间",style=MaterialTheme.typography.headlineMedium)
        if (user.isAdmin || (driver && !user.canDrive)) EmptyState("通过车主准入后可发布行程")
        else {
            if(step==0) {
                if(driver) {
                    Field("出发地（大致地点）",origin,{origin=it})
                    Field("目的地（大致地点）",destination,{destination=it})
                } else {
                    Field("上车地点",pickup,{pickup=it})
                    if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) WrapRow {
                        TextButton(onClick={placeTarget="pickup"}) {Text("搜索上车地点")}
                        TextButton(onClick={mapTarget="pickup"}) {Text("地图选上车点")}
                    }
                    Field("下车地点",dropoff,{dropoff=it})
                    if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) WrapRow {
                        TextButton(onClick={placeTarget="dropoff"}) {Text("搜索下车地点")}
                        TextButton(onClick={mapTarget="dropoff"}) {Text("地图选下车点")}
                    }
                }
                DateField(date,{date=it})
                Field("时间范围，例如下午 / 14:00—16:00",time,{time=it})
                Field(if(driver)"可提供座位数（不含驾驶位）" else "同行人数（含自己）",people,{people=it},numeric=true)
                if(driver) {
                    RemarkField(note,{note=it})
                    if(!editing)Field("每周同一天重复，共几周（1—8）",weeks,{weeks=it},numeric=true)
                }
            } else if(!editing) {
                Field("每周同一天出行，共几周（1—12）",weeks,{weeks=it},numeric=true)
                Row {Switch(roundTrip,{roundTrip=it});Text("包含返程",Modifier.padding(12.dp))}
                if(roundTrip){DateField(returnDate,{returnDate=it},"首周返程日期");Field("返程时间范围",returnTime,{returnTime=it})}
            } else Text("只修改这一次出行，其他日期保留")
            ActionButton(onClick={
                if(!driver && step==0){step=1;return@ActionButton}
                if(driver){
                    val items=(0 until (if(editing)1 else weeks.toInt())).map { n -> mapOf("date" to LocalDate.parse(date).plusWeeks(n.toLong()).toString(),"time_window" to time,"origin" to origin.trim(),"destination" to destination.trim(),"capacity" to people.toInt(),"note" to note) }
                    if(editTrip!=null)vm.put("trips/${editTrip.id}",items.first(),"行程已修改",close)
                    else if(items.size==1)vm.post("trips",items.first(),"行程已发布",close)
                    else vm.post("trips/batch",mapOf("items" to items),"已发布 ${items.size} 趟行程",close)
                } else if(editDemand!=null){
                    vm.put("demands/${editDemand.id}",mapOf("date" to date,"time_window" to time,"origin" to "","destination" to "","people" to people.toInt(),"pickup" to pickup,"dropoff" to dropoff,"visibility" to editDemand.visibility,"selected_drivers" to editDemand.selected_drivers),"需求已修改",close)
                } else {
                    if(roundTrip && (returnDate<date || returnDate>LocalDate.parse(date).plusDays(6).toString())){vm.message("返程日期需在去程当天至之后6天内");return@ActionButton}
                    preview=(0 until weeks.toInt()).flatMap { week ->
                        val out=mapOf<String,Any>("date" to LocalDate.parse(date).plusWeeks(week.toLong()).toString(),"time_window" to time,"pickup" to pickup,"dropoff" to dropoff,"people" to people.toInt())
                        if(!roundTrip)listOf(out) else listOf(out,mapOf("date" to LocalDate.parse(returnDate).plusWeeks(week.toLong()).toString(),"time_window" to returnTime,"pickup" to dropoff,"dropoff" to pickup,"people" to people.toInt()))
                    }
                }
            },enabled=!state.busy && (if(driver)origin.isNotBlank() && destination.isNotBlank() else pickup.isNotBlank() && dropoff.isNotBlank()) && time.isNotBlank() && people.toIntOrNull() in 1..7 && (editing || weeks.toIntOrNull() in 1..(if(driver)8 else 12)),modifier=Modifier.fillMaxWidth()) {
                Text(if(editing && (driver || step>0))"保存修改" else if(driver)"发布车主行程" else if(step==0)"下一步" else "核对并发布")
            }
        }
    }
    preview?.let { items -> TaskPage(onDismissRequest={preview=null},title={Text("核对 ${items.size} 次出行")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            items.forEach {Text("${it["date"]} · ${it["time_window"]}\n${it["pickup"]} → ${it["dropoff"]}")}
        }
    },confirmButton={ActionButton(onClick={vm.publishDemand(mapOf("title" to if(items.size>1)"长期出行" else "单次出行","items" to items,"visibility" to "drivers")) { id -> preview=null; if(onPublished!=null)onPublished(id) else close() }},enabled=!state.busy){Text("确认发布")}},dismissButton={TextButton(onClick={preview=null}){Text("返回修改")}}) }
    if(placeTarget.isNotEmpty())PlaceSearchDialog(state,vm,{value->if(placeTarget=="pickup")pickup=value else dropoff=value;placeTarget=""}){placeTarget=""}
    if(mapTarget.isNotEmpty())MapPicker(state,vm,if(mapTarget=="pickup")pickup else dropoff,{value->if(mapTarget=="pickup")pickup=value else dropoff=value;mapTarget=""}){mapTarget=""}
}

@Composable fun PlaceSearchDialog(state: RideState, vm: RideViewModel, select: (String) -> Unit, onPlaceSelected: ((cn.hometown.ride.data.Place) -> Unit)? = null, close: () -> Unit) {
    var keyword by remember { mutableStateOf("") }
    TaskPage(onDismissRequest = close, title = { Text("搜索地点") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("地点名称（含城市更准确）", keyword, { keyword = it })
            ActionButton(onClick = { vm.searchPlaces(keyword) }, enabled = keyword.isNotBlank() && !state.busy) { Text("搜索") }
            state.places.forEach { p -> TextButton(onClick = { if (onPlaceSelected != null) onPlaceSelected(p) else select("${p.title} ${p.address} (${p.latitude},${p.longitude})") }) { Text("${p.title}\n${p.address}") } }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("返回") } })
}
