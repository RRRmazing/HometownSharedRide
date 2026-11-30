package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import cn.hometown.ride.data.rideToday

@Composable fun PublishScreen(state: RideState, vm: RideViewModel) {
    val user = state.user ?: return
    val type = if (user.isDriver) 1 else 0
    var date by rememberSaveable { mutableStateOf(rideToday().plusDays(1).toString()) }
    var time by rememberSaveable { mutableStateOf("下午") }
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var people by rememberSaveable { mutableStateOf(if (user.isDriver) "3" else "1") }
    var pickup by rememberSaveable { mutableStateOf("") }
    var dropoff by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var weeks by rememberSaveable { mutableStateOf("1") }
    var roundTrip by rememberSaveable { mutableStateOf(false) }
    var returnDate by rememberSaveable { mutableStateOf(rideToday().plusDays(2).toString()) }
    var returnTime by rememberSaveable { mutableStateOf("下午") }
    var visibility by rememberSaveable { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(setOf<Int>()) }
    var preview by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var placeTarget by remember { mutableStateOf("") }
    var mapTarget by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
        SectionTitle(if (user.isDriver) "发布车主行程" else "发布乘车需求", "一次发布，清楚安排每一程")
        if (user.isAdmin || (type == 1 && !user.canDrive)) {
            EmptyState("发布车主行程需要先通过准入。请到“我的”提交车辆信息，由圈管理员审核。")
        } else {
            Panel {
                Text("去哪儿", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Field("出发区域（公开展示）", origin, { origin = it })
                Field("到达区域（公开展示）", destination, { destination = it })
                DateField(date, { date = it })
                Field("时间范围，例如下午 / 14:00—16:00", time, { time = it })
                Field(if (type == 0) "同行人数（含自己）" else "可提供座位数（不含驾驶位）", people, { people = it }, numeric = true)
            }
            if (type == 0) {
                Panel {
                    Text("具体接送位置", fontWeight = FontWeight.Bold)
                    Text("仅自己及已约好的承接车主可见。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Field("具体上车地点", pickup, { pickup = it })
                    TextButton(onClick = { placeTarget = "pickup" }) { Text("搜索上车地点") }
                    TextButton(onClick = { mapTarget = "pickup" }) { Text("地图选择上车位置") }
                    Field("具体下车地点", dropoff, { dropoff = it })
                    TextButton(onClick = { placeTarget = "dropoff" }) { Text("搜索下车地点") }
                    TextButton(onClick = { mapTarget = "dropoff" }) { Text("地图选择下车位置") }
                }
                Panel {
                    Text("往返与定期出行", fontWeight = FontWeight.Bold)
                    Field("每周同一天出行，共几周（1—12）", weeks, { weeks = it }, numeric = true)
                    Row { Switch(roundTrip, { roundTrip = it }); Text("包含返程", Modifier.padding(12.dp)) }
                    if (roundTrip) { DateField(returnDate, { returnDate = it }, "首周返程日期"); Field("返程时间范围", returnTime, { returnTime = it }) }
                    Text("发布后，每个日期可以分别承接和取消。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Panel {
                    Text("谁可以看见", fontWeight = FontWeight.Bold)
                    Choices(listOf("圈内成员", "仅车主", "指定车主"), visibility) { visibility = it }
                    if (visibility == 2) {
                        if (state.drivers.isEmpty()) Text("暂无已通过准入的车主")
                        state.drivers.filter { it.id != state.user?.id }.forEach { user ->
                            Row { Checkbox(user.id in selected, { selected = if (it) selected + user.id else selected - user.id }); Text(user.name, Modifier.padding(top = 12.dp)) }
                        }
                    }
                }
            } else Panel { Field("行程说明（行李、沿途区域等）", note, { note = it }, lines = 3) }
            ActionButton(onClick = {
                if (type == 1) vm.post("trips", mapOf("date" to date, "time_window" to time, "origin" to origin.trim(), "destination" to destination.trim(), "capacity" to people.toInt(), "note" to note), "行程已发布")
                else {
                    if (roundTrip && (returnDate < date || returnDate > LocalDate.parse(date).plusDays(6).toString())) { vm.message("首周返程需在去程当天至之后 6 天内"); return@ActionButton }
                    preview = (0 until weeks.toInt()).flatMap { week ->
                        val out = mapOf<String, Any>("date" to LocalDate.parse(date).plusWeeks(week.toLong()).toString(), "time_window" to time, "origin" to origin.trim(), "destination" to destination.trim(), "people" to people.toInt(), "pickup" to pickup, "dropoff" to dropoff)
                        if (!roundTrip) listOf(out) else listOf(out, mapOf("date" to LocalDate.parse(returnDate).plusWeeks(week.toLong()).toString(), "time_window" to returnTime, "origin" to destination.trim(), "destination" to origin.trim(), "people" to people.toInt(), "pickup" to dropoff, "dropoff" to pickup))
                    }
                }
            }, enabled = !state.busy && origin.isNotBlank() && destination.isNotBlank() && time.isNotBlank() && people.toIntOrNull() in 1..7 && (type == 1 || (weeks.toIntOrNull() in 1..12 && (visibility != 2 || selected.isNotEmpty()))), modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(if (type == 0) "核对并发布" else "发布车主行程") }
        }
    }
    preview?.let { items -> AlertDialog(onDismissRequest = { preview = null }, title = { Text("核对 ${items.size} 次出行") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("每次出行分别约定，已约好的行程不会自动失效。")
            items.forEach { Text("${it["date"]} · ${it["time_window"]}\n${it["origin"]} → ${it["destination"]}") }
        }
    }, confirmButton = { TextButton(onClick = { vm.post("demands", mapOf("title" to "${origin.trim()}往返计划", "items" to items, "visibility" to listOf("all", "drivers", "selected")[visibility], "selected_drivers" to selected.toList()), "已发布 ${items.size} 次出行，可分别寻找车主"); preview = null }, enabled = !state.busy) { Text("确认发布") } }, dismissButton = { TextButton(onClick = { preview = null }) { Text("返回修改") } }) }
    if (placeTarget.isNotEmpty()) PlaceSearchDialog(state, vm, { place -> if (placeTarget == "pickup") pickup = place else dropoff = place; placeTarget = "" }) { placeTarget = "" }
    if (mapTarget.isNotEmpty()) MapPicker({ place -> if (mapTarget == "pickup") pickup = place else dropoff = place; mapTarget = "" }) { mapTarget = "" }
}

@Composable fun PlaceSearchDialog(state: RideState, vm: RideViewModel, select: (String) -> Unit, close: () -> Unit) {
    var keyword by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close, title = { Text("搜索地点") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("地点名称（含城市更准确）", keyword, { keyword = it })
            ActionButton(onClick = { vm.searchPlaces(keyword) }, enabled = keyword.isNotBlank() && !state.busy) { Text("搜索") }
            Text("需由服务端配置腾讯地图 Key；未配置时可直接填写地址。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            state.places.forEach { p -> TextButton(onClick = { select("${p.title} ${p.address} (${p.latitude},${p.longitude})") }) { Text("${p.title}\n${p.address}") } }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("返回") } })
}
