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
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, if(driver)3 else 2)) }
    LaunchedEffect(initialTab) { if(initialTab >= 0) tab=initialTab }
    Column(Modifier.fillMaxSize()) {
        val actions:@Composable RowScope.()->Unit = {
            Row(verticalAlignment=Alignment.CenterVertically) {
                if(driver) {
                    WordArtPlus("发布新行程", enabled=!state.busy) { open("publish") }
                    Spacer(Modifier.width(14.dp))
                }
                ToolbarAction("出行日历",onClick={open("calendar")})
                if(!driver) {
                    Spacer(Modifier.width(6.dp))
                    ToolbarAction("刷新",enabled=!state.busy,onClick=vm::refresh,icon={Icon(Icons.Outlined.Refresh,null,Modifier.size(18.dp))})
                }
            }

        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if(back!=null || maxWidth<380.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f) Column {
                PageBar("我的出行",back=back)
                Row(Modifier.fillMaxWidth().padding(horizontal=RideSpace.page),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically,content=actions)
            } else PageBar("我的出行",back=back,action=actions)
        }
        val tabs=if(driver)listOf("有效订单","出行计划","我的意向","乘客意向")else listOf("有效订单","我的需求","车主意向")
        if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=RideSpace.page),horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
            tabs.forEachIndexed {index,label ->FilterChip(selected=tab==index,onClick={tab=index},label={Text(label,maxLines=1)},modifier=Modifier.heightIn(min=RideSpace.control))}
        } else Choices(tabs,tab) {tab=it}
        if(!driver && tab==1) MyDemandList(state,vm,open,Modifier.weight(1f))
        else if(driver && tab==0) DriverOrdersTab(state,vm,open,Modifier.weight(1f))
        else if(driver && tab==1) DriverTripsTab(state,vm,open,Modifier.weight(1f))
        else if(driver && tab==2) DriverSentIntentsTab(state,vm,open,Modifier.weight(1f))
        else if(driver && tab==3) PassengerIntentsTab(state,vm,open,Modifier.weight(1f))
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!driver && tab == 0) {
                val ordered = state.agreements.filter { it.status == "confirmed" && it.id !in (state.user?.hidden_orders ?: emptyList()) }.sortedWith(compareBy<Agreement> {it.date}.thenBy {it.id})
                if (ordered.isEmpty()) item { EmptyState("还没有约定，去找一趟顺路车吧") }
                items(ordered, key = { it.id }) { a -> OrderCard(a,state.busy,{ vm.deleteOrderEntry(a.id) }) { open("ride/${a.id}") } }
            } else {
                val interests = sentIntentEntries(state)
                if (interests.isEmpty()) item { EmptyState("暂无车主发出的意向") }
                items(interests, key = { it.key }) { entry -> Column(Modifier.padding(horizontal=RideSpace.page)) { DriverIntentCard(entry.interest,stops=passengerStops(state,entry.interest.occurrence_id)) {open(entry.route)} } }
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
    val detail=state.demandDetail?.takeIf {it.id==a.occurrence_id}
    var requested by remember(a.id) {mutableStateOf(false)}
    LaunchedEffect(a.id,state.busy) {if(owner && a.status=="pending" && a.occurrence_id!=null && !state.busy && !requested) {requested=true;vm.demandDetail(a.occurrence_id)}}
    var quote by remember {mutableStateOf(false)}
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageBar(if(owner && a.status in listOf("completed","cancelled")) "历史·乘客行程" else if(owner) "乘客行程" else "有效订单", back)
        LightHeading("${a.date} · ${when(a.status) { "confirmed" -> "正在生效"; else -> statusText(a.status) }}", "${if (a.status == "confirmed") a.pickup_time.ifBlank { a.time_window } else a.time_window} · ${a.people} 人")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if(a.status=="confirmed" || (owner && a.status=="completed")) {
                PlaceStrip(if(owner)a.origin else "",a.pickup,true,open)
                PlaceStrip(if(owner)a.destination else "",a.dropoff,false,open)
            } else if(a.status=="completed" || !owner) {
                PreciseOrderPlace("上车点",a.pickup,a.origin)
                PreciseOrderPlace("下车点",a.dropoff,a.destination)
            } else {
                PlaceStrip(a.origin,detail?.pickup.orEmpty(),true,open)
                PlaceStrip(a.destination,detail?.dropoff.orEmpty(),false,open)
            }
            Text("${if (owner) "乘客 ${a.passenger_name}" else "车主 ${a.driver_name}"}", style = MaterialTheme.typography.titleMedium)
            Text("${priceText(a.total_price_cents)} · 本次总价",color=Brand,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            if (a.status == "pending") Text(when (a.source) {
                "driver_offer" -> if (owner) "等待乘客同意 · 暂不占座" else "等待你同意 · 暂不占座"
                "passenger_push" -> if (owner) "乘客推送 · 等待你审核 · 暂不占座" else "等待车主审核 · 暂不占座"
                else -> if (owner) "等待你确认 · 暂不占座" else "等待车主确认 · 暂不占座"
            }, color = TextSecondary)
            if (a.status in listOf("confirmed", "completed")) {
                if (a.note.isNotBlank()) Text(a.note)
            }
            ContactBlock(if(a.status in listOf("confirmed","completed"))a.contact_phone else "",if(a.status in listOf("confirmed","completed"))a.contact_wechat else "",if(a.passenger_id!=null && a.occurrence_id!=null) ({vm.openAgreementConversation(a.id,open)}) else null,!state.busy)
            if (!owner) MenuRow("车主主页") { open("profile/${a.driver_id}") }
            if (owner && a.status == "confirmed") {
                ActionButton(onClick={open("transfer/${a.id}")},enabled=!state.busy,modifier=Modifier.fillMaxWidth()) {Text("转移乘客给熟悉的车主")}
            }
            MenuRow("约定历史") { open("history/${a.id}") }
            if (a.status in listOf("pending", "confirmed")) TextButton(onClick = { confirm = (if(owner)"直接取消后，乘客的需求会重新向其他车主展示。若需换车主，可先移交给熟悉的车主。" else "你已经和车主商量好取消了吗？请先与车主沟通后再确认。取消只影响这一次订单。") to { vm.post("agreements/${a.id}/cancel", success = "本次约定已取消") } }, enabled = !state.busy) { Text("取消这次约定", color = Danger) }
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

@Composable fun PreciseOrderPlace(label:String,value:String,region:String) {
    Column(verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
        Text(label,color=TextSecondary,style=MaterialTheme.typography.labelLarge)
        if(value.isBlank()) {Text("尚未填写具体地点",color=TextSecondary);Text(region,color=TextSecondary)}
        else {
            Text(savedPlaceTitle(value),style=MaterialTheme.typography.titleMedium)
            savedPlaceAddress(value).takeIf {it.isNotBlank()}?.let {Text(it,color=TextSecondary)}
        }
    }
}

@Composable fun DriverRoster(t: Trip, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit, orderMode:Boolean=false) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageBar(if(orderMode)"行程订单"else"出行计划", back, action = { if (!orderMode && t.status != "cancelled") TextButton(onClick = { open("edit-trip/${t.id}") }) { Text("编辑行程") } })
        LightHeading("${t.date} · ${t.time_window}", "已约 ${t.reserved} 人 · 余 ${t.remaining} 座")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { RouteLine(t.origin, t.destination); TripStatusTag(t.status); if (t.note.isNotBlank()) Text(t.note) } }
            item {Box(Modifier.padding(horizontal=RideSpace.page)) {PassengerListCard(t,state,open)}}
            if (!orderMode && t.status != "cancelled") item {
                MenuRow(if (t.status == "open") "暂停新申请" else "恢复新申请") { vm.post("trips/${t.id}/status/${if (t.status == "open") "paused" else "open"}", success = "接单状态已更新") }
                TextButton(onClick = { confirm = true }, enabled = !state.busy, modifier = Modifier.padding(8.dp)) { Text("取消整趟行程", color = Danger) }
            }
        }

    }
    val linkedTrip = state.myTrips.any { it.return_of_id == t.id && it.status != "cancelled" } || (t.return_of_id != null && state.myTrips.any { it.id == t.return_of_id && it.status != "cancelled" })
    if (confirm) ConfirmDialog("取消整趟行程", if (linkedTrip) "这趟行程已与去程或回程关联：取消后另一趟会保留并解除关联，仍可单独使用。本趟的待确认申请和已约乘客会被取消，释放座位并通知乘客。" else "该行程的待确认申请和已约乘客都会被取消，释放座位并通知乘客。", { confirm = false }) { vm.post("trips/${t.id}/status/cancelled", success = "整趟行程已取消") }
}

