package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate
import java.time.YearMonth

@Composable fun JourneyIndex(state: RideState, vm: RideViewModel, open: (String) -> Unit, initialTab:Int=0, back:(()->Unit)?=null) {
    val driver = state.user?.isDriver == true
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceAtLeast(0)) }
    LaunchedEffect(initialTab) { if(initialTab >= 0) tab=initialTab }
    Column(Modifier.fillMaxSize()) {
        val actions:@Composable RowScope.()->Unit = {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                ToolbarAction("出行日历",onClick={open("calendar")})
                ToolbarAction("刷新",enabled=!state.busy,onClick=vm::refresh,icon={Icon(Icons.Outlined.Refresh,null,Modifier.size(18.dp))})
            }
            if (driver) IconButton(onClick = { open("publish") }) { Icon(Icons.Outlined.Add, "发布新行程") }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if(back!=null || maxWidth<380.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f) Column {
                PageBar(if(driver)"我的行程"else"我的出行",back=back)
                Row(Modifier.fillMaxWidth().padding(horizontal=RideSpace.page),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically,content=actions)
            } else PageBar(if(driver)"我的行程"else"我的出行",back=back,action=actions)
        }
        val tabs=if(driver)listOf("行程","接替","意向")else listOf("订单","我的需求","我的意向","车主意向")
        if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=RideSpace.page),horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
            tabs.forEachIndexed {index,label ->FilterChip(selected=tab==index,onClick={tab=index},label={Text(label,maxLines=1)},modifier=Modifier.heightIn(min=RideSpace.control))}
        } else Choices(tabs,tab) {tab=it}
        if(!driver && tab==1) MyDemandList(state,vm,open,Modifier.weight(1f)) else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!driver && tab == 0) {
                val ordered = state.agreements.sortedWith(compareBy<Agreement> { it.status !in listOf("pending", "confirmed") }.thenBy { it.date }.thenBy { it.id })
                if (ordered.isEmpty()) item { EmptyState("还没有约定，去找一趟顺路车吧") }
                items(ordered, key = { it.id }) { a -> AgreementRow(a, false) { open("ride/${a.id}") } }
            } else if (driver && tab == 0) {
                if (state.myTrips.isEmpty()) item { EmptyState("先发布一趟行程，再接顺路乘客") }
                items(state.myTrips.sortedBy { it.date }, key = { it.id }) { t ->
                    Column(Modifier.fillMaxWidth().clickable { open("roster/${t.id}") }.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row { Text("${t.date} · ${t.time_window}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); TripStatusTag(t.status) }
                        RouteLine(t.origin, t.destination)
                        Row { Text("已约 ${t.reserved} / ${t.capacity} 人", Modifier.weight(1f)); Text("余 ${t.remaining} 座", color = Brand, fontWeight = FontWeight.Bold) }
                        val pending = state.agreements.count { it.trip_id == t.id && it.status == "pending" }
                        if (pending > 0) Text("$pending 位待确认 · 查看乘客名单", color = TextSecondary)
                    }; HorizontalDivider(color = Border)
                }
            } else if (driver && tab == 1) {
                if (state.transfers.isEmpty()) item { EmptyState("暂无接替请求") }
                items(state.transfers, key = { it.id }) { tr -> MenuRow("${tr.date} · ${tr.people} 人 · ${statusText(tr.status)}", "${tr.origin} → ${tr.destination}") { open("handover/${tr.id}") } }
            } else {
                val interests = state.interests.filter { driver || if(tab==2) it.source=="passenger_inquiry" else it.source!="passenger_inquiry" }
                if (interests.isEmpty()) item { EmptyState(if(!driver && tab==2)"暂无我发出的意向" else "暂无车主发出的意向") }
                items(interests, key = { it.id }) { i -> Column(Modifier.padding(horizontal=20.dp)) {InterestRow(i,state,vm,open)} }
            }
        }
    }
}

