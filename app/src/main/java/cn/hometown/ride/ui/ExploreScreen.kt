package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate

@Composable fun ExploreScreen(state: RideState, vm: RideViewModel) {
    val user = state.user ?: return
    var mode by rememberSaveable { mutableIntStateOf(if (user.isDriver) 1 else 0) }
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var filters by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Trip?>(null) }
    var demand by remember { mutableStateOf<Demand?>(null) }
    val trips = state.trips.filter { (date.isEmpty() || it.date == date) && it.origin.contains(origin) && it.destination.contains(destination) }
    val demands = state.demands.filter { (date.isEmpty() || it.date == date) && it.origin.contains(origin) && it.destination.contains(destination) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CommunityAvatar("乡", size = 42.dp)
                Column(Modifier.weight(1f)) {
                    Text("家乡顺风车", style = MaterialTheme.typography.titleLarge)
                    Text("河源老乡圈 · 顺路同行", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新列表", tint = Brand) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().background(BrandSoft, MaterialTheme.shapes.small).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Route, null, Modifier.size(18.dp), tint = Brand)
                Text("河源 ⇄ 广州", style = MaterialTheme.typography.labelLarge, color = Brand)
                Text("和同乡一起，安心出发", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.weight(1f))
            }
        }
        item {
            if (user.isDriver) Choices(listOf("车主行程", "找乘客"), mode) { mode = it }
            else SectionTitle("找顺风车", "查看顺路行程，或发布自己的乘车需求")
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (mode == 0) "顺路行程 · ${trips.size}" else "乘客需求 · ${demands.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = { filters = !filters }) { Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp)); Text("筛选") }
            }
            if (filters) Panel {
                Field("出发区域", origin, { origin = it })
                Field("到达区域", destination, { destination = it })
                DateField(date.ifBlank { rideToday().plusDays(1).toString() }, { date = it })
                TextButton(onClick = { date = ""; origin = ""; destination = "" }) { Text("清除筛选") }
            }
        }
        if (mode == 0) {
            if (trips.isEmpty()) item { EmptyState("还没有合适的行程。可以先发布出行需求，让顺路车主找到你。") }
            items(trips, key = { it.id }) { trip ->
                Panel {
                    WrapRow {
                        Text(trip.date, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Tag(if (trip.status == "paused") "暂不接申请" else "余 ${trip.remaining} 座", if (trip.status == "paused") Attention else if (trip.remaining == 0) TextSecondary else Success)
                    }
                    Text(trip.time_window, style = MaterialTheme.typography.titleMedium, color = Brand)
                    RouteLine(trip.origin, trip.destination)
                    HorizontalDivider(color = Border)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.profile(trip.driver_id) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                            CommunityAvatar(trip.driver_name, size = 32.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(trip.driver_name, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Text("车主主页 · 认识依据", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                        ActionButton(onClick = { selected = trip }, enabled = !state.busy) { Text(if (!user.isPassenger) "查看行程" else "查看 / 申请") }
                    }
                    Text("座位更新 ${displayTime(trip.updated_at)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        } else {
            if (demands.isEmpty()) item { EmptyState("暂无可见需求。私密需求仅向指定范围展示。") }
            items(demands, key = { it.id }) { item -> Panel {
                WrapRow { Tag(item.date, TextSecondary); Tag("${item.people} 人", Brand); Text(item.time_window, color = TextSecondary, style = MaterialTheme.typography.bodyMedium) }
                RouteLine(item.origin, item.destination)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { CommunityAvatar(item.passenger_name, size = 28.dp); Text("${item.passenger_name} · 计划 #${item.group_id}", color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
                if (state.user?.canDrive == true && item.owner_id != state.user.id) ActionButton(onClick = { demand = item }, enabled = !state.busy) { Text("选择行程承接") }
                else Text(if (item.owner_id == state.user?.id) "这是你的需求" else "车主可选择行程承接，约好后共享联系方式", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                if (state.user?.canDrive == true && item.owner_id != state.user.id) TextButton(onClick = { vm.post("demands/${item.id}/interest", success = "已表达意向，不占座也不独占需求") }, enabled = !state.busy && state.interests.none { it.driver_id == state.user.id && it.occurrence_id == item.id }) { Text("有意向，暂未确定") }
            } }
        }
        item { Text("余座是车主最近维护的信息。申请不占座，确认后才算约好。", style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
    }
    selected?.let { trip -> TripDialog(trip, state, vm) { selected = null } }
    demand?.let { item -> DemandOfferDialog(item, state, vm) { demand = null } }
}

@Composable private fun TripDialog(trip: Trip, state: RideState, vm: RideViewModel, close: () -> Unit) {
    LaunchedEffect(trip.id) { vm.routeSummary(trip.id) }
    var demandId by remember { mutableStateOf<Int?>(null) }
    var people by remember { mutableStateOf("1") }
    var pickup by remember { mutableStateOf("") }
    var dropoff by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(false) }
    var agreed by remember { mutableStateOf(false) }
    val candidates = state.myDemands.filter { it.date == trip.date && it.status == "open" }
    AlertDialog(onDismissRequest = close, title = { Text("${trip.driver_name}的行程") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RouteLine(trip.origin, trip.destination)
            Text("${trip.date} · ${trip.time_window}")
            Text("余 ${trip.remaining} 座 · ${trip.note}")
            Text("已约乘客的公开路线", fontWeight = FontWeight.SemiBold)
            if (state.routeSummary.isEmpty()) Text("暂无已约乘客", color = TextSecondary)
            state.routeSummary.forEach { route -> Text("${route.origin}${if (route.destination.isBlank()) "" else " → ${route.destination}"} · ${route.people} 人", style = MaterialTheme.typography.bodySmall) }
            Text("路线概况不包含私密位置，具体接人顺序可联系车主了解。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            TextButton(onClick = { vm.profile(trip.driver_id) }, enabled = !state.busy) { Text("查看车主 / 电话询问") }
            if (state.user?.isPassenger == true) {
                Text("关联同一次出行，避免多辆车重复确认。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                candidates.forEach { item -> FilterChip(demandId == item.id, { demandId = item.id }, label = { Text("需求 #${item.id} · ${item.origin} → ${item.destination} · ${item.people} 人") }) }
                FilterChip(demandId == null, { demandId = null }, label = { Text("创建一份新需求") })
                if (demandId == null) {
                    Field("人数", people, { people = it }, numeric = true)
                    Field("具体上车地点（约好后向车主展示）", pickup, { pickup = it })
                    Field("具体下车地点", dropoff, { dropoff = it })
                }
                Row { Checkbox(phone, { phone = it }); Text("电话 / 微信已谈妥，请车主核实", Modifier.padding(top = 12.dp)) }
                Row { Checkbox(agreed, { agreed = it }, Modifier.testTag("applicationConsent")); Text("车主接受后，我就确定乘坐；申请尚未确认时不占座。", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }, confirmButton = {
        if (state.user?.isPassenger == true) TextButton(onClick = {
            if (demandId != null) vm.post("trips/${trip.id}/applications", mapOf("occurrence_id" to demandId, "source" to if (phone) "phone" else "app"), "已发送，等待车主确认")
            else vm.createAndApply(trip, people.toInt(), pickup, dropoff, phone)
            close()
        }, enabled = !state.busy && agreed && trip.status == "open" && (demandId != null || people.toIntOrNull() in 1..7)) { Text("发送申请") }
    }, dismissButton = { TextButton(onClick = close) { Text("关闭") } })
}

@Composable private fun DemandOfferDialog(demand: Demand, state: RideState, vm: RideViewModel, close: () -> Unit) {
    val candidates = state.myTrips.filter { it.date == demand.date && it.status == "open" && it.remaining >= demand.people }
    AlertDialog(onDismissRequest = close, title = { Text("承接这次出行") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("先发出承接邀请，乘客同意后建立约定。")
            Text("${demand.date} · ${demand.origin} → ${demand.destination} · ${demand.people} 人")
            if (candidates.isEmpty()) Text("暂无同日且余座足够的行程，请先到发布页添加行程。")
            candidates.forEach { t -> SecondaryButton(onClick = { vm.post("demands/${demand.id}/offer", mapOf("trip_id" to t.id), "已邀请乘客，等待对方同意"); close() }, enabled = !state.busy) { Text("#${t.id} ${t.origin} → ${t.destination} · ${t.time_window}") } }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("返回") } })
}
