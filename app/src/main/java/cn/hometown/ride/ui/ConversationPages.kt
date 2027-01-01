package cn.hometown.ride.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable internal fun conversationForeground():Boolean {
    val context=androidx.compose.ui.platform.LocalContext.current
    val lifecycle=(context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    var foreground by remember(lifecycle) {mutableStateOf(lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) ?: true)}
    DisposableEffect(lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver {_,_->foreground=lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) ?: true}
        lifecycle?.addObserver(observer)
        onDispose {lifecycle?.removeObserver(observer)}
    }
    return foreground
}

@Composable fun ConversationTypeFilter(selected:String,options:List<String>,change:(String)->Unit) {
    var expanded by remember {mutableStateOf(false)}
    Box {
        OutlinedButton(onClick={expanded=true},shape=MaterialTheme.shapes.small,
            modifier=Modifier.heightIn(min=RideSpace.control).semantics {contentDescription="筛选对话性质"}) {
            Text(selected,maxLines=1)
            Spacer(Modifier.width(RideSpace.small))
            Icon(Icons.Outlined.ExpandMore,null)
        }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
            options.forEach {option->DropdownMenuItem(text={Text(option)},onClick={change(option);expanded=false})}
        }
    }
}

@Composable fun ConversationListPage(state:RideState,vm:RideViewModel,open:(String)->Unit,active:Boolean) {
    if (state.user?.isAdmin == true) {
        LaunchedEffect(active) { if (active) vm.refresh() }
        AdminApplicationsPage(state, vm, open)
        return
    }
    val foreground=conversationForeground()
    val kinds=conversationKinds(state.user?.isDriver==true)
    var kind by rememberSaveable(state.user?.id,state.user?.role) {mutableStateOf("全部")}
    var tripId by rememberSaveable(state.user?.id) {mutableStateOf<Int?>(null)}
    var chooseTrip by remember {mutableStateOf(false)}
    val listState=rememberLazyListState()
    val conversations=sortedConversations(state.conversations.filter {kind=="全部" || if(kind=="指定行程")tripId!=null && conversationTripId(it,state)==tripId else conversationKind(it,state)==kind})
    val trips=state.myTrips.filter {it.status!="cancelled"}.sortedWith(compareByDescending<Trip> {t->state.conversations.any {conversationTripId(it,state)==t.id}}.thenBy {it.date+it.time_window}.thenBy {it.id})
    val selectedTrip=trips.firstOrNull {it.id==tripId}
    LaunchedEffect(kind,tripId) {listState.scrollToItem(0)}
    LaunchedEffect(active,foreground) {while(active && foreground) {vm.refreshConversations();delay(5000)}}
    Column(Modifier.fillMaxSize()) {
        val actions:@Composable RowScope.()->Unit = {
            IconButton(onClick=vm::refreshConversations) {Icon(Icons.Outlined.Refresh,"刷新对话")}
            ConversationTypeFilter(kind,kinds) {kind=it;if(it=="指定行程" && selectedTrip==null)chooseTrip=true}
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if(maxWidth<380.dp || LocalDensity.current.fontScale>1.2f) Column {
                PageBar("对话")
                Row(Modifier.fillMaxWidth().padding(horizontal=RideSpace.page),horizontalArrangement=Arrangement.End,content=actions)
            } else PageBar("对话",action=actions)
        }
        if(kind=="指定行程")OutlinedButton(onClick={chooseTrip=true},modifier=Modifier.fillMaxWidth().padding(horizontal=RideSpace.page),shape=MaterialTheme.shapes.small) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                Text(selectedTrip?.let {"${it.date} · ${it.time_window}"} ?: "选择行程")
                selectedTrip?.let {Text("${it.origin} → ${it.destination}",style=MaterialTheme.typography.bodySmall,maxLines=2)}
            }
            Icon(Icons.Outlined.ExpandMore,"选择指定行程")
        }
        LazyColumn(state=listState,contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            // Stable first item keeps the viewport at the actual top when messages reorder.
            item(key="conversation-top") {Spacer(Modifier.height(1.dp))}
            val incoming=state.transfers.filter {(kind=="全部" || kind=="有效订单") && it.target_driver_id==state.user?.id && it.status=="pending"}
            val familiar=state.vouchRequests.filter {kind=="全部" || kind=="熟人认证"}
            if(conversations.isEmpty() && familiar.isEmpty() && incoming.isEmpty())item {EmptyState(if(kind=="指定行程" && selectedTrip==null)"选择行程查看相关对话"else"暂无符合筛选的对话或申请")}
            items(conversations,key={"conversation-${it.id}"}) {c -> ConversationRow(c,state.busy,{open("chat/${c.id}")},stops=if(state.user?.isPassenger==true)passengerStops(state,c.occurrence_id)else null,kind=conversationKind(c,state),pin={vm.pinConversation(c)}) {vm.deleteConversation(c.id)} }
            items(familiar,key={"familiar-${it.id}"}) {r->
                ConversationRow(Conversation(id=-r.id,other_name=r.source_name,last_text=r.note,unread=1),state.busy,{open("familiar-request/${r.id}")},caption="申请熟人认证",kind="熟人认证") {vm.post("vouches/${r.id}/ignore",success="已忽略熟人认证申请")}
            }
            items(incoming,key={"transfer-${it.id}"}) {tr->Surface(color=BrandSoft,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth().clickable {open("handover/${tr.id}")}) {
                Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Row(horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {Text(bracketedName(tr.source_driver_name ?: "车主"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Text("有效订单 · 乘客移交",color=TextSecondary,style=MaterialTheme.typography.labelSmall)}
                    tr.source_driver_name?.takeIf {it.isNotBlank()}?.let {Text("【$it】发来乘客移交")}
                    tr.passenger_name?.takeIf {it.isNotBlank()}?.let {Text("乘客：$it")}
                    Text("${tr.date} · ${tr.people} 人 · ${tr.origin} → ${tr.destination}")
                    Text(tr.note.ifBlank {"请核对后决定是否接收，原订单继续有效"},color=TextSecondary)
                }
            }}
        }
    }
    if(chooseTrip)AlertDialog(onDismissRequest={chooseTrip=false},title={Text("指定行程")},text={
        LazyColumn(Modifier.heightIn(max=400.dp),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            if(trips.isEmpty())item {Text("暂无可选行程")}
            items(trips,key={it.id}) {t->Surface(color=if(t.id==tripId)BrandSoft else CardSurface,shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth().clickable {tripId=t.id;chooseTrip=false}) {
                Column(Modifier.padding(RideSpace.gap),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Text("${t.date} · ${t.time_window}",style=MaterialTheme.typography.titleMedium)
                    Text("${t.origin} → ${t.destination}",maxLines=2)
                }
            }}
        }
    },confirmButton={TextButton(onClick={chooseTrip=false}) {Text("关闭")}})
}

