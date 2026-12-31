package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.*

@Composable fun PublishScreen(state: RideState, vm: RideViewModel, close: () -> Unit = {}, editTrip: Trip? = null, editDemand: Demand? = null,
    reuse: Agreement? = null, reuseTrip: Trip? = null, reuseReverse: Boolean = false, returning: Boolean = false, initialPickup: String = "", initialDropoff: String = "", initialDate: String? = null, initialPeople: Int = 1, onPublished: ((Int) -> Unit)? = null) {
    val user=state.user ?: return
    val driver=user.isDriver
    val editing=editTrip!=null || editDemand!=null
    val reuseOrigin = reuseTrip?.let { if (reuseReverse) it.destination else it.origin }
    val reuseDestination = reuseTrip?.let { if (reuseReverse) it.origin else it.destination }
    var step by rememberSaveable {mutableIntStateOf(0)}
    var date by rememberSaveable {mutableStateOf(editTrip?.date ?: editDemand?.date ?: initialDate ?: rideToday().plusDays(1).toString())}
    var time by rememberSaveable {mutableStateOf(editTrip?.time_window ?: editDemand?.time_window ?: reuse?.time_window?.ifBlank { "下午" } ?: reuseTrip?.time_window ?: "下午")}
    var origin by rememberSaveable {mutableStateOf(editTrip?.origin ?: reuseOrigin ?: "")}
    var destination by rememberSaveable {mutableStateOf(editTrip?.destination ?: reuseDestination ?: "")}
    var pickup by rememberSaveable {mutableStateOf(editDemand?.pickup?.ifBlank {editDemand.origin} ?: (if (returning) reuse?.dropoff?.ifBlank {reuse.destination} else reuse?.pickup?.ifBlank {reuse.origin}) ?: initialPickup)}
    var dropoff by rememberSaveable {mutableStateOf(editDemand?.dropoff?.ifBlank {editDemand.destination} ?: (if (returning) reuse?.pickup?.ifBlank {reuse.origin} else reuse?.dropoff?.ifBlank {reuse.destination}) ?: initialDropoff)}
    var people by rememberSaveable {mutableStateOf((editTrip?.capacity ?: editDemand?.people ?: reuse?.people ?: reuseTrip?.capacity ?: if(driver)3 else initialPeople).toString())}
    var note by rememberSaveable {mutableStateOf(editTrip?.note ?: reuseTrip?.note ?: "")}
    var weeks by rememberSaveable {mutableStateOf("1")}
    var roundTrip by rememberSaveable {mutableStateOf(false)}
    var returnDate by rememberSaveable {mutableStateOf(rideToday().plusDays(2).toString())}
    var returnTime by rememberSaveable {mutableStateOf("下午")}
    var placeTarget by remember {mutableStateOf("")}
    var mapTarget by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf<List<Map<String,Any>>?>(null)}
    var selectedDatesText by rememberSaveable { mutableStateOf((editTrip?.date ?: initialDate ?: rideToday().plusDays(1).toString())) }
    var driverReturn by rememberSaveable { mutableStateOf(false) }
    var driverReturnTime by rememberSaveable { mutableStateOf("18:00—20:00") }
    var regionTarget by remember { mutableStateOf("") }
    var saveChoice by remember { mutableStateOf(false) }
    val selectedDates = selectedDatesText.split(',').filter { it.isNotBlank() }.distinct().sorted()
    val linkedTrip = editTrip != null && (editTrip.return_of_id != null || state.myTrips.any { it.return_of_id == editTrip.id })
    val linkedRouteChanged = editTrip != null && linkedTrip && (date != editTrip.date || time.trim() != editTrip.time_window || origin.trim() != editTrip.origin || destination.trim() != editTrip.destination)
    val back:()->Unit={if(step>0)step-- else close()}
    BackHandler(onBack=back)
    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar(when { editTrip!=null->"编辑行程";editDemand!=null->"编辑需求";reuse!=null->if(returning)"返程需求" else "再来一单";reuseTrip!=null->if(reuseReverse)"发布返程" else "再发一趟";driver->"发布行程";else->"发布需求" },back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=RideSpace.page).padding(bottom=RideSpace.page),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        if(!driver)Text(if (step==1) "往返安排" else "路线与时间",style=MaterialTheme.typography.headlineMedium)
        if (user.isAdmin || (driver && !user.canDrive)) EmptyState("通过车主准入后可发布行程")
        else {
            if(step==0) {
                if(driver) {
                    Text("路线区域", style = MaterialTheme.typography.titleMedium)
                    RegionInput("出发区域",origin) {regionTarget="origin"}
                    RegionInput("到达区域",destination) {regionTarget="destination"}
                    if(editTrip!=null) {
                        DateField(date,{date=it})
                        if (editTrip.return_of_id != null || state.myTrips.any { it.return_of_id == editTrip.id }) Text("这趟行程已关联去程或回程：覆盖保存只能改座位数和备注；日期、时段或区域需先处理关联行程，或选择“另外发布”。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("出发日期（可多选，点击日期添加或取消）", style = MaterialTheme.typography.titleMedium)
                        MultiDateCalendar(selectedDates) { day ->
                            val next = if (day in selectedDates) selectedDates - day else selectedDates + day
                            selectedDatesText = next.sorted().joinToString(",")
                        }
                        Text(if(selectedDates.isEmpty())"请至少选择一个出发日期" else "已选 ${selectedDates.size} 天：${selectedDates.joinToString("、")}", color = if(selectedDates.isEmpty()) Danger else TextSecondary)
                    }
                    Field("时间范围，例如下午 / 14:00—16:00",time,{time=it})
                    Field("可提供座位数（不含驾驶位）",people,{people=it},numeric=true)
                    RemarkField(note,{note=it})
                    if(editTrip==null) {
                        Row(Modifier.fillMaxWidth().clickable { driverReturn = !driverReturn }, verticalAlignment=Alignment.CenterVertically) {Switch(driverReturn,{driverReturn=it});Text("包含当天回程（起终点互换）",Modifier.padding(12.dp))}
                        if(driverReturn)Field("返程时间范围，例如 18:00—20:00",driverReturnTime,{driverReturnTime=it})
                    }
                } else {
                    Field("上车地点",cn.hometown.ride.data.displayPlace(pickup),{pickup=it})
                    if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) WrapRow {
                        TextButton(onClick={placeTarget="pickup"}) {Text("搜索上车地点")}
                        TextButton(onClick={mapTarget="pickup"}) {Text("地图选上车点")}
                    }
                    Field("下车地点",cn.hometown.ride.data.displayPlace(dropoff),{dropoff=it})
                    if(BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) WrapRow {
                        TextButton(onClick={placeTarget="dropoff"}) {Text("搜索下车地点")}
                        TextButton(onClick={mapTarget="dropoff"}) {Text("地图选下车点")}
                    }
                    DateField(date,{date=it})
                    Field("时间范围，例如下午 / 14:00—16:00",time,{time=it})
                    Field("同行人数（含自己）",people,{people=it},numeric=true)
                }
            } else if(!editing) {
                Field("每周同一天出行，共几周（1—12）",weeks,{weeks=it},numeric=true)
                Row {Switch(roundTrip,{roundTrip=it});Text("包含返程",Modifier.padding(12.dp))}
                if(roundTrip){DateField(returnDate,{returnDate=it},"首周返程日期");Field("返程时间范围",returnTime,{returnTime=it})}
            } else Text("只修改这一次出行，其他日期保留")
            ActionButton(onClick={
                if(!driver && step==0){step=1;return@ActionButton}
                if(driver){
                    if(editTrip!=null){ saveChoice=true; return@ActionButton }
                    val items=selectedDates.map { d -> mapOf("date" to d,"time_window" to time.trim(),"origin" to origin.trim(),"destination" to destination.trim(),"capacity" to people.toInt(),"note" to note.trim()) }
                    vm.publishDriverTrips(items, if(driverReturn) driverReturnTime.trim() else "", close)
                } else if(editDemand!=null){
                    vm.put("demands/${editDemand.id}",mapOf("date" to date,"time_window" to time,"origin" to "","destination" to "","people" to people.toInt(),"pickup" to pickup,"dropoff" to dropoff,"visibility" to editDemand.visibility,"selected_drivers" to editDemand.selected_drivers),"需求已修改",close)
                } else {
                    if(roundTrip && (returnDate<date || returnDate>LocalDate.parse(date).plusDays(6).toString())){vm.message("返程日期需在去程当天至之后6天内");return@ActionButton}
                    preview=(0 until weeks.toInt()).flatMap { week ->
                        val out=mapOf<String,Any>("date" to LocalDate.parse(date).plusWeeks(week.toLong()).toString(),"time_window" to time,"pickup" to pickup,"dropoff" to dropoff,"people" to people.toInt())
                        if(!roundTrip)listOf(out) else listOf(out,mapOf("date" to LocalDate.parse(returnDate).plusWeeks(week.toLong()).toString(),"time_window" to returnTime,"pickup" to dropoff,"dropoff" to pickup,"people" to people.toInt()))
                    }
                }
            },enabled=!state.busy && (if(driver)(origin.isNotBlank() && destination.isNotBlank() && (editTrip!=null || selectedDates.isNotEmpty()) && (editTrip!=null || !driverReturn || driverReturnTime.isNotBlank())) else pickup.isNotBlank() && dropoff.isNotBlank()) && time.isNotBlank() && people.toIntOrNull() in 1..7 && (editing || weeks.toIntOrNull() in 1..12),modifier=Modifier.fillMaxWidth()) {
                Text(if(editing && (driver || step>0))"保存修改" else if(driver)"发布车主行程" else if(step==0)"下一步" else "核对并发布")
            }
        }
    }
    }
    preview?.let { items -> TaskPage(onDismissRequest={preview=null},title={Text("核对 ${items.size} 次出行")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            items.forEach {Text("${it["date"]} · ${it["time_window"]}\n${placeTitle(it["pickup"].toString())} → ${placeTitle(it["dropoff"].toString())}")}
        }
    },confirmButton={ActionButton(onClick={vm.publishDemand(mapOf("title" to if(items.size>1)"长期出行" else "单次出行","items" to items,"visibility" to "drivers")) { id -> preview=null; if(onPublished!=null)onPublished(id) else close() }},enabled=!state.busy){Text("确认发布")}},dismissButton={TextButton(onClick={preview=null}){Text("返回修改")}}) }
    if(placeTarget.isNotEmpty())PlaceSearchDialog(state,vm,{value->if(placeTarget=="pickup")pickup=value else dropoff=value;placeTarget=""}){placeTarget=""}
    if(mapTarget.isNotEmpty())MapPicker(state,vm,if(mapTarget=="pickup")pickup else dropoff,{value->if(mapTarget=="pickup")pickup=value else dropoff=value;mapTarget=""}){mapTarget=""}
    if(regionTarget.isNotEmpty())RegionPickerPage(if(regionTarget=="origin")"选择出发区域" else "选择到达区域",state,{value->if(regionTarget=="origin")origin=value else destination=value;regionTarget=""}){regionTarget=""}
    if(saveChoice && editTrip!=null) AlertDialog(onDismissRequest={saveChoice=false},title={Text("保存修改")},text={Text(if(linkedRouteChanged)"已修改关联行程的日期、时段或区域，请选择另外发布。若要覆盖保存，请返回保留原路线与时间，仅修改座位数或备注。" else "覆盖保存会修改这一趟行程；另外发布会保留原行程并按当前内容新建一趟。")},
        confirmButton={Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            TextButton(onClick={saveChoice=false;vm.post("trips",mapOf("date" to date,"time_window" to time.trim(),"origin" to origin.trim(),"destination" to destination.trim(),"capacity" to people.toInt(),"note" to note.trim()),"已另行发布",close)},enabled=!state.busy){Text("另外发布")}
            ActionButton(onClick={saveChoice=false;vm.put("trips/${editTrip.id}",mapOf("date" to date,"time_window" to time.trim(),"origin" to origin.trim(),"destination" to destination.trim(),"capacity" to people.toInt(),"note" to note.trim()),"行程已修改",close)},enabled=!state.busy && !linkedRouteChanged){Text("覆盖保存")}
        }},dismissButton={TextButton(onClick={saveChoice=false}){Text("返回")}})
}

