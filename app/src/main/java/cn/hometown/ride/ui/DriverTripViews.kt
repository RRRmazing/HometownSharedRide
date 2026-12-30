package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate
import java.time.YearMonth

private fun corridorKey(t: Trip): String = listOf(t.origin, t.destination).sorted().joinToString(" ⇄ ")

/** Driver trips list with time and location grouping views. */
@Composable fun DriverTripsTab(state: RideState, vm: RideViewModel, open: (String) -> Unit, modifier: Modifier = Modifier) {
    var view by rememberSaveable { mutableStateOf("time") }
    val trips = state.myTrips.sortedWith(compareBy<Trip> { it.date }.thenBy { it.time_window }.thenBy { it.id })
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                FilterChip(selected = view == "time", onClick = { view = "time" }, label = { Text("时间视角") })
                FilterChip(selected = view == "place", onClick = { view = "place" }, label = { Text("地点视角") })
                Spacer(Modifier.weight(1f))
                IconButton(onClick={open("publish")},enabled=!state.busy) {Icon(Icons.Outlined.Add,"发布新行程")}
                IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新行程") }
            }
        }
        if (trips.isEmpty()) item { EmptyState("先发布一趟行程，再接顺路乘客") }
        if (view == "time") {
            trips.groupBy { it.date }.toSortedMap().forEach { (day, list) ->
                item(key = "date-$day") { TripGroupHeader(day, "${list.size} 趟", "日期") }
                items(list, key = { "tt-${it.id}" }) { t -> DriverTripRow(t, state, open) }
            }
        } else {
            trips.groupBy { corridorKey(it) }.entries.sortedBy { it.key }.forEach { (key, list) ->
                item(key = "corridor-$key") { TripGroupHeader(key, "${list.size} 趟 · ${list.minOf { it.date }} 至 ${list.maxOf { it.date }}", "地点") }
                items(list, key = { "tp-${it.id}" }) { t -> DriverTripRow(t, state, open) }
            }
        }
    }
}

@Composable private fun TripGroupHeader(title: String, detail: String, badge: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun DriverTripRow(t: Trip, state: RideState, open: (String) -> Unit) {
    val pending = state.agreements.count { it.trip_id == t.id && it.status == "pending" && !it.driver_ignored }
    Surface(shape = MaterialTheme.shapes.medium, color = CardSurface, modifier = Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small).clickable { open("roster/${t.id}") }) {
        Column(Modifier.padding(RideSpace.card), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                Text("${t.date} · ${t.time_window}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (t.return_of_id != null) Tag("回程", Brand)
                when (t.status) {
                    "open" -> Tag("接收新申请", Brand)
                    "paused" -> Tag("暂停新申请", TextSecondary)
                    else -> Tag(statusText(t.status), TextSecondary)
                }
            }
            RouteLine(t.origin, t.destination)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("已约 ${t.reserved} / ${t.capacity} 人" + if (pending > 0) " · $pending 位待确认" else "", Modifier.weight(1f), color = TextSecondary)
                Text("余 ${t.remaining} 座", color = Brand, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Driver time-perspective calendar: dates with trips get a colored dot, tap to see that day's trips. */
@Composable fun DriverTripCalendar(state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    val trips = state.myTrips
    val initial = trips.minByOrNull { it.date }?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: rideToday()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(initial).toString()) }
    var selected by rememberSaveable { mutableStateOf(initial.toString()) }
    val month = YearMonth.parse(monthText)
    Column(Modifier.fillMaxSize()) {
        PageBar("出行日历", back, action = { IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新日历") } })
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthText = month.minusMonths(1).toString() }) { Icon(Icons.Outlined.ChevronLeft, "上个月") }
                    Text("${month.year} 年 ${month.monthValue} 月", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { monthText = month.plusMonths(1).toString() }) { Icon(Icons.Outlined.ChevronRight, "下个月") }
                }
                Row { listOf("一","二","三","四","五","六","日").forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, color = TextSecondary) } } }
                val offset = month.atDay(1).dayOfWeek.value - 1
                val cells = ((offset + month.lengthOfMonth() + 6) / 7) * 7
                (0 until cells step 7).forEach { start -> Row {
                    (start until start + 7).forEach { index ->
                        val day = index - offset + 1
                        val date = if (day in 1..month.lengthOfMonth()) month.atDay(day).toString() else ""
                        val dayTrips = trips.filter { it.date == date }
                        Column(Modifier.weight(1f).heightIn(min = 58.dp).background(if (date == selected) BrandSoft else CardSurface).then(if (date.isNotEmpty()) Modifier.clickable { selected = date } else Modifier).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (date.isEmpty()) "" else "$day", color = if (date == selected) Brand else TextPrimary, fontWeight = if (date == selected) FontWeight.Bold else FontWeight.Normal)
                            if (dayTrips.isNotEmpty()) Text("●", color = if (dayTrips.any { it.status == "open" && it.remaining > 0 }) Brand else if (dayTrips.any { it.status == "open" }) Success else TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } }
            }
            item { HorizontalDivider(color = Border); Text(selected, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium) }
            val current = trips.filter { it.date == selected }.sortedBy { it.time_window }
            if (current.isEmpty()) item { EmptyState("这一天没有车主行程") }
            items(current, key = { "cal-${it.id}" }) { t ->
                Column {
                    MenuRow("${t.time_window} · ${if (t.return_of_id != null) "回程" else "去程"} · ${if (t.status == "open") "接收新申请" else statusText(t.status)}", "${t.origin} → ${t.destination} · 已约 ${t.reserved}/${t.capacity} 人") { open("roster/${t.id}") }
                }
            }
            item { Text("蓝：可接新申请 · 绿：已满/其他开放状态 · 灰：暂停或取消", color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