@Composable private fun ConversationRow(c:Conversation,busy:Boolean,open:()->Unit,caption:String="${c.date} · ${c.origin} → ${c.destination}",stops:PassengerStops?=null,kind:String="",pin:(()->Unit)?=null,delete:()->Unit) {
    var expanded by remember(c.id) {mutableStateOf(false)}
    var offset by remember(c.id) {mutableFloatStateOf(0f)}
    var settling by remember(c.id) {mutableStateOf<Job?>(null)}
    val scope=rememberCoroutineScope()
    val controlsWidth=if(pin==null)80.dp else 160.dp
    val width=with(LocalDensity.current){controlsWidth.toPx()}
    fun settle(target:Boolean) {
        expanded=target;settling?.cancel()
        settling=scope.launch {animate(offset,if(target)-width else 0f,animationSpec=tween(180)) {value,_->offset=value}}
    }
    val remove:()->Unit={settle(false);delete()}
    val togglePin:()->Unit={settle(false);pin?.invoke()}
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Row(Modifier.align(Alignment.CenterEnd).width(controlsWidth),verticalAlignment=Alignment.CenterVertically) {
            if(pin!=null)TextButton(onClick=togglePin,enabled=!busy && expanded,modifier=Modifier.width(80.dp).heightIn(min=64.dp)) {Text(if(c.pinned)"取消置顶"else"置顶",color=Brand)}
            TextButton(onClick=remove,enabled=!busy && expanded,modifier=Modifier.width(80.dp).heightIn(min=64.dp)) {Text("删除",color=Danger)}
        }
        Surface(shape=MaterialTheme.shapes.medium,color=if(c.pinned)BrandSoft else CardSurface,modifier=Modifier.fillMaxWidth().graphicsLayer {translationX=offset}.testTag("conversation-${c.id}").semantics {
            customActions=listOf(CustomAccessibilityAction("删除对话") {if(!busy)remove();!busy})+if(pin==null)emptyList() else listOf(CustomAccessibilityAction(if(c.pinned)"取消置顶"else"置顶对话") {if(!busy)togglePin();!busy})
        }.pointerInput(c.id,busy,width) {
            if(!busy)detectHorizontalDragGestures(onDragStart={settling?.cancel()},onDragCancel={settle(expanded)},onDragEnd={settle(offset < -width*.35f)}) {change,amount->change.consume();offset=(offset+amount).coerceIn(-width,0f)}
        }) {
            Column(Modifier.clickable(enabled=!expanded,onClick=open).padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Text(bracketedName(c.other_name),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    if(c.pinned)Icon(Icons.Outlined.PushPin,"已置顶",Modifier.size(16.dp),tint=Brand)
                    if(kind.isNotBlank())Text(kind,color=TextSecondary,style=MaterialTheme.typography.labelSmall)
                    if(c.unread>0)Badge {Text(c.unread.toString())}
                }
                if(stops!=null) {
                    Text("${c.date} · ${c.time_window} · ${c.people} 人",color=TextSecondary,style=MaterialTheme.typography.bodySmall)
                    PassengerPlaces(stops,compact=true)
                } else Text(caption,maxLines=2,color=TextSecondary)
                Text(c.last_text,maxLines=2)
            }
        }
    }
}

