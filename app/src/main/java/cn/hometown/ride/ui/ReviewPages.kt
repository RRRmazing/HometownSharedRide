package cn.hometown.ride.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable fun NoticeCard(n: Notice, busy: Boolean, delete: () -> Unit) {
    var expanded by remember(n.id) { mutableStateOf(false) }
    var offset by remember(n.id) { mutableFloatStateOf(0f) }
    var settling by remember(n.id) { mutableStateOf<Job?>(null) }
    val scope=rememberCoroutineScope()
    val width = with(LocalDensity.current) { 80.dp.toPx() }
    fun settle(open:Boolean) {
        expanded=open
        settling?.cancel()
        settling=scope.launch {animate(offset,if(open)-width else 0f,animationSpec=tween(180)) {value,_->offset=value}}
    }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        TextButton(onClick=delete, enabled=!busy && expanded, modifier=Modifier.align(Alignment.CenterEnd).width(80.dp).heightIn(min=64.dp)) { Text("删除", color=Danger) }
        Surface(shape=RoundedCornerShape(22.dp), color=CardSurface, modifier=Modifier.fillMaxWidth().graphicsLayer {translationX=offset}.testTag("notice-${n.id}").semantics {
            customActions=listOf(CustomAccessibilityAction("删除消息") { if (!busy) delete(); !busy })
        }.pointerInput(n.id,busy,width) {
            if (!busy) detectHorizontalDragGestures(onDragStart={settling?.cancel()},onDragCancel={settle(expanded)},onDragEnd={settle(offset < -width*.35f)}) {change,amount ->change.consume();offset=(offset+amount).coerceIn(-width,0f)}
        }) {
            Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) { Text(if(n.category in listOf("request","change"))"行程提醒" else if(n.isAdminMessage())"管理员消息" else "系统提醒",Modifier.weight(1f),style=MaterialTheme.typography.labelLarge); if (!n.read) Tag("未读") }
                Text(n.text)
                Text(displayTime(n.created_at),color=TextSecondary,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable fun PlanDetails(id: Int, state: RideState, back: () -> Unit, open: (String) -> Unit) {
    val list=state.myDemands.filter { it.group_id==id }.sortedBy { it.date }
    Column(Modifier.fillMaxSize()) {
        PageBar("这组出行",back)
        LightHeading("${list.size} 趟出行", "逐次安排")
        LazyColumn { items(list,key={it.id}) { d -> MenuRow("${d.date}${if(d.date_flexible)" 至 ${d.date_end}" else ""} · ${d.people}人 · ${statusText(d.status)}", "${d.origin} → ${d.destination} · ${d.time_window}" + if(d.note.isNotBlank())"\n${d.note}" else "") { open("demand/${d.id}") } } }
    }
}

private data class DriverHistoryGroup(
    val tripId: Int, val date: String, val timeWindow: String, val origin: String, val destination: String,
    val completed: Boolean, val agreements: List<Agreement>, val cancelledTripOnly: Boolean = false
)

private fun driverHistoryGroups(state: RideState): List<DriverHistoryGroup> {
    val driverId = state.user?.id ?: return emptyList()
    val history = state.agreements.filter { it.driver_id == driverId && it.status in listOf("completed", "cancelled") }
    val groups = history.groupBy { it.trip_id }.map { (tripId, list) ->
        val primary = list.sortedWith(compareByDescending<Agreement> { it.date }.thenByDescending { it.time_window }.thenByDescending { it.id }).first()
        DriverHistoryGroup(tripId, primary.date, primary.time_window, primary.origin, primary.destination,
            list.any { it.status == "completed" }, list.sortedBy { it.id })
    }
    val linked = history.map { it.trip_id }.toSet()
    val cancelledTrips = state.myTrips.filter { it.status == "cancelled" && it.id !in linked }.map {
        DriverHistoryGroup(it.id, it.date, it.time_window, it.origin, it.destination, false, emptyList(), true)
    }
    return (groups + cancelledTrips).sortedWith(compareByDescending<DriverHistoryGroup> { it.date }.thenByDescending { it.timeWindow })
}

@Composable fun DriverPastJourneys(state: RideState, back: () -> Unit, open: (String) -> Unit) {
    val groups = driverHistoryGroups(state)
    Column(Modifier.fillMaxSize()) {
        PageBar("历史行程", back)
        LazyColumn(contentPadding = PaddingValues(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
            if (groups.isEmpty()) item { EmptyState("暂无已完成或已取消的行程") }
            items(groups, key = { "dh${it.tripId}" }) { g ->
                val people = g.agreements.sumOf { it.people }
                val total = g.agreements.sumOf { it.total_price_cents ?: 0 }.takeIf { it > 0 }
                Surface(shape = MaterialTheme.shapes.medium, color = CardSurface,
                    modifier = Modifier.fillMaxWidth().clickable { open("history-trip/${g.tripId}") }) {
                    Column(Modifier.padding(RideSpace.card), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                            Text("${g.date} · ${g.timeWindow}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Tag(if (g.completed) "已完成" else "已取消", if (g.completed) Success else TextSecondary)
                        }
                        RouteLine(g.origin, g.destination)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (g.agreements.isEmpty()) "整趟行程已取消" else "已接 ${people} 人" + (total?.let { " · 合计 ${priceText(it)}" } ?: ""),
                                Modifier.weight(1f), color = TextSecondary)
                            Text("查看乘客记录", color = Brand)
                            Icon(Icons.Outlined.ChevronRight, null, tint = Brand)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun DriverHistoryTripPage(state: RideState, tripId: Int, back: () -> Unit, open: (String) -> Unit) {
    val group = driverHistoryGroups(state).firstOrNull { it.tripId == tripId }
    if (group == null) {
        Column(Modifier.fillMaxSize()) { PageBar("历史·乘客名单", back); EmptyState("行程记录暂不可见，请返回后刷新") }
        return
    }
    val people = group.agreements.sumOf { it.people }
    val total = group.agreements.sumOf { it.total_price_cents ?: 0 }.takeIf { it > 0 }
    Column(Modifier.fillMaxSize()) {
        PageBar("历史·乘客名单", back)
        LightHeading("${group.date} · ${group.timeWindow}", "${if (group.completed) "已完成" else "已取消"} · ${people} 人")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
            item { RouteLine(group.origin, group.destination) }
            if (total != null) item { Text("合计 ${priceText(total)}", color = Brand, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
            if (group.agreements.isEmpty()) item { EmptyState("这趟行程没有关联的乘客订单") }
            items(group.agreements, key = { "dha${it.id}" }) { a ->
                Surface(shape = MaterialTheme.shapes.small, color = PassengerSurfaces[a.id % PassengerSurfaces.size],
                    modifier = Modifier.fillMaxWidth().clickable { open("ride/${a.id}") }) {
                    Row(Modifier.padding(RideSpace.card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${a.passenger_name} · ${a.people} 人", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text("${statusText(a.status)} · ${rideModeLabel(a.ride_mode)}" + (a.total_price_cents?.let { " · ${priceText(it)}" } ?: ""), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("查看订单", color = Brand, style = MaterialTheme.typography.bodySmall)
                        Icon(Icons.Outlined.ChevronRight, null, tint = Brand)
                    }
                }
            }
            item {
                WrapRow {
                    SecondaryButton(onClick = { open("reuse-trip/${group.tripId}/false") }) { Text("再发一趟") }
                    TextButton(onClick = { open("reuse-trip/${group.tripId}/true") }) { Text("发布返程") }
                }
            }
        }
    }
}

@Composable fun PastJourneys(state: RideState, back: () -> Unit, open: (String) -> Unit) {
    val rides=state.agreements.filter { it.passenger_id==state.user?.id && it.status in listOf("completed","cancelled") }.sortedByDescending { it.date }
    val linked=rides.mapNotNull { it.occurrence_id }.toSet()
    val demands=state.pastDemands.filter { it.status in listOf("completed","cancelled") && it.id !in linked }.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize()) {
        PageBar("历史行程",back)
        LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            if (rides.isEmpty() && demands.isEmpty()) item { EmptyState("暂无已完成或已取消的出行") }
            items(rides,key={"a${it.id}"}) { a -> Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("${a.date} · ${statusText(a.status)}",color=TextSecondary)
                RouteLine(a.origin,a.destination)
                WrapRow { SecondaryButton(onClick={open("reuse/${a.id}/false")}) {Text("再来一单")}; TextButton(onClick={open("reuse/${a.id}/true")}) {Text("一键返程")} }
                HorizontalDivider(color=Border)
            } }
            items(demands,key={"d${it.id}"}) { d -> Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("${d.date} · ${statusText(d.status)}",color=TextSecondary)
                RouteLine(d.origin,d.destination)
                WrapRow { SecondaryButton(onClick={open("reuse-past-demand/${d.id}/false")}) {Text("再来一单")}; TextButton(onClick={open("reuse-past-demand/${d.id}/true")}) {Text("一键返程")} }
                HorizontalDivider(color=Border)
            } }
        }
    }
}

@Composable fun MatchPage(d: Demand, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    var invitedOnly by androidx.compose.runtime.saveable.rememberSaveable(d.id) {mutableStateOf(false)}
    fun sent(t:Trip)=state.agreements.any {it.trip_id==t.id && it.occurrence_id==d.id && it.source in listOf("app","phone","passenger_push") && it.status in listOf("pending","confirmed")} || state.interests.any {it.occurrence_id==d.id && it.driver_id==t.driver_id && it.status=="open" && (it.invited_by_passenger || it.source=="passenger_inquiry")}
    val trips=state.trips.filter { !d.date_flexible && it.date==d.date && ((it.status=="open" && it.remaining>=d.people) || sent(it)) && (!invitedOnly || sent(it)) }
    val invitedDrivers=(state.interests.filter {it.occurrence_id==d.id && it.status=="open" && (it.invited_by_passenger || it.source=="passenger_inquiry")}.map {it.driver_id to it.driver_name} + state.agreements.filter {it.occurrence_id==d.id && it.source in listOf("app","phone","passenger_push") && it.status in listOf("pending","confirmed")}.map {it.driver_id to it.driver_name}).distinctBy {it.first}.filter {driver->trips.none {it.driver_id==driver.first}}
    var invite by remember {mutableStateOf<Trip?>(null)}
    Column(Modifier.fillMaxSize()) {
        PageBar("可邀请的行程",back,containerColor=FixedAreaSurface)
        Surface(color=FixedAreaSurface,modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal=20.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("${d.date}${if(d.date_flexible)" 至 ${d.date_end} · 日期待定" else ""} · ${d.people} 人 · ${rideModeLabel(d.ride_mode)}",style=MaterialTheme.typography.titleMedium)
                if(d.date_flexible)Text("日期待定，可先询问车主未来安排",color=TextSecondary)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=RideSpace.page),verticalAlignment=Alignment.CenterVertically) {Checkbox(invitedOnly,{invitedOnly=it});Text("仅查看已邀请")}
        LazyColumn(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(CardSurface),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            if (trips.isEmpty() && invitedDrivers.isEmpty()) item { EmptyState(if(d.date_flexible)"先收集意向，确定日期后再约好" else "暂无同日且余座足够的行程，可查看车主未来计划") }
            items(invitedDrivers,key={"invited-driver-${it.first}"}) {driver ->
                Column(verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Row {Text(driver.second,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Text("已发送邀请",color=Brand)}
                    val intent=state.interests.find {it.occurrence_id==d.id && it.driver_id==driver.first}
                    if(intent?.total_price_cents!=null)Text("车主报价 ${priceText(intent.total_price_cents)}",color=Brand)
                    TextButton(onClick={open("driver/${driver.first}")}) {Text("查看车主计划")}
                    HorizontalDivider(color=Border)
                }
            }
            items(trips,key={it.id}) { t -> Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("${t.time_window} · 余 ${t.remaining} 座",style=MaterialTheme.typography.titleMedium)
                RouteLine(t.origin,t.destination)
                TextButton(onClick={open("profile/${t.driver_id}")}) {Text(t.driver_name)}
                val sent=sent(t)
                ActionButton(onClick={invite=t},enabled=!state.busy && !sent && d.status=="open") {Text(if (sent) "已发送邀请" else "邀请车主接我")}
                HorizontalDivider(color=Border)
            } }
        }
        Surface(color=FixedAreaSurface,shadowElevation=3.dp,modifier=Modifier.fillMaxWidth()) {
            ActionButton(onClick={open("drivers")},modifier=Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp).heightIn(min=52.dp)) {
                Text("查看车主未来计划")
            }
        }
    }
    invite?.let {t->PassengerInviteDialog(t,d,state,vm) {invite=null}}
}