@Composable fun HandoverPage(tr: Transfer, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageBar("乘客移交", back)
        LightHeading(tr.date, "${tr.people} 人 · ${if(tr.status=="accepted")"已接收移交"else statusText(tr.status)}")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            tr.passenger_name?.takeIf {it.isNotBlank()}?.let {Text("乘客：$it",style=MaterialTheme.typography.titleMedium)}
            tr.source_driver_name?.takeIf {it.isNotBlank()}?.let {Text("原车主：【$it】",color=TextSecondary)}
            RouteLine(tr.origin, tr.destination)
            if (tr.note.isNotBlank()) Text(tr.note)
            Text(if (tr.status == "pending") "原安排继续有效，接收移交后统一调整座位并通知乘客。" else "移交结果已记录，可在订单中查看当前安排。", color = TextSecondary)
            state.myTrips.find { it.id == tr.target_trip_id }?.let { t ->
                Text("接入我的行程", style = MaterialTheme.typography.titleMedium); Text("${t.time_window} · ${t.origin} → ${t.destination}"); Text("当前余 ${t.remaining} 座", color = Brand)
            }
        }
        if (tr.status == "pending" && tr.target_driver_id == state.user?.id) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(onClick = { confirm = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("确认接收移交") }
            TextButton(onClick = { vm.post("transfers/${tr.id}/reject", success = "已告知无法接收，原安排继续有效") }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("无法接收") }
        }
    }
    if (confirm) ConfirmDialog("确认接收乘客", "${tr.people} 位乘客将转入你的行程，双方座位同步更新并通知乘客。", { confirm = false }) { vm.post("transfers/${tr.id}/accept", success = "已接收移交，名单与座位已同步") }
}

