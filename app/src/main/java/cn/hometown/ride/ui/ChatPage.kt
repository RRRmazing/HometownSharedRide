package cn.hometown.ride.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable fun ChatPage(id:Int,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit) {
    val foreground=conversationForeground()
    val conversation=state.conversations.find {it.id==id}
    val rows=if(state.chatId==id)state.chatMessages else emptyList()
    val list=rememberLazyListState()
    var didScroll by remember(id) {mutableStateOf(false)}
    var previous by remember(id) {mutableIntStateOf(0)}
    var recording by remember {mutableStateOf<ChatRecording?>(null)}
    var mapMode by remember {mutableStateOf("")}
    var locationMessage by remember {mutableStateOf<ChatMessage?>(null)}
    var exitAction by remember {mutableStateOf<(() -> Unit)?>(null)}
    var withdraw by remember {mutableStateOf(false)}
    val sharing=state.sharingChatId==id
    val otherSharing=state.chatLocations.any {it.user_id!=state.user?.id}
    fun leave(action:()->Unit) {if(sharing)exitAction=action else action()}
    val navigate:(String)->Unit={route->leave {open(route)}}
    DisposableEffect(id) {vm.enterChat(id,foreground);onDispose {vm.leaveChat(id)}}
    LaunchedEffect(id,foreground) {vm.setChatForeground(id,foreground);while(foreground) {delay(4000);vm.loadChat(id)}}
    LaunchedEffect(rows.lastOrNull()?.id) {
        if(rows.isNotEmpty() && (!didScroll || rows.last().sender_id==state.user?.id || (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0)>=previous-2)){list.scrollToItem(rows.size);didScroll=true}
        previous=rows.size
    }
    BackHandler {if(mapMode.isNotEmpty())mapMode="" else if(locationMessage!=null)locationMessage=null else leave(back)}
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            PageBar(conversation?.other_name ?: "对话",{leave(back)},action={
                if(state.user?.isDriver==true && conversation?.interest_id!=null && state.interests.any {it.id==conversation.interest_id && it.status=="open"})TextButton(onClick={withdraw=true},enabled=!state.busy) {Text("取消意向")}
            })
            if(sharing || otherSharing)Surface(color=MintSoft,modifier=Modifier.fillMaxWidth().clickable {mapMode="share"}) {
                Row(Modifier.padding(horizontal=RideSpace.page,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.LocationOn,null,tint=Success)
                    Text(if(sharing && otherSharing)"你和对方在共享位置"else if(sharing)"你正在共享位置"else"对方正在共享位置",Modifier.weight(1f),color=Success)
                    Icon(Icons.Outlined.ChevronRight,"查看共享位置",tint=Success)
                }
            }
            if(conversation!=null)Surface(color=BrandSoft,modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Text("${conversation.date}${if(conversation.date_flexible)" 至 ${conversation.date_end} · 日期待定"else""} · ${conversation.time_window} · ${conversation.people} 人")
                    if(state.user?.isPassenger==true) PassengerPlaces(passengerStops(state,conversation.occurrence_id),compact=true)
                    else Text("${conversation.origin} → ${conversation.destination}")
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(priceText(conversation.total_price_cents),Modifier.weight(1f),color=Brand)
                        if(conversation.can_confirm_date)TextButton(onClick={navigate("confirm-date/${conversation.occurrence_id}")}) {Text("确定时间")}
                        conversation.interest_id?.takeIf {conversation.total_price_cents!=null}?.let {iid->TextButton(onClick={navigate("interest/$iid")}) {Text(if(hasConversationOrder(conversation,state))"查看行程订单"else"查看搭载意向")}}
                    }
                    if(state.user?.isDriver==true) {
                        val request=state.agreements.filter {it.occurrence_id==conversation.occurrence_id && it.driver_id==state.user.id && it.status=="pending"}.maxByOrNull {it.id}
                        if(request!=null)TextButton(onClick={navigate(if(request.source=="driver_offer")"offer/${request.id}"else"ride/${request.id}")}) {Text(if(request.source=="driver_offer")"查看我的搭载意向"else"查看乘客请求并报价")}
                        else if(state.interests.none {it.occurrence_id==conversation.occurrence_id && it.source=="driver_interest" && it.status=="open"})state.demands.firstOrNull {it.id==conversation.occurrence_id && it.status=="open"}?.let {d->TextButton(onClick={navigate("quote/${d.id}")}) {Text("回复搭载意向与报价")}}
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
                item {if(rows.size>=100)TextButton(onClick={vm.loadChat(id,true)}) {Text("加载更早消息")}}
                items(rows,key={it.id}) {m->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(m.sender_id==state.user?.id)Arrangement.End else Arrangement.Start) {
                        Surface(shape=MaterialTheme.shapes.medium,color=if(m.sender_id==state.user?.id)BrandSoft else CardSurface,modifier=Modifier.widthIn(max=300.dp)) {
                            Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                                when {
                                    m.kind=="order_event"->OrderEventMessage(m,state,vm,navigate)
                                    m.duration_ms>0->VoicePlayerButton("语音 · ${(m.duration_ms+999)/1000}秒",vm.chatVoiceSource(id,m.id))
                                    m.kind=="image"->ChatPhoto(id,m.id,vm)
                                    m.kind=="location"->Column(Modifier.widthIn(min=160.dp).clickable {locationMessage=m}) {Text(m.payload.title.ifBlank {"位置"},style=MaterialTheme.typography.titleMedium);Text(m.payload.address,color=TextSecondary);Icon(Icons.Outlined.LocationOn,"查看位置",Modifier.padding(top=8.dp),tint=Brand)}
                                    m.kind=="share_event"->TextButton(onClick={mapMode="share"}) {Icon(Icons.Outlined.LocationOn,null);Text(m.text)}
                                    else->Text(m.text)
                                }
                                Text(displayTime(m.created_at),color=TextSecondary,style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            ChatComposer(id,state,vm,{shared->mapMode=if(shared)"share"else"send"},{recording=it})
        }
        if(mapMode=="share")SharedChatMap(id,state,vm,{mapMode=""})
        if(mapMode=="send")Surface(Modifier.fillMaxSize()) {MapPicker(state,vm,"",onSelect={value->
            val place=savedPlace(value)
            if(place!=null)vm.sendChatPlace(id,place) {mapMode=""}else vm.message("请选择带坐标的地图位置")
        },selectionLabel="发送",close={mapMode=""})}
        locationMessage?.let {m->val point=m.payload
            Surface(Modifier.fillMaxSize()) {Column(Modifier.navigationBarsPadding()) {PageBar(point.title.ifBlank {"位置"},{locationMessage=null});Box(Modifier.weight(1f)) {
                if(cn.hometown.ride.BuildConfig.AMAP_ANDROID_KEY.isNotBlank() && vm.mapConsent.collectAsState().value && point.latitude!=null && point.longitude!=null)NativeMap(Modifier.fillMaxSize(),com.amap.api.maps.model.LatLng(point.latitude,point.longitude),0,true,originLabel=point.title,onPoint={_,_->})
                else Text("${point.latitude}, ${point.longitude}",Modifier.padding(RideSpace.page))
            };Text(point.address,Modifier.padding(RideSpace.page))}}
        }
        recording?.let {RecordingOverlay(it)}
    }
    exitAction?.let {action->ConfirmDialog("结束位置共享","离开会话，位置共享也会结束，确定离开？",{exitAction=null}) {vm.stopChatSharing(id);exitAction=null;action()}}
    if(withdraw)ConfirmDialog("取消意向","取消这次搭载意向，已有对话会保留。",{withdraw=false}) {
        conversation?.interest_id?.let {iid->
            val pending=state.agreements.filter {it.occurrence_id==conversation.occurrence_id && it.driver_id==state.user?.id && it.status=="pending"}.maxByOrNull {it.id}
            vm.withdrawSentIntent(iid,pending?.id) {}
        };withdraw=false
    }
}

@Composable private fun ChatPhoto(cid:Int,mid:Int,vm:RideViewModel) {
    var revision by remember {mutableIntStateOf(0)}
    var full by remember {mutableStateOf(false)}
    val bitmap by produceState<android.graphics.Bitmap?>(null,cid,mid,revision) {value=runCatching {withContext(Dispatchers.IO) {vm.chatImage(cid,mid).let {BitmapFactory.decodeByteArray(it,0,it.size)}}}.getOrNull()}
    if(bitmap!=null)Image(bitmap!!.asImageBitmap(),"聊天图片",Modifier.widthIn(max=240.dp).heightIn(max=240.dp).clickable {full=true})
    else TextButton(onClick={revision++}) {Text("加载图片 / 点击重试")}
    if(full)androidx.compose.ui.window.Dialog(onDismissRequest={full=false},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize().clickable {full=false},color=androidx.compose.ui.graphics.Color.Black) {Box(contentAlignment=Alignment.Center) {bitmap?.let {Image(it.asImageBitmap(),"聊天图片大图",Modifier.fillMaxWidth())}}}
    }
}
