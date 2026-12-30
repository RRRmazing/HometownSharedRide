package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate

@Composable fun OfflineDialog(trip: Trip, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var people by rememberSaveable { mutableStateOf("1") }
    var note by rememberSaveable { mutableStateOf("") }
    var pickup by rememberSaveable {mutableStateOf("")}
    var dropoff by rememberSaveable {mutableStateOf("")}
    var placeTarget by remember {mutableStateOf("")}
    TaskPage(onDismissRequest = close, title = { Text("手动添加乘客") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("电话或微信约好的乘客可直接登记，登记后立即计入座位。手机号选填：填写后会自动关联已有申请，避免重复扣座。", color = TextSecondary)
            Field("乘客称呼", name, { name = it })
            Field("乘坐人数", people, { people = it }, numeric = true)
            Field("备注（选填，只给自己记）", note, { note = it.take(200) }, lines = 2)
            Field("乘客手机号（选填）", phone, { phone = it.filter { c -> c.isDigit() }.take(11) }, numeric = true)
            TextButton(onClick={placeTarget="pickup"}) {Text(if(pickup.isBlank())"选择上车地点（选填）"else"上车：${savedPlaceTitle(pickup)}")}
            TextButton(onClick={placeTarget="dropoff"}) {Text(if(dropoff.isBlank())"选择下车地点（选填）"else"下车：${savedPlaceTitle(dropoff)}")}
        }
    }, confirmButton = { ActionButton(onClick = { vm.post("trips/${trip.id}/offline", mapOf("name" to name.trim(), "phone" to phone, "people" to people.toInt(), "note" to note.trim(),"pickup" to pickup,"dropoff" to dropoff), "已登记，座位与乘客名单已更新", close) }, enabled = !state.busy && name.isNotBlank() && (phone.isBlank() || phone.length == 11) && people.toIntOrNull() in 1..7) { Text("登记已约好") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
    if(placeTarget.isNotBlank())LocationPickerPage(state,vm,title=if(placeTarget=="pickup")"选择上车地点"else"选择下车地点",selected={p->if(placeTarget=="pickup")pickup=p.savedValue()else dropoff=p.savedValue();placeTarget=""},manual={value->if(placeTarget=="pickup")pickup=value else dropoff=value;placeTarget=""},close={placeTarget=""})
}

@Composable fun TransferDialog(a: Agreement, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var query by rememberSaveable(a.id) {mutableStateOf("")}
    var driverId by rememberSaveable(a.id) {mutableStateOf<Int?>(null)}
    var tripId by rememberSaveable(a.id) {mutableStateOf<Int?>(null)}
    var note by rememberSaveable(a.id) {mutableStateOf("")}
    val known=state.acquaintances.filter {it.status=="accepted"}.map {it.user_id}.toSet()
    val drivers=state.drivers.filter {it.id in known && it.id!=a.driver_id && it.name.contains(query.trim(),ignoreCase=true)}
    val candidates=state.trips.filter {it.driver_id in known && it.driver_id!=a.driver_id && it.date==a.date && it.status=="open" && it.remaining>=a.people}
    val chosen=candidates.filter {it.driver_id==driverId}
    LaunchedEffect(candidates.map {it.id},driverId) {
        if(chosen.none {it.id==tripId})tripId=chosen.singleOrNull()?.id
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar("移交乘客",close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            Text("${a.passenger_name} · ${a.date} · ${a.people} 人",style=MaterialTheme.typography.titleMedium)
            OutlinedTextField(query,{query=it;driverId=null;tripId=null},label={Text("搜索熟悉车主的名字")},singleLine=true,modifier=Modifier.fillMaxWidth().height(RideSpace.searchHeight),shape=MaterialTheme.shapes.small)
            LazyColumn(Modifier.fillMaxWidth().height(RideSpace.transferListHeight),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                if(drivers.isEmpty())item {Text(if(known.isEmpty())"暂无已认证的熟悉车主，请先在车主公开主页申请熟人认证"else"没有找到这位熟悉车主",color=TextSecondary)}
                items(drivers,key={it.id}) {d->
                    val available=candidates.filter {it.driver_id==d.id}
                    Surface(color=if(driverId==d.id)BrandSoft else CardSurface,shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth().clickable(enabled=available.isNotEmpty()) {driverId=d.id;tripId=available.singleOrNull()?.id}) {
                        Row(Modifier.padding(RideSpace.card),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                            RadioButton(driverId==d.id,{driverId=d.id;tripId=available.singleOrNull()?.id},enabled=available.isNotEmpty())
                            Column {Text("【${d.name}】",fontWeight=FontWeight.SemiBold);Text(if(available.isEmpty())"当天暂无余座足够的出行计划"else"${available.size} 趟可接计划",color=TextSecondary,style=MaterialTheme.typography.bodySmall)}
                        }
                    }
                }
            }
            chosen.forEach {t->Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(tripId==t.id,{tripId=t.id})
                Column {Text(t.time_window);Text("${t.origin} → ${t.destination} · 余 ${t.remaining} 座",color=TextSecondary)}
            }}
            OutlinedTextField(note,{note=limitedCharacters(it,50)},label={Text("移交备注（选填，最多50字）")},supportingText={Text("${note.codePointCount(0,note.length)}/50")},minLines=2,maxLines=3,modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.small)
            Text("尝试移交之前，应先与那位车主沟通商量妥当",color=TextSecondary)
            Text("对方接受移交之前，订单仍然锁定属于你",color=TextSecondary)
        }
        ActionButton(onClick={tripId?.let {vm.post("agreements/${a.id}/transfer",mapOf("target_trip_id" to it,"note" to note.trim()),"乘客移交申请已发送，原订单继续有效",close)}},enabled=!state.busy && chosen.any {it.id==tripId},modifier=Modifier.fillMaxWidth().padding(RideSpace.page)) {Text("发送订单乘客移交申请")}
    }
}