@Composable private fun AgreementRow(a: Agreement, driver: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.width(56.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.date.takeLast(5), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(a.pickup_time.ifBlank { if (a.status == "pending") "待确认" else if (a.status in listOf("confirmed", "completed")) "时间待补" else "" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${a.origin} → ${a.destination}", fontWeight = FontWeight.Medium)
            Text("${if (driver) a.passenger_name else a.driver_name} · ${a.people} 人 · ${rideModeLabel(a.ride_mode)}", color = TextSecondary)
            StatusTag(a.status)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = TextSecondary)
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Border)
}

@Composable fun AgreementDetails(a: Agreement, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val owner = a.driver_id == state.user?.id
    val canConfirm = a.status == "pending" && a.source == "driver_offer" && !owner
    var quote by remember {mutableStateOf(false)}
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageBar("${rideModeLabel(a.ride_mode)}订单", back)
        LightHeading("${a.date} · ${statusText(a.status)}", if (a.status == "confirmed") a.pickup_time.ifBlank { "已约好 · 时间待补" } else a.time_window)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("约定 #${a.id}", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
            RouteLine(a.origin, a.destination)
            Text("${if (owner) "乘客 ${a.passenger_name}" else "车主 ${a.driver_name}"} · ${a.people} 人", style = MaterialTheme.typography.titleMedium)
            Text("${priceText(a.total_price_cents)} · 本次总价",color=Brand)
            if(a.status in listOf("pending","confirmed","completed"))InquiryAction("agreement",a.id,state,vm)
            if (a.status == "pending") Text(when (a.source) {
                "driver_offer" -> if (owner) "等待乘客同意 · 暂不占座" else "等待你同意 · 暂不占座"
                "passenger_push" -> if (owner) "乘客推送 · 等待你审核 · 暂不占座" else "等待车主审核 · 暂不占座"
                else -> if (owner) "等待你确认 · 暂不占座" else "等待车主确认 · 暂不占座"
            }, color = TextSecondary)
            if (a.status in listOf("confirmed", "completed")) {
                if (a.pickup.isNotBlank() || a.dropoff.isNotBlank()) RouteLine(a.pickup.ifBlank { "上车地点待补" }, a.dropoff.ifBlank { "下车地点待补" })
                if (a.note.isNotBlank()) Text(a.note)
                if (a.contact_phone.isNotBlank()) SecondaryButton(onClick = { dial(context, a.contact_phone) }) { Icon(Icons.Outlined.Call, null); Text("联系对方 · ${a.contact_phone}") }
            }
            if (!owner) MenuRow("车主主页", a.driver_name) { open("profile/${a.driver_id}") }
            if (owner && a.status == "confirmed") {
                MenuRow("补充接人安排", "时间、地点与途中说明") { open("arrange/${a.id}") }
                MenuRow("交由车主接替", "对方确认前，原约定继续有效") { open("transfer/${a.id}") }
                if (a.date <= rideToday().toString()) MenuRow("完成乘车") { confirm = "确认这次乘车已经完成？" to { vm.post("agreements/${a.id}/complete", success = "乘车已完成") } }
            }
            MenuRow("约定历史", "查看确认、变更和接替记录") { open("history/${a.id}") }
            if (a.status in listOf("pending", "confirmed")) TextButton(onClick = { confirm = "仅取消这一次约定。已确认的座位会释放，相关需求恢复找车。" to { vm.post("agreements/${a.id}/cancel", success = "本次约定已取消") } }, enabled = !state.busy) { Text("取消这次约定", color = Danger) }
        }
        if(owner && a.status=="pending")ActionButton(onClick={quote=true},modifier=Modifier.fillMaxWidth().padding(16.dp),enabled=!state.busy) {Text(if(a.source=="driver_offer")"调整待确认报价" else "报价并表示愿意搭载")}
        if (canConfirm) Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(onClick = { confirm = "确定告知对方无法承接这一次出行？" to { vm.post("agreements/${a.id}/reject", success = "已告知对方") } }, enabled = !state.busy) { Text(if (a.source == "passenger_push") "不纳入" else if (owner) "无法接" else "不合适") }
            ActionButton(onClick = { confirm = "${priceText(a.total_price_cents)}，共 ${a.people} 人。确认后建立本次约定并计入座位，接人时间可后补。" to { vm.post("agreements/${a.id}/confirm", mapOf("expected_price_cents" to a.total_price_cents), success = "已约好，接人时间可以后补") } }, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("同意乘坐") }
        }
    }
    confirm?.let { (text, action) -> ConfirmDialog("核对安排", text, { confirm = null }, action) }
    if(quote)QuoteDialog("本次搭载报价","${a.date} · ${a.origin} → ${a.destination}",a.people,state,a.total_price_cents,{price->vm.put("agreements/${a.id}/quote",mapOf("total_price_cents" to price,"share_contact" to true),"报价已发送，等待乘客确认") {quote=false}}) {quote=false}
}

