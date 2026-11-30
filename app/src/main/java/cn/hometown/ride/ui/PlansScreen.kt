package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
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

@Composable fun PlansScreen(state: RideState, vm: RideViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var offline by remember { mutableStateOf<Trip?>(null) }
    var arrangement by remember { mutableStateOf<Agreement?>(null) }
    var transfer by remember { mutableStateOf<Agreement?>(null) }
    var confirmation by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val context = LocalContext.current
    val user = state.user ?: return
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SectionTitle(if (user.isDriver) "车主管理" else "我的安排", "约好了就记下来，接人时间可以稍后再补") }
        item { Choices(if (user.isDriver) listOf("乘客名单", "行程与余座", "接替请求") else listOf("乘车约定", "我的需求"), tab) { tab = it } }
        item { TextButton(onClick = vm::refresh, enabled = !state.busy) { Text("刷新安排") } }
        if (tab == 0) {
            if (state.agreements.isEmpty()) item { EmptyState("还没有乘车约定。先去“出行”看看顺路信息吧。") }
            items(state.agreements, key = { it.id }) { a ->
                val isDriver = a.driver_id == user.id
                val canConfirm = a.status == "pending" && (if (a.source == "driver_offer") !isDriver else isDriver)
                Panel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Tag(statusText(a.status)); Text("约定 #${a.id}", color = Muted, style = MaterialTheme.typography.labelMedium) }
                    Text("${a.date} · ${a.time_window}", fontWeight = FontWeight.SemiBold)
                    RouteLine(a.origin, a.destination)
                    Text(if (isDriver) "乘客 ${a.passenger_name} · ${a.people} 人" else "车主 ${a.driver_name} · ${a.people} 人")
                    if (a.status == "pending") Text(if (a.source == "driver_offer") "车主愿意承接，等待乘客同意；暂不占座。" else "等待车主确认，申请暂不占座。", style = MaterialTheme.typography.bodySmall, color = Muted)
                    if (a.status == "confirmed" || a.status == "completed") {
                        Text("接人时间：${a.pickup_time.ifBlank { "待补充，已约好的承诺仍然有效" }}", color = Pine)
                        if (a.pickup.isNotBlank()) Text("上车：${a.pickup}")
                        if (a.dropoff.isNotBlank()) Text("下车：${a.dropoff}")
                        if (a.note.isNotBlank()) Text(a.note, color = Muted)
                        if (a.contact_phone.isNotBlank()) OutlinedButton(onClick = { dial(context, a.contact_phone) }) { Text("电话联系 · ${a.contact_phone}") }
                    }
                    if (canConfirm) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { confirmation = "确认后建立乘车约定，并计入 ${a.people} 个座位。" to { vm.post("agreements/${a.id}/confirm", success = "已约好，接人时间可以稍后补充") } }, enabled = !state.busy) { Text(if (isDriver) "可以接" else "同意乘坐") }
                        OutlinedButton(onClick = { vm.post("agreements/${a.id}/reject", success = "已告知对方无法承接") }, enabled = !state.busy) { Text(if (isDriver) "无法接" else "不合适") }
                    }
                    if (a.status == "confirmed" && isDriver) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { arrangement = a }, enabled = !state.busy) { Text("补充接人安排") }
                            TextButton(onClick = { transfer = a }, enabled = !state.busy) { Text("交由车主接替") }
                        }
                        if (a.date <= rideToday().toString()) TextButton(onClick = { confirmation = "确认这次乘车已经完成？" to { vm.post("agreements/${a.id}/complete", success = "乘车已完成") } }, enabled = !state.busy) { Text("完成乘车") }
                    }
                    if (a.status in listOf("pending", "confirmed")) TextButton(onClick = { confirmation = "取消仅影响这一次出行。已确认的座位会释放，相关乘客需求恢复找车。" to { vm.post("agreements/${a.id}/cancel", success = "已取消并通知对方") } }, enabled = !state.busy) { Text("取消这次约定", color = MaterialTheme.colorScheme.error) }
                }
            }
        } else if (tab == 1) {
            items(state.interests, key = { "interest${it.id}" }) { interest -> Panel {
                Tag("承接意向 · 尚未约好")
                Text("${interest.date} · ${interest.driver_name}")
                RouteLine(interest.origin, interest.destination)
                Text("需求 #${interest.occurrence_id} · ${statusText(interest.status)}；意向不独占需求、不计入座位。", color = Muted, style = MaterialTheme.typography.bodySmall)
                if (interest.driver_id == user.id) TextButton(onClick = { vm.post("interests/${interest.id}/withdraw", success = "意向已撤回") }, enabled = !state.busy) { Text("撤回意向") }
            } }
            if (state.myTrips.isEmpty() && state.myDemands.isEmpty()) item { EmptyState("还没有发布过出行信息。") }
            items(state.myTrips, key = { "trip${it.id}" }) { t -> Panel {
                Tag("车主行程 #${t.id} · ${statusText(t.status)}")
                Text("${t.date} · ${t.time_window}")
                RouteLine(t.origin, t.destination)
                Text("已约 ${t.reserved} 人 / 可载 ${t.capacity} 人 · 余 ${t.remaining} 座", color = Pine, fontWeight = FontWeight.Bold)
                if (t.status != "cancelled") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { offline = t }, enabled = !state.busy) { Text("补记电话约车") }
                        TextButton(onClick = { vm.post("trips/${t.id}/status/${if (t.status == "open") "paused" else "open"}", success = "行程接单状态已更新") }, enabled = !state.busy) { Text(if (t.status == "open") "暂停新申请" else "恢复新申请") }
                    }
                    TextButton(onClick = { confirmation = "取消该趟行程会取消其待处理申请与已约乘客，释放座位并通知相关乘客。" to { vm.post("trips/${t.id}/status/cancelled", success = "行程已取消，受影响需求恢复找车") } }, enabled = !state.busy) { Text("取消整趟行程", color = MaterialTheme.colorScheme.error) }
                }
            } }
            items(if (user.isPassenger) state.myDemands else emptyList(), key = { "demand${it.id}" }) { d -> Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Tag("需求 #${d.id}"); Tag(statusText(d.status)) }
                Text("${d.date} · ${d.time_window} · ${d.people} 人")
                RouteLine(d.origin, d.destination)
                Text("计划 #${d.group_id} · ${when(d.visibility) { "drivers" -> "仅车主可见"; "selected" -> "指定车主可见"; else -> "圈内成员可见" }}", color = Muted, style = MaterialTheme.typography.bodySmall)
                if (d.status in listOf("open", "matched")) TextButton(onClick = { confirmation = "仅取消 ${d.date} 这一次需求，同组其他日期保留。" to { vm.post("demands/${d.id}/cancel", success = "已取消本次需求") } }, enabled = !state.busy) { Text("取消这一次", color = MaterialTheme.colorScheme.error) }
            } }
        } else {
            if (state.transfers.isEmpty()) item { EmptyState("暂无接替请求。原车主提出后，接替车主确认才会变更名单和座位。") }
            items(state.transfers, key = { it.id }) { tr -> Panel {
                Tag(statusText(tr.status))
                Text("${tr.date} · ${tr.people} 人 · 约定 #${tr.agreement_id}")
                RouteLine(tr.origin, tr.destination)
                Text(tr.note.ifBlank { "请联系原车主核对接人安排" })
                if (tr.status == "pending" && tr.target_driver_id == user.id) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { confirmation = "确认后乘客转入你的行程，相关座位同步更新，并通知乘客。" to { vm.post("transfers/${tr.id}/accept", success = "已接替，乘客名单和座位已同步") } }, enabled = !state.busy) { Text("确认接替") }
                    OutlinedButton(onClick = { vm.post("transfers/${tr.id}/reject", success = "已告知无法接替，原安排继续有效") }, enabled = !state.busy) { Text("无法接替") }
                }
            } }
        }
    }
    offline?.let { t -> OfflineDialog(t, state, vm) { offline = null } }
    arrangement?.let { a -> ArrangementDialog(a, state, vm) { arrangement = null } }
    transfer?.let { a -> TransferDialog(a, state, vm) { transfer = null } }
    confirmation?.let { (text, action) -> ConfirmDialog("核对安排", text, { confirmation = null }, action) }
}

