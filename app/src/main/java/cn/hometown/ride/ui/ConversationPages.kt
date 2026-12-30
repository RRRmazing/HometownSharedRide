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

@Composable private fun conversationForeground():Boolean {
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
            items(listOf("travel","system")) {group ->
                val notices=state.notices.filter {if(group=="travel")it.category in listOf("request","change") else it.category !in listOf("request","change")}
                Surface(shape=MaterialTheme.shapes.medium,color=if(group=="travel")BrandSoft else MintSoft,modifier=Modifier.fillMaxWidth().clickable {open("system-chat/$group")}) {
                    Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                        Row {Text(if(group=="travel")"出行助手" else "系统通知",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);if(notices.any {!it.read})Badge {Text(notices.count {!it.read}.toString())}}
                        Text(notices.maxByOrNull {it.id}?.text ?: if(group=="travel")"约车进展和行程变动" else "账号与系统通知",maxLines=2,color=TextSecondary)
                    }
                }
            }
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

@Composable fun ChatPage(id:Int,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit) {
    val foreground=conversationForeground()
    val conversation=state.conversations.find {it.id==id}
    val rows=if(state.chatId==id)state.chatMessages else emptyList()
    var text by rememberSaveable(id) {mutableStateOf("")}
    var key by rememberSaveable(id) {mutableStateOf(UUID.randomUUID().toString())}
    var recording by remember {mutableStateOf(false)}
    var clip by remember(id) {mutableStateOf<IntentDraftVoice?>(null)}
    val files=remember {mutableListOf<String>()}
    val list=rememberLazyListState()
    var didInitialScroll by remember(id) {mutableStateOf(false)}
    var previousCount by remember(id) {mutableIntStateOf(0)}
    DisposableEffect(id) {vm.enterChat(id,foreground);onDispose {vm.leaveChat(id);files.forEach {File(it).delete()}}}
    LaunchedEffect(id,foreground) {vm.setChatForeground(id,foreground);while(foreground) {delay(4000);vm.loadChat(id)}}
    LaunchedEffect(rows.lastOrNull()?.id) {
        if(rows.isNotEmpty() && (!didInitialScroll || rows.last().sender_id==state.user?.id || (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0)>=previousCount-2)) {list.scrollToItem(rows.size);didInitialScroll=true}
        previousCount=rows.size
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar(conversation?.other_name ?: "对话",back)
        if(conversation!=null)Surface(color=BrandSoft,modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                Text("${conversation.date} · ${conversation.time_window} · ${conversation.people} 人",fontWeight=FontWeight.Bold)
                Text("${conversation.origin} → ${conversation.destination}")
                Row(verticalAlignment=Alignment.CenterVertically) {Text(priceText(conversation.total_price_cents),Modifier.weight(1f),color=Brand);conversation.interest_id?.takeIf {conversation.total_price_cents!=null}?.let {iid->TextButton(onClick={open("interest/$iid")}) {Text("查看搭载意向")}}}
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            item {if(rows.size>=100)TextButton(onClick={vm.loadChat(id,true)}) {Text("加载更早消息")}}
            items(rows,key={it.id}) {m ->
                val own=m.sender_id==state.user?.id
                Row(Modifier.fillMaxWidth(),horizontalArrangement=if(own)Arrangement.End else Arrangement.Start) {
                    Surface(shape=MaterialTheme.shapes.medium,color=if(own)BrandSoft else CardSurface,modifier=Modifier.widthIn(max=300.dp)) {
                        Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                            if(m.duration_ms>0)VoicePlayerButton("语音 · ${(m.duration_ms+999)/1000}秒",vm.chatVoiceSource(id,m.id)) else Text(m.text)
                            Text(displayTime(m.created_at),color=TextSecondary,style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        Surface(color=CardSurface,shadowElevation=3.dp) {
            Column(Modifier.padding(horizontal=RideSpace.page,vertical=RideSpace.small),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    OutlinedTextField(text,{text=limitedCharacters(it,1000);key=UUID.randomUUID().toString()},modifier=Modifier.weight(1f),label={Text("发送消息")},maxLines=4,enabled=!state.busy && !recording)
                    ActionButton(onClick={val sent=text;vm.sendChatText(id,sent,key) {if(text==sent)text=""}},enabled=!state.busy && !recording && text.isNotBlank()) {Text("发送")}
                }
                if(clip==null)VoiceRecorderButton(!state.busy,{newClip->clip=newClip;files.add(newClip.path!!)},{recording=it},vm::message)
                else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    val current=clip!!
                    VoicePlayerButton("试听 ${(current.durationMs+999)/1000}秒",current.path!! to emptyMap(),Modifier.weight(1f))
                    IconButton(onClick={clip=null},enabled=!state.busy) {Icon(Icons.Outlined.Delete,"丢弃这条语音")}
                    ActionButton(onClick={vm.sendChatVoice(id,current) {clip=null}},enabled=!state.busy) {Text("发送语音")}
                }
            }
        }
    }
}


@Composable fun SystemConversationPage(group:String,state:RideState,vm:RideViewModel,back:()->Unit) {
    val foreground=conversationForeground()
    val rows=state.notices.filter {if(group=="travel")it.category in listOf("request","change") else it.category !in listOf("request","change")}.sortedBy {it.id}
    val list=rememberLazyListState()
    LaunchedEffect(rows.count {!it.read},state.busy,foreground) {if(foreground && !state.busy && rows.any {!it.read})vm.readSystemConversation(group)}
    LaunchedEffect(group,foreground) {while(foreground){vm.refreshConversations();delay(5000)}}
    LaunchedEffect(rows.lastOrNull()?.id) {if(rows.isNotEmpty())list.scrollToItem(rows.lastIndex)}
    Column(Modifier.fillMaxSize()) {
        PageBar(if(group=="travel")"出行助手" else "系统通知",back)
        LazyColumn(Modifier.weight(1f),state=list,contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            if(rows.isEmpty())item {EmptyState("暂无通知")}
            items(rows,key={it.id}) {n -> NoticeCard(n,state.busy) {vm.deleteNotice(n.id)}}
        }
    }
}