@Composable fun PlanCalendar(state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    if (state.user?.isDriver == true) { DriverTripCalendar(state, vm, back, open); return }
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
    val editable=d.status=="open" && state.agreements.none {it.occurrence_id==d.id && it.status in listOf("pending","confirmed")}
    Column(Modifier.fillMaxSize()) {
        PageBar(if(d.return_of_id==null)"这趟去程"else"这趟回程", back, action = { if (editable) TextButton(onClick = { open("edit-demand/${d.id}") }) { Text("编辑") } })
        LightHeading("${d.date}${if(d.date_flexible)" 至 ${d.date_end} · 日期待定" else ""} · ${statusText(d.status)}", d.time_window)
        DetailBody(Modifier.weight(1f)) {
            Text("${d.people} 人 · ${rideModeLabel(d.ride_mode)}")
            if (d.note.isNotBlank()) { Text("备注：${d.note}") }
            state.agreements.filter { it.occurrence_id == d.id }.forEach { a ->
                MenuRow("${a.driver_name} · ${statusText(a.status)}", "${priceText(a.total_price_cents)} · 查看本次约定") { open("ride/${a.id}") }
            }
            sentIntentEntries(state).filter {it.interest.occurrence_id==d.id}.forEach {entry->
                DriverIntentCard(entry.interest,stops=passengerStops(state,d.id)) {open(entry.route)}
            }
            DemandOperations(d,state,vm,back,open)
        }
        if (d.status == "open") {
            ActionButton(onClick={open("matches/${d.id}")},modifier=Modifier.fillMaxWidth().padding(16.dp)) { Text(if(d.date_flexible)"找有意向的车主" else "为这趟找车主") }
        }
    }
}


@Composable fun HistoryPage(id: Int, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var requested by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, state.busy) { if (!state.busy && !requested) { requested = true; vm.history(id) } }
    Column(Modifier.fillMaxSize()) {
        PageBar("约定历史", back, action = { IconButton(onClick = { vm.history(id) }, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新历史") } })
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.historyId == id) {
                val entries = state.history.mapNotNull { h -> agreementHistoryText(h.action)?.let { label -> label to h } }
                if (entries.isEmpty()) item { EmptyState("暂无历史记录") }
                items(entries) { (label, h) -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("●", color = Brand)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(label); Text(displayTime(h.created_at), color = TextSecondary, style = MaterialTheme.typography.bodySmall); HorizontalDivider(color = Border) }
                } }
            }
        }
    }
}

@Composable private fun TripStatusTag(status: String) {
    Tag(when (status) { "open" -> "接收新申请"; "paused" -> "暂停新申请"; else -> statusText(status) }, if (status == "open") Brand else TextSecondary)
}
