package cn.hometown.ride.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*

/** Driver order workbench: incoming passenger requests, quoted offers waiting, and confirmed orders. */
@Composable fun DriverOrdersTab(state: RideState, vm: RideViewModel, open: (String) -> Unit, modifier: Modifier = Modifier) {
    var quoting by remember { mutableStateOf<Agreement?>(null) }
    val myTrips = remember(state.myTrips) { state.myTrips.map { it.id }.toSet() }
    val transfers = state.transfers.filter { it.status == "pending" && it.target_driver_id == state.user?.id }.sortedBy { it.date }
    val requests = state.agreements.filter { it.trip_id in myTrips && it.status == "pending" && it.source != "driver_offer" && !it.driver_ignored }.sortedBy { it.date }
    val offers = state.agreements.filter { it.trip_id in myTrips && it.status == "pending" && it.source == "driver_offer" && !it.driver_ignored }.sortedBy { it.date }
    val orders = state.agreements.filter { it.trip_id in myTrips && it.status in listOf("confirmed", "completed") }
        .sortedWith(compareBy<Agreement> { it.status == "completed" }.thenBy { it.date }.thenBy { it.id })
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (transfers.isNotEmpty()) {
            item { OrderSection("待接收的接替", transfers.size) }
            items(transfers, key = { "tr-${it.id}" }) { tr ->
                Surface(shape = MaterialTheme.shapes.medium, color = CardSurface, modifier = Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small).clickable { open("handover/${tr.id}") }) {
                    Column(Modifier.padding(RideSpace.card), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${tr.date} · ${tr.people} 人", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Tag("等待你确认接替", Attention)
                        }
                        Text("${tr.origin} → ${tr.destination}")
                        if (tr.note.isNotBlank()) Text(tr.note, color = TextSecondary)
                        Text("对方确认前原订单继续有效，点按查看并处理", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { OrderSection("乘客请求", requests.size) }
        if (requests.isEmpty()) item { EmptyState("暂无待处理的乘客请求") }
        items(requests, key = { "req-${it.id}" }) { a ->
            PassengerRequestCard(a, state.busy, { open("ride/${a.id}") }, {
                vm.post("agreements/${a.id}/ignore", success = "已忽略，不通知乘客")
            }) { quoting = a }
        }
        if (offers.isNotEmpty()) {
            item { OrderSection("等待乘客同意", offers.size) }
            items(offers, key = { "offer-${it.id}" }) { a ->
                DriverOrderCard(a, state.busy, { open("ride/${a.id}") }, if (a.passenger_id != null && a.occurrence_id != null) ({ vm.openAgreementConversation(a.id, open) }) else null)
            }
        }
        item { OrderSection("有效订单", orders.size) }
        if (orders.isEmpty()) item { EmptyState("暂无有效订单，可从乘客请求或搭载意向达成") }
        items(orders, key = { "order-${it.id}" }) { a ->
            DriverOrderCard(a, state.busy, { open("ride/${a.id}") }, if (a.passenger_id != null && a.occurrence_id != null) ({ vm.openAgreementConversation(a.id, open) }) else null)
        }
    }
    quoting?.let { a ->
        QuoteDialog("发送搭载意向", "${a.date} · ${a.origin} → ${a.destination} · ${a.people} 人", a.people, state, a.total_price_cents, { price ->
            vm.put("agreements/${a.id}/quote", mapOf("total_price_cents" to price, "share_contact" to true), "意向与报价已发送，等待乘客确认") { quoting = null }
        }) { quoting = null }
    }
}

@Composable private fun OrderSection(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (count > 0) Tag(count.toString())
    }
}

@Composable private fun PassengerRequestCard(a: Agreement, busy: Boolean, open: () -> Unit, ignore: () -> Unit, quote: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = CardSurface, modifier = Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small).clickable(onClick = open)) {
        Column(Modifier.padding(RideSpace.card), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                Text(a.passenger_name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Tag(if (a.source == "passenger_push") "乘客推送" else "乘客申请", Brand)
            }
            Text("${a.date} · ${a.time_window} · ${a.people} 人", color = TextSecondary)
            Text("${a.origin} → ${a.destination}", style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                TextButton(onClick = ignore, enabled = !busy) { Text("忽略", color = TextSecondary) }
                ActionButton(onClick = quote, enabled = !busy, modifier = Modifier.weight(1f)) { Text("发送意向（含报价）") }
            }
        }
    }
}

@Composable private fun DriverOrderCard(a: Agreement, busy: Boolean, open: () -> Unit, chat: (() -> Unit)?) {
    Surface(shape = MaterialTheme.shapes.medium, color = CardSurface, modifier = Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small).clickable(onClick = open)) {
        Column(Modifier.padding(RideSpace.card), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                Text(a.passenger_name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                when {
                    a.status == "completed" -> Tag("已完成", TextSecondary)
                    a.status == "pending" -> Tag("等待乘客同意", Attention)
                    else -> Tag("已约好", Success)
                }
            }
            Text("${a.date} · ${a.time_window} · ${a.people} 人", color = TextSecondary)
            Text("${a.origin} → ${a.destination}", style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(priceText(a.total_price_cents), color = Brand, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (chat != null) TextButton(onClick = chat, enabled = !busy) { Text("进入对话") }
            }
        }
    }
}
