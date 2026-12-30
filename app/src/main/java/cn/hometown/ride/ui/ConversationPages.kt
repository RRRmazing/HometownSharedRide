package cn.hometown.ride.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.delay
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

@Composable fun ConversationListPage(state:RideState,vm:RideViewModel,open:(String)->Unit,active:Boolean) {
    val foreground=conversationForeground()
    LaunchedEffect(active,foreground) {while(active && foreground) {vm.refreshConversations();delay(5000)}}
    Column(Modifier.fillMaxSize()) {
        PageBar("对话",action={IconButton(onClick=vm::refreshConversations) {Icon(Icons.Outlined.Refresh,"刷新对话")}})
        LazyColumn(contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            if(state.conversations.isEmpty())item {EmptyState("暂无车主或乘客对话，可从搭载意向进入交流")}
            items(state.conversations,key={it.id}) {c -> Surface(shape=MaterialTheme.shapes.medium,color=CardSurface,modifier=Modifier.fillMaxWidth().clickable {open("chat/${c.id}")}) {
                Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {Text(c.other_name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);if(c.unread>0)Badge {Text(c.unread.toString())}}
                    Text("${c.date} · ${c.origin} → ${c.destination}",maxLines=2,color=TextSecondary)
                    Text(c.last_text,maxLines=2)
                }
            } }
        }
    }
}

@Composable internal fun OrderEventMessage(message:ChatMessage,state:RideState,vm:RideViewModel,open:(String)->Unit) {
    val data=message.payload
    Text(if(data.transfer_id!=null)"变更车主"else"订单进展",style=MaterialTheme.typography.labelLarge,color=Brand)
    Text(message.text)
    if(data.new_driver_name.isNotBlank())Text("新车主：${data.new_driver_name}",fontWeight=FontWeight.SemiBold)
    if(data.transfer_status=="pending")Text("等待新车主确认 · 原订单继续有效",color=TextSecondary)
    if(data.transfer_status=="rejected")Text("新车主未接替 · 原订单继续有效",color=TextSecondary)
    if(data.transfer_status=="cancelled")Text("这次变更已取消",color=TextSecondary)
    if(data.event=="handover_accepted" && data.conversation_id!=null) {
        Text("请及时联系新车主",color=Brand)
        ContactBlock(data.contact_phone,data.contact_wechat,{open("chat/${data.conversation_id}")},!state.busy)
    }
    data.agreement_id?.takeIf {id->state.agreements.any {it.id==id}}?.let {id->TextButton(onClick={open("ride/$id")}) {Text("查看订单")}}
}