@Composable fun DriverRoster(t: Trip, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageBar("乘客名单", back, action = { if (t.status != "cancelled") TextButton(onClick = { open("edit-trip/${t.id}") }) { Text("编辑行程") } })
        LightHeading("${t.date} · ${t.time_window}", "已约 ${t.reserved} 人 · 余 ${t.remaining} 座")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text("行程 #${t.id}", color = TextSecondary, style = MaterialTheme.typography.labelMedium); RouteLine(t.origin, t.destination); TripStatusTag(t.status); if (t.note.isNotBlank()) Text(t.note) } }
            val passengers = state.agreements.filter { it.trip_id == t.id }.sortedBy { when (it.status) { "pending" -> 0; "confirmed" -> 1; else -> 2 } }
            if (passengers.isEmpty()) item { EmptyState("暂无乘客，可承接需求或补记电话约车") }
            items(passengers, key = { it.id }) { a -> AgreementRow(a, true) { open("ride/${a.id}") } }
            if (t.status != "cancelled") item {
                MenuRow(if (t.status == "open") "暂停新申请" else "恢复新申请") { vm.post("trips/${t.id}/status/${if (t.status == "open") "paused" else "open"}", success = "接单状态已更新") }
                TextButton(onClick = { confirm = true }, enabled = !state.busy, modifier = Modifier.padding(8.dp)) { Text("取消整趟行程", color = Danger) }
            }
        }
        if (t.status != "cancelled") ActionButton(onClick = { open("offline/${t.id}") }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("补记电话约车") }
    }
    if (confirm) ConfirmDialog("取消整趟行程", "该行程的待确认申请和已约乘客都会被取消，释放座位并通知乘客。", { confirm = false }) { vm.post("trips/${t.id}/status/cancelled", success = "整趟行程已取消") }
}

@Composable fun HandoverPage(tr: Transfer, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageBar("车主接替", back)
        LightHeading(tr.date, "${tr.people} 人 · ${statusText(tr.status)}")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("原约定 #${tr.agreement_id} → 目标行程 #${tr.target_trip_id}", color = TextSecondary)
            RouteLine(tr.origin, tr.destination)
            if (tr.note.isNotBlank()) Text(tr.note)
            Text(if (tr.status == "pending") "原安排继续有效，接替确认后统一调整座位并通知乘客。" else "接替结果已记录，可在约定中查看当前安排。", color = TextSecondary)
            state.myTrips.find { it.id == tr.target_trip_id }?.let { t ->
                Text("接入我的行程", style = MaterialTheme.typography.titleMedium); Text("${t.time_window} · ${t.origin} → ${t.destination}"); Text("当前余 ${t.remaining} 座", color = Brand)
            }
        }
        if (tr.status == "pending" && tr.target_driver_id == state.user?.id) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(onClick = { confirm = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("确认接替") }
            TextButton(onClick = { vm.post("transfers/${tr.id}/reject", success = "已告知无法接替，原安排继续有效") }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("无法接替") }
        }
    }
    if (confirm) ConfirmDialog("确认接替", "${tr.people} 位乘客将转入你的行程，双方座位同步更新并通知乘客。", { confirm = false }) { vm.post("transfers/${tr.id}/accept", success = "已接替，名单与座位已同步") }
}

