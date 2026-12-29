package cn.hometown.ride.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.hometown.ride.data.*

data class DemandPair(val outbound:Demand,val returning:Demand?=null) {
    val legs get()=listOfNotNull(outbound,returning)
    val active get()=legs.filter {it.status in listOf("open","matched")}
    val section get()=when {
        active.isEmpty()->3
        active.any {!it.date_flexible && it.date<rideToday().toString()}->0
        active.all {it.date_flexible}->2
        else->1
    }
    val nextDate get()=(active.ifEmpty {legs}).minOf {it.date}
}
fun pairDemands(demands:List<Demand>):List<DemandPair> {
    val ids=demands.map {it.id}.toSet()
    return demands.filter {it.return_of_id==null || it.return_of_id !in ids}.map {root ->
        DemandPair(root,demands.firstOrNull {it.return_of_id==root.id})
    }.sortedWith(compareBy<DemandPair> {it.section}.thenComparator {a,b -> if(a.section==3)b.nextDate.compareTo(a.nextDate) else a.nextDate.compareTo(b.nextDate)}.thenBy {it.outbound.id})
}

@Composable fun MyDemandList(state:RideState,vm:RideViewModel,open:(String)->Unit,modifier:Modifier=Modifier) {
    val pairs=remember(state.myDemands) {pairDemands(state.myDemands)}
    var history by rememberSaveable {mutableStateOf(false)}
    var deleting by remember {mutableStateOf<DemandPair?>(null)}
    LazyColumn(modifier.fillMaxWidth(),contentPadding=PaddingValues(bottom=24.dp)) {
        item {MenuRow("出行日历","按日期查看") {open("calendar")}}
        if(pairs.isEmpty())item {EmptyState("还没有出行需求，去找车页面填写")}
        (0..2).forEach {section ->
            val rows=pairs.filter {it.section==section}
            if(rows.isNotEmpty()) {
                item {Text(listOf("待处理","待出行","日期待定")[section],Modifier.padding(horizontal=16.dp,vertical=12.dp),style=MaterialTheme.typography.titleMedium)}
                items(rows,key={it.outbound.id}) {pair ->DemandPairRow(pair,state,vm,open) {deleting=pair}}
            }
        }
        val ended=pairs.filter {it.section==3}
        if(ended.isNotEmpty()) {
            item {TextButton(onClick={history=!history},modifier=Modifier.fillMaxWidth()) {
                Text("已结束 · ${ended.size} 组");Icon(if(history)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null)
            }}
            if(history)items(ended,key={it.outbound.id}) {pair ->DemandPairRow(pair,state,vm,open) {deleting=pair}}
        }
    }
    deleting?.let {pair ->
        val count=pair.legs.size
        ConfirmDialog("删除${if(count>1)"去程和回程" else "这趟需求"}",
            "${pair.outbound.origin} → ${pair.outbound.destination}。${if(count>1)"对应回程也会一起删除。" else ""}若有待确认或已约好订单，会一并取消、释放座位并通知车主。已完成订单与操作历史保留。",
            {deleting=null}) {
                vm.post("demands/${pair.outbound.id}/remove",success="需求已删除，历史记录保留") {deleting=null}
            }
    }
}

@Composable private fun DemandPairRow(pair:DemandPair,state:RideState,vm:RideViewModel,open:(String)->Unit,remove:()->Unit) {
    var menu by rememberSaveable(pair.outbound.id) {mutableStateOf(false)}
    val root=pair.outbound
    Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("${root.origin} → ${root.destination}",style=MaterialTheme.typography.titleMedium)
        Box(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    DemandLeg(root,if(pair.returning!=null)"去程" else "",state,open,Modifier.weight(1f))
                    pair.returning?.let {DemandLeg(it,"回程",state,open,Modifier.weight(1f))}
                }
                Surface(color=BrandSoft,shape=MaterialTheme.shapes.small) {
                    Column {
                        IconButton(onClick={menu=!menu},modifier=Modifier.testTag("demand-add-${root.id}")) {Text("+",fontSize=26.sp,fontWeight=FontWeight.Bold,color=Brand)}
                        IconButton(onClick={if(state.demandPairs)remove()else vm.message("服务端需要更新后才能删除关联需求")},enabled=!state.busy,modifier=Modifier.testTag("demand-remove-${root.id}")) {Text("−",fontSize=26.sp,fontWeight=FontWeight.Bold,color=Danger)}
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(visible=menu,enter=expandHorizontally(expandFrom=Alignment.End)+fadeIn(),exit=shrinkHorizontally(shrinkTowards=Alignment.End)+fadeOut(),modifier=Modifier.align(Alignment.CenterEnd).padding(end=56.dp)) {
                Surface(color=LavenderSoft,shape=MaterialTheme.shapes.small,shadowElevation=4.dp) {
                    Row {
                        TextButton(onClick={
                            if(state.demandPairs) {menu=false;open("reuse-demand/${root.id}/false")}else vm.message("服务端需要更新后才能关联追加行程")
                        }) {Text("再来一趟",fontWeight=FontWeight.Bold)}
                        TextButton(onClick={menu=false;open("reuse-demand/${root.id}/true")},enabled=pair.returning==null && state.demandPairs) {Text(if(pair.returning==null)"添加回程" else "已有回程",fontWeight=FontWeight.Bold)}
                    }
                }
            }
        }
        HorizontalDivider(color=Border)
    }
}

@Composable private fun DemandLeg(d:Demand,label:String,state:RideState,open:(String)->Unit,modifier:Modifier) {
    val editable=d.status=="open" && state.agreements.none {it.occurrence_id==d.id && it.status in listOf("pending","confirmed")}
    Surface(onClick={open(if(editable)"edit-demand/${d.id}"else "demand/${d.id}")},color=CardSurface,shape=MaterialTheme.shapes.small,modifier=modifier.testTag("demand-leg-${d.id}")) {
        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            if(label.isNotBlank())Text(label,style=MaterialTheme.typography.labelMedium,color=Brand)
            Text(d.date,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold)
            Text(if(d.date_flexible)"至 ${d.date_end} · 日期待定"else d.time_window,style=MaterialTheme.typography.bodySmall)
            Text("${d.people}人 · ${rideModeLabel(d.ride_mode)}",style=MaterialTheme.typography.bodySmall,color=TextSecondary)
            StatusTag(d.status)
            if(d.status=="open")TextButton(onClick={open("matches/${d.id}")},contentPadding=PaddingValues(0.dp)) {Text("找车主")}
        }
    }
}
