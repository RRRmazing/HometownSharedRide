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

@Composable fun TripDialog(trip: Trip, state: RideState, vm: RideViewModel, initialPeople: Int = 1, initialPickup: String = "", initialDropoff: String = "", close: () -> Unit) {
    var demandId by remember { mutableStateOf<Int?>(null) }
    var people by rememberSaveable { mutableStateOf(initialPeople.toString()) }
    var pickup by rememberSaveable { mutableStateOf(initialPickup) }
    var dropoff by rememberSaveable { mutableStateOf(initialDropoff) }
    var phone by rememberSaveable { mutableStateOf(false) }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var shareContact by rememberSaveable { mutableStateOf(true) }
    val candidates = state.myDemands.filter { it.date == trip.date && it.status == "open" }
    TaskPage(onDismissRequest = close, title = { Text("申请同行") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RouteLine(trip.origin, trip.destination)
            Text("${trip.date} · ${trip.time_window}")
            Text("余 ${trip.remaining} 座 · ${trip.note}")
            if (state.user?.isPassenger == true) {
                Text("选择已有需求，或新建这一次出行", color = TextSecondary)
                candidates.forEach { item -> FilterChip(demandId == item.id, { demandId = item.id }, label = { Text("需求 #${item.id} · ${item.origin} → ${item.destination} · ${item.people} 人") }) }
                FilterChip(demandId == null, { demandId = null }, label = { Text("创建一份新需求") })
                if (demandId == null) {
                    Field("人数", people, { people = it }, numeric = true)
                    Field("具体上车地点（约好后向车主展示）", pickup, { pickup = it })
                    Field("具体下车地点", dropoff, { dropoff = it })
                }
                Row { Checkbox(phone, { phone = it }); Text("电话 / 微信已谈妥，请车主核实", Modifier.padding(top = 12.dp)) }
                Row { Checkbox(agreed, { agreed = it }, Modifier.testTag("applicationConsent")); Text("车主接受后，我就确定乘坐；申请尚未确认时不占座。", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall) }
                Row { Checkbox(shareContact,{shareContact=it});Text("确认联系号码 ${state.user.phone}，向该车主开放",Modifier.padding(top=12.dp)) }
            }
        }
    }, confirmButton = {
        if (state.user?.isPassenger == true) ActionButton(onClick = {
            if (demandId != null) vm.post("trips/${trip.id}/applications", mapOf("occurrence_id" to demandId, "source" to if (phone) "phone" else "app", "share_contact" to true), "已发送，等待车主确认", close)
            else vm.createAndApply(trip, people.toInt(), pickup, dropoff, phone, close)
        }, enabled = !state.busy && agreed && shareContact && trip.status == "open" && (demandId != null || people.toIntOrNull() in 1..7)) { Text("发送申请") }
    }, dismissButton = { TextButton(onClick = close) { Text("关闭") } })
}