@Composable fun PlanCalendar(state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    val groups = state.myDemands.groupBy { it.group_id }.toSortedMap()
    var group by rememberSaveable { mutableStateOf<Int?>(null) }
    val initial = state.myDemands.minByOrNull { it.date }?.date?.let(LocalDate::parse) ?: rideToday()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(initial).toString()) }
    var selected by rememberSaveable { mutableStateOf(initial.toString()) }
    val month = YearMonth.parse(monthText)
    val demands = state.myDemands.filter { group == null || it.group_id == group }
    Column(Modifier.fillMaxSize()) {
        PageBar("出行日历", back, action = { IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新日历") } })
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                var expanded by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { expanded = true }) { Text(if (group == null) "全部出行计划" else groups[group]?.let { "${it.minBy { d -> d.date }.date} · ${it.first().origin} → ${it.first().destination}" } ?: "全部出行计划") ; Icon(Icons.Outlined.ExpandMore, null) }
                    DropdownMenu(expanded, { expanded = false }) {
                        DropdownMenuItem(text = { Text("全部出行计划") }, onClick = { group = null; expanded = false })
                        groups.forEach { (id, list) -> DropdownMenuItem(text = { Text("${list.minBy { it.date }.date} · ${list.first().origin} → ${list.first().destination} · ${list.size}趟") }, onClick = { group = id; expanded = false; val first = LocalDate.parse(list.minBy { it.date }.date); selected = first.toString(); monthText = YearMonth.from(first).toString() }) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthText = month.minusMonths(1).toString() }) { Icon(Icons.Outlined.ChevronLeft, "上个月") }
                    Text("${month.year} 年 ${month.monthValue} 月", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { monthText = month.plusMonths(1).toString() }) { Icon(Icons.Outlined.ChevronRight, "下个月") }
                }
                Row { listOf("一", "二", "三", "四", "五", "六", "日").forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, color = TextSecondary) } } }
                val offset = month.atDay(1).dayOfWeek.value - 1
                val cells = ((offset + month.lengthOfMonth() + 6) / 7) * 7
                (0 until cells step 7).forEach { start -> Row {
                    (start until start + 7).forEach { index ->
                        val day = index - offset + 1
                        val date = if (day in 1..month.lengthOfMonth()) month.atDay(day).toString() else ""
                        val dayDemands = demands.filter { it.date == date }
                        Column(Modifier.weight(1f).heightIn(min = 58.dp).background(if (date == selected) BrandSoft else CardSurface).then(if (date.isNotEmpty()) Modifier.clickable { selected = date } else Modifier).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (date.isEmpty()) "" else "$day", color = if (date == selected) Brand else TextPrimary, fontWeight = if (date == selected) FontWeight.Bold else FontWeight.Normal)
                            if (dayDemands.isNotEmpty()) Text("●", color = if (dayDemands.any { it.status in listOf("matched", "completed") }) Success else if (dayDemands.all { it.status == "cancelled" }) TextSecondary else Brand, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } }
            }
            item { HorizontalDivider(color = Border); Text(selected, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium) }
            val current = demands.filter { it.date == selected }
            if (current.isEmpty()) item { EmptyState("这一天没有出行需求") }
            items(current, key = { it.id }) { d -> MenuRow("${d.time_window} · ${statusText(d.status)}", "${d.origin} → ${d.destination} · ${d.people} 人") { open("demand/${d.id}") } }
            item { Text("蓝：找车 · 绿：约好/完成 · 灰：取消", color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable fun DemandDetails(d: Demand, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageBar("这一次出行", back, action = { if (d.status == "open") TextButton(onClick = { open("edit-demand/${d.id}") }) { Text("编辑") } })
        LightHeading("${d.date}${if(d.date_flexible)" 至 ${d.date_end} · 日期待定" else ""} · ${statusText(d.status)}", d.time_window)
        DetailBody(Modifier.weight(1f)) {
            Text("${d.people} 人 · ${rideModeLabel(d.ride_mode)}")
            if (d.note.isNotBlank()) { Text("备注：${d.note}") }
            state.agreements.filter { it.occurrence_id == d.id }.forEach { a ->
                MenuRow("${a.driver_name} · ${statusText(a.status)}", "${priceText(a.total_price_cents)} · 查看本次约定") { open("ride/${a.id}") }
            }
            state.interests.filter { it.occurrence_id == d.id }.forEach { InterestRow(it,state,vm,open) }
            TextButton(onClick={open("reuse-demand/${d.id}/true")}) { Icon(Icons.Outlined.SwapVert,null); Text("填写回程") }
            if (d.status in listOf("open", "matched")) {
                TextButton(onClick = { confirm = true }, enabled = !state.busy) { Text("取消这一次", color = Danger) }
            }
        }
        if (d.status == "open") {
            ActionButton(onClick={open("matches/${d.id}")},modifier=Modifier.fillMaxWidth().padding(16.dp)) { Text(if(d.date_flexible)"找有意向的车主" else "为这趟找车主") }
        }
    }
    if (confirm) ConfirmDialog("取消这一次需求", "仅取消 ${d.date} 的 ${d.origin} → ${d.destination}，同组其他日期与返程保留。", { confirm = false }) { vm.post("demands/${d.id}/cancel", success = "本次需求已取消，其他出行保留") }
}

@Composable fun HistoryPage(id: Int, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var requested by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, state.busy) { if (!state.busy && !requested) { requested = true; vm.history(id) } }
    Column(Modifier.fillMaxSize()) {
        PageBar("约定历史", back, action = { IconButton(onClick = { vm.history(id) }, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新历史") } })
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.historyId == id) {
                if (state.history.isEmpty()) item { EmptyState("暂无历史记录") }
                items(state.history) { h -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("●", color = Brand)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(h.action); Text(displayTime(h.created_at), color = TextSecondary, style = MaterialTheme.typography.bodySmall); HorizontalDivider(color = Border) }
                } }
            }
        }
    }
}

@Composable private fun TripStatusTag(status: String) {
    Tag(when (status) { "open" -> "接收新申请"; "paused" -> "暂停新申请"; else -> statusText(status) }, if (status == "open") Brand else TextSecondary)
}
