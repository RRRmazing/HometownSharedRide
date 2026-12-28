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

@Composable fun OfflineDialog(trip: Trip, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var people by rememberSaveable { mutableStateOf("1") }
    var pickup by rememberSaveable { mutableStateOf("") }
    var dropoff by rememberSaveable { mutableStateOf("") }
    TaskPage(onDismissRequest = close, title = { Text("补记电话 / 微信约车") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("你已答应载对方，登记后立即计入座位。手机号用于关联已有申请，同一乘客不会重复扣座。", color = TextSecondary)
            Field("乘客称呼", name, { name = it })
            Field("乘客手机号", phone, { phone = it.take(11) }, numeric = true)
            Field("乘坐人数", people, { people = it }, numeric = true)
            Field("上车地点（可后补）", pickup, { pickup = it })
            Field("下车地点（可后补）", dropoff, { dropoff = it })
        }
    }, confirmButton = { ActionButton(onClick = { vm.post("trips/${trip.id}/offline", mapOf("name" to name, "phone" to phone, "people" to people.toInt(), "pickup" to pickup, "dropoff" to dropoff), "已登记，座位与乘客名单已更新", close) }, enabled = !state.busy && name.isNotBlank() && phone.length == 11 && people.toIntOrNull() in 1..7) { Text("登记已约好") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}

@Composable fun ArrangementDialog(a: Agreement, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var time by rememberSaveable { mutableStateOf(a.pickup_time) }
    var pickup by rememberSaveable { mutableStateOf(a.pickup) }
    var dropoff by rememberSaveable { mutableStateOf(a.dropoff) }
    var note by rememberSaveable { mutableStateOf(a.note) }
    TaskPage(onDismissRequest = close, title = { Text("补充接人安排") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("具体接人时间", time, { time = it })
            Field("上车地点", cn.hometown.ride.data.displayPlace(pickup), { pickup = it })
            Field("下车地点", cn.hometown.ride.data.displayPlace(dropoff), { dropoff = it })
            Field("补充说明 / 途中换车安排", note, { note = it }, lines = 3)
            Text("保存后会通知乘客。", color = TextSecondary)
        }
    }, confirmButton = { ActionButton(onClick = { vm.put("agreements/${a.id}/arrangement", mapOf("pickup_time" to time, "pickup" to pickup, "dropoff" to dropoff, "note" to note), onSuccess = close) }, enabled = !state.busy) { Text("保存并通知") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}

@Composable fun TransferDialog(a: Agreement, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    val candidates = state.trips.filter { it.driver_id != a.driver_id && it.date == a.date && it.status == "open" && it.remaining >= a.people }
    TaskPage(onDismissRequest = close, title = { Text("选择接替行程") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("对方车主确认前，原约定继续有效。变更后通知乘客。", color = TextSecondary)
            Field("接替说明", note, { note = it }, lines = 2)
            if (candidates.isEmpty()) Text("暂无同日且余座足够的其他行程。")
            candidates.forEach { t -> SecondaryButton(onClick = { vm.post("agreements/${a.id}/transfer", mapOf("target_trip_id" to t.id, "note" to note), "已发出接替请求", close) }, enabled = !state.busy) { Text("${t.driver_name} · ${t.origin} → ${t.destination}") } }
        }
    }, confirmButton = { ActionButton(onClick = close) { Text("返回") } })
}