@Composable private fun OfflineDialog(trip: Trip, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var people by remember { mutableStateOf("1") }
    var pickup by remember { mutableStateOf("") }
    var dropoff by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close, title = { Text("补记电话 / 微信约车") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("你已答应载对方，登记后立即计入座位。手机号用于关联已有申请，同一乘客不会重复扣座。", color = Muted)
            Field("乘客称呼", name, { name = it })
            Field("乘客手机号", phone, { phone = it.take(11) }, numeric = true)
            Field("乘坐人数", people, { people = it }, numeric = true)
            Field("上车地点（可后补）", pickup, { pickup = it })
            Field("下车地点（可后补）", dropoff, { dropoff = it })
        }
    }, confirmButton = { TextButton(onClick = { vm.post("trips/${trip.id}/offline", mapOf("name" to name, "phone" to phone, "people" to people.toInt(), "pickup" to pickup, "dropoff" to dropoff), "已登记，座位与乘客名单已更新"); close() }, enabled = !state.busy && name.isNotBlank() && phone.length == 11 && people.toIntOrNull() in 1..7) { Text("登记已约好") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}

@Composable private fun ArrangementDialog(a: Agreement, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var time by remember { mutableStateOf(a.pickup_time) }
    var pickup by remember { mutableStateOf(a.pickup) }
    var dropoff by remember { mutableStateOf(a.dropoff) }
    var note by remember { mutableStateOf(a.note) }
    AlertDialog(onDismissRequest = close, title = { Text("补充接人安排") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("具体接人时间", time, { time = it })
            Field("上车地点", pickup, { pickup = it })
            Field("下车地点", dropoff, { dropoff = it })
            Field("补充说明 / 途中换车安排", note, { note = it }, lines = 3)
            Text("保存后会通知乘客。", color = Muted)
        }
    }, confirmButton = { TextButton(onClick = { vm.put("agreements/${a.id}/arrangement", mapOf("pickup_time" to time, "pickup" to pickup, "dropoff" to dropoff, "note" to note)); close() }, enabled = !state.busy) { Text("保存并通知") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}

@Composable private fun TransferDialog(a: Agreement, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var note by remember { mutableStateOf("") }
    val candidates = state.trips.filter { it.driver_id != a.driver_id && it.date == a.date && it.status == "open" && it.remaining >= a.people }
    AlertDialog(onDismissRequest = close, title = { Text("选择接替行程") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("对方车主确认前，原约定继续有效。变更后通知乘客。", color = Muted)
            Field("接替说明", note, { note = it }, lines = 2)
            if (candidates.isEmpty()) Text("暂无同日且余座足够的其他行程。")
            candidates.forEach { t -> OutlinedButton(onClick = { vm.post("agreements/${a.id}/transfer", mapOf("target_trip_id" to t.id, "note" to note), "已发出接替请求"); close() }, enabled = !state.busy) { Text("${t.driver_name} · ${t.origin} → ${t.destination}") } }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("返回") } })
}
