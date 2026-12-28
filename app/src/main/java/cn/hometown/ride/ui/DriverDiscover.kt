package cn.hometown.ride.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.delay

@Composable fun DriversScreen(state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var favoritesFirst by rememberSaveable { mutableStateOf(false) }
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(q, day, favoritesFirst) {
        if (requested) delay(300)
        requested = true
        vm.discoverDrivers(q.trim(), day, favoritesFirst)
    }
    Column(Modifier.fillMaxSize()) {
        PageBar("找车主", back, action = {
            IconButton(onClick = { vm.discoverDrivers(q.trim(), day, favoritesFirst) }, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新车主") }
        })
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("搜索车主姓名或车辆") }, singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) }, shape = MaterialTheme.shapes.small)
            ClearableDriverDate(day) { day = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = favoritesFirst, onClick = { favoritesFirst = !favoritesFirst }, label = { Text("红心车主优先") })
                Spacer(Modifier.weight(1f))
                Text("按活跃度排序", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.busy && state.discoverDrivers.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (state.discoverDrivers.isEmpty()) item { EmptyState("没有符合条件的车主") }
                items(state.discoverDrivers, key = { it.id }) { d ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { open("driver/${d.id}") }.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CommunityAvatar(d.name, size = 36.dp)
                                Text(d.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(d.vehicle.ifBlank { "暂无车辆说明" }, color = TextSecondary)
                            Text("活跃度 ${d.activity.toInt()} · 未来可约 ${d.upcoming_open_trips} 班" + if (d.next_trip_date.isNotBlank()) " · 最近 ${d.next_trip_date}" else "", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { vm.favoriteDriver(d.id, d.favorite, q.trim(), day, favoritesFirst) }, enabled = !state.busy) {
                            Icon(if (d.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (d.favorite) "取消红心" else "标记红心", tint = if (d.favorite) Color(0xFFD9534F) else TextSecondary)
                        }
                    }
                    HorizontalDivider(color = Border)
                }
            }
        }
    }
}

@Composable fun DriverScheduleScreen(driverId: Int, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var futureInquiry by remember {mutableStateOf(false)}
    var requested by remember(driverId) { mutableStateOf(false) }
    var pushTrip by remember { mutableStateOf<Trip?>(null) }
    LaunchedEffect(driverId, state.busy) {
        if (!state.busy && !requested) { requested = true; vm.driverSchedule(driverId) }
    }
    val schedule = state.driverSchedule?.takeIf { it.driver.id == driverId }
    Column(Modifier.fillMaxSize()) {
        PageBar(schedule?.driver?.name ?: "车主行程", back, action = {
            IconButton(onClick = { vm.driverSchedule(driverId) }, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新车主行程") }
        })
        if (schedule == null) {
            if (state.busy) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else {
                EmptyState("车主行程暂未载入")
                TextButton(onClick = { vm.driverSchedule(driverId) }) { Text("重新读取") }
            }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CommunityAvatar(schedule.driver.name, size = 48.dp)
                        Column { Text(schedule.driver.name, style = MaterialTheme.typography.headlineSmall); Text(schedule.driver.vehicle.ifBlank { "暂无车辆说明" }, color = TextSecondary) }
                    }
                    Text("活跃度 ${schedule.activity.toInt()} · 近30天约成 ${schedule.recent_agreements} · 近90天完成 ${schedule.completed_agreements} · 未来30天可约 ${schedule.upcoming_open_trips} 班", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider(color = Border)
                if (schedule.trips.isEmpty()) EmptyState("车主暂无未来公开行程")
                schedule.trips.forEach { t ->
                    val eligible = state.myDemands.filter { !it.date_flexible && it.status == "open" && it.date == t.date }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${t.date} · ${t.time_window}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Tag(if (t.status == "paused") "暂停接单" else "余 ${t.remaining} 座", if (t.status == "paused") TextSecondary else Success)
                        }
                        Text("${t.origin} → ${t.destination}", style = MaterialTheme.typography.bodyLarge)
                        if (t.note.isNotBlank()) Text(t.note, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        if (t.status == "open" && eligible.isNotEmpty()) {
                            TextButton(onClick = { pushTrip = t }, enabled = !state.busy) { Text("推送我的需求") }
                        } else if (t.status == "open") {
                            Text("这一天你还没有开放需求", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider(color = Border)
                }
            }
        }
        if(state.user?.isPassenger==true)TextButton(onClick={futureInquiry=true},enabled=!state.busy,modifier=Modifier.fillMaxWidth()) {Text("询问未来安排")}
    }
    if(futureInquiry)FutureInquiryDialog(driverId,state,vm) {futureInquiry=false}
    pushTrip?.let { trip ->
        PushDemandDialog(trip, state.myDemands.filter { !it.date_flexible && it.status == "open" && it.date == trip.date }, state, vm) { pushTrip = null }
    }
}

@Composable private fun PushDemandDialog(trip: Trip, demands: List<Demand>, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var selectedId by remember { mutableStateOf(demands.firstOrNull()?.id) }
    var share by remember {mutableStateOf(false)}
    TaskPage(onDismissRequest = close, title = { Text("推送我的需求") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("推送给 ${trip.driver_name} · ${trip.date} ${trip.time_window}")
            Text("${trip.origin} → ${trip.destination} · 余 ${trip.remaining} 座", color = TextSecondary)
            demands.forEach { d ->
                Row(Modifier.fillMaxWidth().clickable { selectedId = d.id }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedId == d.id, onClick = { selectedId = d.id })
                    Column(Modifier.weight(1f)) {
                        Text("${d.origin} → ${d.destination}")
                        Text("${d.date} ${d.time_window} · ${d.people} 人", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text("车主报价后由你决定；双方约好前不占座。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Row {Checkbox(share,{share=it});Text("确认联系号码 ${state.user?.phone.orEmpty()}，向该车主开放",Modifier.padding(top=12.dp))}
        }
    }, confirmButton = {
        ActionButton(onClick = { selectedId?.let { vm.post("trips/${trip.id}/push-requests", mapOf("occurrence_id" to it,"share_contact" to true), "已推送给车主，等待报价", close) } }, enabled = !state.busy && selectedId != null && share) { Text("推送需求") }
    }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}

@Composable private fun ClearableDriverDate(day: String, setDay: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Surface(shape = MaterialTheme.shapes.small, border = androidx.compose.foundation.BorderStroke(1.dp, Border), color = CardSurface) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                val date = runCatching { java.time.LocalDate.parse(day) }.getOrDefault(rideToday().plusDays(1))
                android.app.DatePickerDialog(context, { _, y, m, d -> setDay(java.time.LocalDate.of(y,m+1,d).toString()) }, date.year,date.monthValue-1,date.dayOfMonth).apply { datePicker.minDate=System.currentTimeMillis()-1000; show() }
            }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Icon(Icons.Outlined.DateRange, null)
                Text(if (day.isBlank()) "不限" else day, Modifier.weight(1f))
            }
            androidx.compose.animation.AnimatedVisibility(day.isNotBlank(), enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(), exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut()) {
                IconButton(onClick = { setDay("") }, modifier = Modifier.semantics { contentDescription = "清除日期" }) {
                    Text("×", fontWeight = FontWeight.Black, fontSize = 30.sp, color = Brand)
                }
            }
        }
    }
}
