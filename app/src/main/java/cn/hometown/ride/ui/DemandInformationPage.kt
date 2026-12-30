package cn.hometown.ride.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import com.google.gson.Gson
import java.util.UUID

private fun Demand.form(reverse:Boolean=false,adding:Boolean=false)=JourneyDraft(
    pickup=if(reverse)dropoff else pickup,dropoff=if(reverse)pickup else dropoff,
    date=if(adding)""else date,time=if(adding)"时间随意"else time_window,
    people=people,note=if(adding)""else note,rideMode=ride_mode,
    flexible=!adding && date_flexible,end=if(adding)""else date_end)

@Composable fun DemandInformationPage(demand:Demand,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit,
    adding:Boolean=false,reverse:Boolean=false) {
    val gson=remember {Gson()}
    val formKey="${demand.id}_${if(reverse)"return"else"repeat"}"
    var json by rememberSaveable(state.user?.id,demand.id,adding,reverse) {mutableStateOf("")}
    var loaded by remember {mutableStateOf(!adding)}
    fun initial()=JourneyEnvelope(items=listOf(demand.form(reverse,adding)))
    val envelope=remember(json) {runCatching {gson.fromJson(json,JourneyEnvelope::class.java)}.getOrNull()?.takeIf {it.items.size==1} ?: initial()}
    val draft=envelope.items.first()
    fun save(next:JourneyEnvelope) {json=gson.toJson(next);if(adding)vm.saveDemandForm(formKey,json)}
    fun change(next:JourneyDraft)=save(envelope.copy(key=UUID.randomUUID().toString(),items=listOf(next)))
    LaunchedEffect(formKey,adding) {
        if(adding && json.isBlank())json=vm.readDemandForm(formKey)
        loaded=true
    }
    var timeOpen by remember {mutableStateOf(false)}
    var discard by remember {mutableStateOf(false)}
    val returning=if(adding)reverse else demand.return_of_id!=null
    val kind=if(returning)"回程"else"去程"
    val repeating=adding && !reverse
    val sourceSeries=groupDemandSeries(state.myDemands).firstOrNull {demand.id in it.references}
    val saved=sourceSeries?.activePairs?.map {it.outbound}.orEmpty().let {rows->
        (if(rows.none {it.id==demand.id})listOf(demand)+rows else rows).sortedWith(compareBy<Demand>{it.date}.thenBy {it.id})
    }
    var deleting by remember {mutableStateOf<Demand?>(null)}
    fun submit() {
        if(!adding)vm.put("demands/${demand.id}",draft.payload()+mapOf("origin" to demand.origin,"destination" to demand.destination,
            "visibility" to demand.visibility,"selected_drivers" to demand.selected_drivers,"edit_places" to false),"这趟${kind}已修改",back)
        else {
            // Places always follow the latest source, even when an older form draft was restored.
            val fresh=draft.copy(pickup=if(reverse)demand.dropoff else demand.pickup,dropoff=if(reverse)demand.pickup else demand.dropoff)
            vm.publishJourneys(buildMap<String,Any> {
                put("title","出行需求");put("items",listOf(fresh.payload()));put("request_key",envelope.key)
                put("source_occurrence_id",demand.id);if(reverse)put("return_of_id",demand.id)
            }) {
                save(initial())
                if(reverse)back()
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        PageBar(if(adding)if(reverse)"添加回程"else"再来一趟"else"修改这趟$kind",back)
        if(!loaded)LinearProgressIndicator(Modifier.fillMaxWidth())
        else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            if(adding && reverse)Text("对应去程：${demand.date}",style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val narrow=maxWidth<300.dp || LocalDensity.current.fontScale>1.25f
                @Composable fun modes() {
                    FilterChip(selected=draft.rideMode!="charter",onClick={change(draft.copy(rideMode="carpool"))},label={Text("拼车")})
                    FilterChip(selected=draft.rideMode=="charter",onClick={change(draft.copy(rideMode="charter"))},label={Text("包整车")})
                }
                @Composable fun people() {
                    Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.testTag("demand-form-people")) {
                        IconButton(onClick={change(draft.copy(people=draft.people-1))},enabled=draft.people>1) {Icon(Icons.Outlined.Remove,"减少人数")}
                        Text("${draft.people}人")
                        IconButton(onClick={change(draft.copy(people=draft.people+1))},enabled=draft.people<7) {Icon(Icons.Outlined.Add,"增加人数")}
                    }
                }
                if(narrow)Column {
                    Row(horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {modes()}
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.CenterEnd) {people()}
                } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    modes();Spacer(Modifier.weight(1f));people()
                }
            }
            TextButton(onClick={timeOpen=true},contentPadding=PaddingValues(0.dp),modifier=Modifier.fillMaxWidth().heightIn(min=RideSpace.control)) {
                Icon(Icons.Outlined.Schedule,null);Text(journeyDate(draft),Modifier.weight(1f).padding(start=RideSpace.small))
            }
            PassengerNote(draft.note) {change(draft.copy(note=it))}
            ActionButton(onClick=::submit,enabled=draft.valid() && !state.busy,modifier=Modifier.fillMaxWidth()) {
                Text(if(repeating)"添加"else"保存这趟$kind")
            }
            if(!adding)DemandOperations(demand,state,vm,back,open)
            else if(reverse)TextButton(onClick={discard=true},enabled=!state.busy,modifier=Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Outlined.Cancel,null,tint=Danger);Text("取消这趟回程",color=Danger)
            }
            if(repeating) {
                Spacer(Modifier.height(RideSpace.small))
                Text("已保存的去程",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                saved.forEach {d->key(d.id) {
                    val anchor=d.id==demand.id
                    Surface(color=if(anchor)FixedAreaSurface else androidx.compose.ui.graphics.Color.Transparent,shape=MaterialTheme.shapes.small,
                        border=BorderStroke(1.dp,if(anchor)Brand else DemandOutline),modifier=Modifier.fillMaxWidth().testTag("saved-outbound-${d.id}")) {
                        Column(Modifier.padding(RideSpace.gap),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                Text(d.date,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                                if(state.myDemands.any {it.return_of_id==d.id})Text("已添加回程",color=Success,style=MaterialTheme.typography.labelMedium)
                            }
                            Text("${d.time_window} · ${d.people}人 · ${rideModeLabel(d.ride_mode)}",style=MaterialTheme.typography.bodyMedium)
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                TextButton(onClick={open(if(d.status=="open" && state.agreements.none {it.occurrence_id==d.id && it.status in listOf("pending","confirmed")})"edit-demand/${d.id}"else"demand/${d.id}")},enabled=!state.busy,contentPadding=PaddingValues(0.dp)) {Text("查看编辑")}
                                TextButton(onClick={deleting=d},enabled=!anchor && !state.busy && d.status in listOf("open","matched"),modifier=Modifier.padding(start=RideSpace.gap).testTag("saved-remove-${d.id}")) {Text("取消",color=if(anchor)TextSecondary.copy(alpha=.4f)else Danger)}
                                Spacer(Modifier.weight(1f))
                                if(state.myDemands.none {it.return_of_id==d.id} && d.status in listOf("open","matched"))TextButton(onClick={open("reuse-demand/${d.id}/true")},enabled=!state.busy && state.demandPairs,contentPadding=PaddingValues(0.dp)) {Text("添加回程")}
                            }
                        }
                    }
                }}
            }
        }
    }
    if(timeOpen)JourneyScheduleSheet(draft,{change(it);timeOpen=false}) {timeOpen=false}
    if(discard)DemandCancelDialog("取消这趟回程草稿","尚未保存的回程内容将清除，对应去程保留。",{discard=false},dismissLabel="继续填写") {save(initial());discard=false;back()}
    deleting?.let {d->DemandRemovalDialog(d,state,vm,{deleting=null}) {deleting=null}}
}

