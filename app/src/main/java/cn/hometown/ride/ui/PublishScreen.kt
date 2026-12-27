package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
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
import cn.hometown.ride.BuildConfig
import cn.hometown.ride.data.Demand
import cn.hometown.ride.data.Trip
import cn.hometown.ride.data.rideToday

@Composable fun PublishScreen(state: RideState, vm: RideViewModel, close: () -> Unit = {}, editTrip: Trip? = null, editDemand: Demand? = null) {
    val user = state.user ?: return
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }
    val type = if (user.isDriver) 1 else 0
    val editing = editTrip != null || editDemand != null
    var date by rememberSaveable { mutableStateOf(editTrip?.date ?: editDemand?.date ?: rideToday().plusDays(1).toString()) }
    var time by rememberSaveable { mutableStateOf(editTrip?.time_window ?: editDemand?.time_window ?: "下午") }
    var origin by rememberSaveable { mutableStateOf(editTrip?.origin ?: editDemand?.origin ?: "") }
    var destination by rememberSaveable { mutableStateOf(editTrip?.destination ?: editDemand?.destination ?: "") }
    var people by rememberSaveable { mutableStateOf((editTrip?.capacity ?: editDemand?.people ?: if (user.isDriver) 3 else 1).toString()) }
    var pickup by rememberSaveable { mutableStateOf(editDemand?.pickup ?: "") }
    var dropoff by rememberSaveable { mutableStateOf(editDemand?.dropoff ?: "") }
    var note by rememberSaveable { mutableStateOf(editTrip?.note ?: "") }
    var weeks by rememberSaveable { mutableStateOf("1") }
    var roundTrip by rememberSaveable { mutableStateOf(false) }
    var returnDate by rememberSaveable { mutableStateOf(rideToday().plusDays(2).toString()) }
    var returnTime by rememberSaveable { mutableStateOf("下午") }
    var visibility by rememberSaveable { mutableIntStateOf(when (editDemand?.visibility) { "drivers" -> 1; "selected" -> 2; else -> 0 }) }
    var selected by remember { mutableStateOf(editDemand?.selected_drivers?.toSet() ?: emptySet()) }
    var preview by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var placeTarget by remember { mutableStateOf("") }
    var mapTarget by remember { mutableStateOf("") }
    val pageTitle = when {
        editTrip != null -> "编辑行程"
        editDemand != null -> "编辑需求"
        type == 1 -> "发布行程"
        else -> "发布需求"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
        PageBar(pageTitle, { if (step > 0) step-- else close() })
        if (type == 0) LinearProgressIndicator(progress = { (step + 1) / 2f }, modifier = Modifier.fillMaxWidth(), color = Brand, trackColor = BrandSoft)
        Text(if (type == 0 && step == 1) "往返与可见范围" else "路线与时间", style = MaterialTheme.typography.headlineMedium)
        if (user.isAdmin || (type == 1 && !user.canDrive)) {
            EmptyState("发布车主行程需要先通过准入。请到“我的”提交车辆信息，由圈管理员审核。")
        } else {
            if (step == 0) Panel {
                Text("去哪儿", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Field("出发区域（公开展示）", origin, { origin = it })
                Field("到达区域（公开展示）", destination, { destination = it })
                DateField(date, { date = it })
                Field("时间范围，例如下午 / 14:00—16:00", time, { time = it })
                Field(if (type == 0) "同行人数（含自己）" else "可提供座位数（不含驾驶位）", people, { people = it }, numeric = true)
                if (type == 1) RemarkField(note, { note = it })
                if (type == 1 && !editing) Field("每周同一天重复，共几周（1—8）", weeks, { weeks = it }, numeric = true)
            }
            if (step == 1 && type == 0) {
                Panel {
                    Text("具体接送位置", fontWeight = FontWeight.Bold)
                    Text("仅自己及已约好的承接车主可见。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Field("具体上车地点", pickup, { pickup = it })
                    if (BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) TextButton(onClick = { placeTarget = "pickup" }) { Text("搜索上车地点") }
                    if (BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) TextButton(onClick = { mapTarget = "pickup" }) { Text("地图选择上车位置") }
                    Field("具体下车地点", dropoff, { dropoff = it })
                    if (BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) TextButton(onClick = { placeTarget = "dropoff" }) { Text("搜索下车地点") }
                    if (BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) TextButton(onClick = { mapTarget = "dropoff" }) { Text("地图选择下车位置") }
                }
                if (!editing) Panel {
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
            }
            ActionButton(onClick = {
                if (type == 0 && step == 0) { step = 1; return@ActionButton }
                if (type == 1) {
                    val body = mapOf("date" to date, "time_window" to time, "origin" to origin.trim(), "destination" to destination.trim(), "capacity" to people.toInt(), "note" to note)
                    if (editTrip != null) vm.put("trips/${editTrip.id}", body, "行程已修改", onSuccess = close)
                    else {
                        val repeat = weeks.toIntOrNull() ?: 1
                        if (repeat == 1) vm.post("trips", body, "行程已发布", close)
                        else {
                            val items = (0 until repeat).map { week ->
                                mapOf("date" to LocalDate.parse(date).plusWeeks(week.toLong()).toString(), "time_window" to time, "origin" to origin.trim(), "destination" to destination.trim(), "capacity" to people.toInt(), "note" to note)
                            }
                            vm.post("trips/batch", mapOf("items" to items), "已发布 $repeat 趟行程", close)
                        }
                    }
                } else if (editDemand != null) {
                    val body = mapOf<String, Any>("date" to date, "time_window" to time, "origin" to origin.trim(), "destination" to destination.trim(), "people" to people.toInt(), "pickup" to pickup, "dropoff" to dropoff, "visibility" to listOf("all", "drivers", "selected")[visibility], "selected_drivers" to selected.toList())
                    vm.put("demands/${editDemand.id}", body, "需求已修改", onSuccess = close)
                } else {
                    if (roundTrip && (returnDate < date || returnDate > LocalDate.parse(date).plusDays(6).toString())) { vm.message("首周返程需在去程当天至之后 6 天内"); return@ActionButton }
                    preview = (0 until weeks.toInt()).flatMap { week ->
                        val out = mapOf<String, Any>("date" to LocalDate.parse(date).plusWeeks(week.toLong()).toString(), "time_window" to time, "origin" to origin.trim(), "destination" to destination.trim(), "people" to people.toInt(), "pickup" to pickup, "dropoff" to dropoff)
                        if (!roundTrip) listOf(out) else listOf(out, mapOf("date" to LocalDate.parse(returnDate).plusWeeks(week.toLong()).toString(), "time_window" to returnTime, "origin" to destination.trim(), "destination" to origin.trim(), "people" to people.toInt(), "pickup" to dropoff, "dropoff" to pickup))
                    }
                }
            }, enabled = !state.busy && origin.isNotBlank() && destination.isNotBlank() && time.isNotBlank() && people.toIntOrNull() in 1..7 && ((type == 1 && (editTrip != null || weeks.toIntOrNull() in 1..8)) || step == 0 || (editDemand != null && (visibility != 2 || selected.isNotEmpty())) || (type == 0 && editDemand == null && weeks.toIntOrNull() in 1..12 && (visibility != 2 || selected.isNotEmpty()))), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(when {
                    type == 1 && editTrip != null -> "保存修改"
                    type == 1 -> "发布车主行程"
                    step == 0 -> "下一步"
                    editDemand != null -> "保存修改"
                    else -> "核对并发布"
                })
            }
        }
    }
    preview?.let { items -> TaskPage(onDismissRequest = { preview = null }, title = { Text("核对 ${items.size} 次出行") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("每次出行分别约定，已约好的行程不会自动失效。")
            items.forEach { Text("${it["date"]} · ${it["time_window"]}\n${it["origin"]} → ${it["destination"]}") }
        }
    }, confirmButton = { ActionButton(onClick = { vm.post("demands", mapOf("title" to "${origin.trim()}往返计划", "items" to items, "visibility" to listOf("all", "drivers", "selected")[visibility], "selected_drivers" to selected.toList()), "已发布 ${items.size} 次出行", { preview = null; close() }) }, enabled = !state.busy) { Text("确认发布") } }, dismissButton = { TextButton(onClick = { preview = null }) { Text("返回修改") } }) }
    if (placeTarget.isNotEmpty()) PlaceSearchDialog(state, vm, { place -> if (placeTarget == "pickup") pickup = place else dropoff = place; placeTarget = "" }) { placeTarget = "" }
    if (mapTarget.isNotEmpty()) MapPicker({ place -> if (mapTarget == "pickup") pickup = place else dropoff = place; mapTarget = "" }) { mapTarget = "" }
}

@Composable fun PlaceSearchDialog(state: RideState, vm: RideViewModel, select: (String) -> Unit, close: () -> Unit) {
    var keyword by remember { mutableStateOf("") }
    TaskPage(onDismissRequest = close, title = { Text("搜索地点") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("地点名称（含城市更准确）", keyword, { keyword = it })
            ActionButton(onClick = { vm.searchPlaces(keyword) }, enabled = keyword.isNotBlank() && !state.busy) { Text("搜索") }
            state.places.forEach { p -> TextButton(onClick = { select("${p.title} ${p.address} (${p.latitude},${p.longitude})") }) { Text("${p.title}\n${p.address}") } }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("返回") } })
}