@Composable fun FamiliarRequestPage(request:VouchRequest,state:RideState,vm:RideViewModel,back:()->Unit) {
    Column(Modifier.fillMaxSize()) {
        PageBar("熟人认证申请",back)
        Column(Modifier.weight(1f).padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            Text("【${request.source_name}】申请与你进行熟人认证",style=MaterialTheme.typography.titleLarge)
            if(request.note.isNotBlank())Text(request.note)
            Text("同意后，双方的公开主页会显示认识关系。",color=TextSecondary)
        }
        Row(Modifier.fillMaxWidth().padding(RideSpace.page), horizontalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            OutlinedButton(onClick={vm.post("vouches/${request.id}/ignore",success="已忽略熟人认证申请",onSuccess=back)},enabled=!state.busy,modifier=Modifier.weight(1f)) {Text("忽略")}
            ActionButton(onClick={vm.post("vouches/${request.id}/accept",success="已通过熟人认证",onSuccess=back)},enabled=!state.busy,modifier=Modifier.weight(1f)) {Text("同意")}
        }
    }
}

@Composable internal fun OrderEventMessage(message:ChatMessage,state:RideState,vm:RideViewModel,open:(String)->Unit) {
    val data=message.payload
    Text(if(data.transfer_id!=null)"变更车主"else"订单进展",style=MaterialTheme.typography.labelLarge,color=Brand)
    Text(message.text)
    if(data.new_driver_name.isNotBlank())Text("新车主：${data.new_driver_name}",fontWeight=FontWeight.SemiBold)
    if(data.transfer_status=="pending")Text("等待新车主确认 · 原订单继续有效",color=TextSecondary)
    if(data.transfer_status=="rejected")Text("对方未接收移交 · 原订单继续有效",color=TextSecondary)
    if(data.transfer_status=="cancelled")Text("这次变更已取消",color=TextSecondary)
    if(data.event=="handover_accepted" && data.conversation_id!=null) {
        Text("请及时联系新车主",color=Brand)
        ContactBlock(data.contact_phone,data.contact_wechat,{open("chat/${data.conversation_id}")},!state.busy)
    }
    data.agreement_id?.takeIf {id->state.agreements.any {it.id==id}}?.let {id->TextButton(onClick={open("ride/$id")}) {Text("查看订单")}}
}