@Composable internal fun DemandOperations(d:Demand,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit) {
    var deleting by remember {mutableStateOf(false)}
    val kind=if(d.return_of_id==null)"去程"else"回程"
    if(d.return_of_id==null)SecondaryButton(onClick={open("reuse-demand/${d.id}/false")},enabled=!state.busy && state.demandPairs,modifier=Modifier.fillMaxWidth()) {Text("再来一趟")}
    if(d.status in listOf("open","matched"))Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
        TextButton(onClick={deleting=true},enabled=!state.busy && state.demandPairs,modifier=Modifier.testTag("remove-demand-${d.id}")) {
            Icon(Icons.Outlined.Cancel,null,tint=Danger);Text("取消这趟$kind",color=Danger)
        }
    }
    if(deleting)DemandRemovalDialog(d,state,vm,{deleting=false}) {deleting=false;back()}
}

@Composable private fun DemandRemovalDialog(d:Demand,state:RideState,vm:RideViewModel,close:()->Unit,done:()->Unit) {
    val both=d.return_of_id==null && state.myDemands.any {it.return_of_id==d.id}
    DemandCancelDialog(if(both)"取消去程和回程"else if(d.return_of_id!=null)"取消这趟回程"else"取消这趟去程",
        "${d.date} · ${placeTitle(d.pickup).ifBlank {d.origin}} → ${placeTitle(d.dropoff).ifBlank {d.destination}}。"+
            (if(both)"取消去程会连同对应的回程一起取消。"else if(d.return_of_id!=null)"只取消回程，去程保留。"else"仅取消这趟去程，其他去程保留。")+
            (if(d.status=="matched" || (both && state.myDemands.any {it.return_of_id==d.id && it.status=="matched"}))"你已经和车主商量好取消了吗？请先与车主沟通。"else "")+
                "相关待确认或已约好订单会取消，释放座位并通知车主；已完成订单与历史保留。",close,dismissLabel="暂不取消") {
        if(!state.busy)vm.post("demands/${d.id}/remove",success=if(both)"去程和回程已取消"else"这趟${if(d.return_of_id==null)"去程"else"回程"}已取消",onSuccess=done)
    }
}

@Composable private fun DemandCancelDialog(title:String,text:String,onDismiss:()->Unit,dismissLabel:String="暂不取消",onConfirm:()->Unit) {
    AlertDialog(onDismissRequest=onDismiss,title={Text(title)},text={Text(text)},
        confirmButton={TextButton(onClick={onConfirm();onDismiss()}) {Text("确认取消")}},
        dismissButton={TextButton(onClick=onDismiss) {Text(dismissLabel)}})
}