@Composable private fun RegionInput(label:String,value:String,choose:()->Unit) {
    Surface(color=CardSurface,shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Border),modifier=Modifier.fillMaxWidth().clickable(onClick=choose)) {
        Row(Modifier.heightIn(min=RideSpace.searchHeight).padding(RideSpace.card),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
            Column(Modifier.weight(1f)) {Text(label,color=TextSecondary,style=MaterialTheme.typography.labelMedium);Text(value.ifBlank {"请选择"},color=if(value.isBlank())TextSecondary else TextPrimary)}
            Icon(Icons.Outlined.ChevronRight,"选择$label",tint=TextSecondary)
        }
    }
}

@Composable private fun MultiDateCalendar(selected: List<String>, onToggle: (String) -> Unit) {
    val initial = selected.firstOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: rideToday()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(initial).toString()) }
    val month = YearMonth.parse(monthText)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick={monthText=month.minusMonths(1).toString()}) { Icon(Icons.Outlined.ChevronLeft, "上个月") }
            Text("${month.year} 年 ${month.monthValue} 月", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            IconButton(onClick={monthText=month.plusMonths(1).toString()}) { Icon(Icons.Outlined.ChevronRight, "下个月") }
        }
        Row { listOf("一","二","三","四","五","六","日").forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall) } } }
        val offset = month.atDay(1).dayOfWeek.value - 1
        val cells = ((offset + month.lengthOfMonth() + 6) / 7) * 7
        (0 until cells step 7).forEach { start -> Row(Modifier.fillMaxWidth()) {
            (start until start + 7).forEach { index ->
                val day = index - offset + 1
                val date = if (day in 1..month.lengthOfMonth()) month.atDay(day).toString() else ""
                val active = date.isNotEmpty() && date in selected
                Box(Modifier.weight(1f).heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    if (date.isNotEmpty()) Box(Modifier.size(36.dp).background(if(active) Brand else Color.Transparent, CircleShape).clickable { onToggle(date) }, contentAlignment = Alignment.Center) {
                        Text("$day", color = if (active) Color.White else TextPrimary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        } }
    }
}

@Composable fun PlaceSearchDialog(state: RideState, vm: RideViewModel, select: (String) -> Unit, onPlaceSelected: ((cn.hometown.ride.data.Place) -> Unit)? = null, close: () -> Unit) {
    LocationPickerPage(state,vm,allowMap=false,selected={p ->
        if(onPlaceSelected!=null)onPlaceSelected(p) else select(p.savedValue())
    },manual=select,close=close)
}
