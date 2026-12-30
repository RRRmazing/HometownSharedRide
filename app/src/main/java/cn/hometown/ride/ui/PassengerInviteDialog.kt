package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*

@Composable fun PassengerInviteDialog(t:Trip,d:Demand,state:RideState,vm:RideViewModel,close:()->Unit) {
    var consent by remember {mutableStateOf(false)}
    AlertDialog(onDismissRequest=close,title={Text("邀请 ${t.driver_name}")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("${d.date} · ${d.time_window} · ${d.people}人")
        Text("${d.origin} → ${d.destination}")
        Text("车主路线区域：${t.origin} → ${t.destination}", color = TextSecondary)
        Text("邀请不占座，收到车主报价后再决定。")
        Row {Checkbox(consent,{consent=it});Text("向这位车主提供我在设置中选择的联系方式",Modifier.padding(top=12.dp))}
    }},confirmButton={TextButton(onClick={vm.post("trips/${t.id}/push-requests",mapOf("occurrence_id" to d.id,"share_contact" to true),"邀请已发送，当前不占座",close)},enabled=consent && !state.busy) {Text("发送这次邀请")}},dismissButton={TextButton(onClick=close) {Text("返回")}})
}

@Composable fun FutureInquiryDialog(driverId:Int,state:RideState,vm:RideViewModel,close:()->Unit) {
    val demands=state.myDemands.filter {it.status=="open"}
    var selected by remember {mutableStateOf<Int?>(null)}
    var consent by remember {mutableStateOf(false)}
    TaskPage(onDismissRequest=close,title={Text("询问未来安排")},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.verticalScroll(rememberScrollState())) {
        if(demands.isEmpty())Text("先在找车首页发布一趟需求，再向车主询问。")
        demands.forEach {d->Row {
            RadioButton(selected==d.id,{selected=d.id})
            Column {Text("${d.date}${if(d.date_flexible)" 至 ${d.date_end}" else ""} · ${d.people}人");Text("${d.origin} → ${d.destination}",color=TextSecondary)}
        }}
        Row {Checkbox(consent,{consent=it});Text("向这位车主提供我在设置中选择的联系方式",Modifier.padding(top=12.dp))}
        Text("仅询问，不占座",color=TextSecondary)
    }},confirmButton={ActionButton(onClick={selected?.let {vm.post("drivers/$driverId/inquiries",mapOf("occurrence_id" to it,"share_contact" to true),"已询问未来安排",close)}},enabled=selected!=null && consent && !state.busy) {Text("发送询问")}},dismissButton={TextButton(onClick=close) {Text("返回")}})
}
