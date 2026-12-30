package cn.hometown.ride.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Call
import androidx.compose.ui.platform.LocalContext

fun orderExpired(a:Agreement, now:java.time.LocalDateTime):Boolean = runCatching {
    val times=Regex("\\d{1,2}:\\d{2}").findAll(a.pickup_time.ifBlank {a.time_window}).map {it.value}.toList()
    val date=java.time.LocalDate.parse(a.date)
    if(times.isEmpty()) now.toLocalDate()>date else now>date.atTime(java.time.LocalTime.parse(times.last().padStart(5,'0')))
}.getOrDefault(false)

private val INTERNAL_HISTORY_MARKER = Regex("^[a-z][a-z0-9_]*:[a-z0-9_]*v[0-9]+$")

/** 约定历史显示文案；内部标记不展示，旧版记录文案统一为当前说法。 */
fun agreementHistoryText(action: String): String? = when {
    INTERNAL_HISTORY_MARKER.matches(action) -> null
    action.isBlank() -> null
    action == "确认乘车，计入座位" -> "车主接单"
    action == "取消乘车约定" -> "取消订单"
    action == "车主取消行程" -> "车主取消订单"
    action == "乘客取消本次需求" || action == "乘客删除出行需求" -> "乘客取消订单"
    action.startsWith("接替车主，原行程 ") -> "车主转移订单给新车主"
    else -> action
}

@Composable fun OrderCard(a: Agreement, busy: Boolean, delete: () -> Unit, open: () -> Unit) {
    var now by remember { mutableStateOf(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))) }
    LaunchedEffect(a.id) { while(true) { now=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")); kotlinx.coroutines.delay(15000) } }
    val expired=orderExpired(a,now)
    val removable=expired && !busy
    var expanded by remember(a.id) { mutableStateOf(false) }
    var offset by remember(a.id) { mutableFloatStateOf(0f) }
    var settling by remember(a.id) { mutableStateOf<Job?>(null) }
    val scope=rememberCoroutineScope()
    val width = with(LocalDensity.current) { 96.dp.toPx() }
    fun settle(open:Boolean) {
        expanded=open
        settling?.cancel()
        settling=scope.launch {animate(offset,if(open)-width else 0f,animationSpec=tween(180)) {value,_->offset=value}}
    }
    Box(Modifier.fillMaxWidth().padding(horizontal=RideSpace.page,vertical=RideSpace.small).clipToBounds()) {
        TextButton(onClick=delete, enabled=removable && expanded, modifier=Modifier.align(Alignment.CenterEnd).width(96.dp).heightIn(min=64.dp)) {
            Text("移除记录", color=if(removable) Danger else TextSecondary)
        }
        Surface(shape=RoundedCornerShape(RideShape.order), color=if(expired) MaterialTheme.colorScheme.surfaceVariant else CardSurface, modifier=Modifier.fillMaxWidth().graphicsLayer {translationX=offset}.testTag("notice-${a.id}").semantics {
            customActions=listOf(CustomAccessibilityAction("从列表移除记录") { if (removable) delete(); removable })
        }.pointerInput(a.id,busy,width) {
            if (!busy) detectHorizontalDragGestures(onDragStart={settling?.cancel()},onDragCancel={settle(expanded)},onDragEnd={settle(offset < -width*.35f)}) {change,amount ->change.consume();offset=(offset+amount).coerceIn(-width,0f)}
        }) {
            Column(Modifier.clickable(enabled=!expanded,onClick=open).padding(RideSpace.card), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                val status=if(expired) "已过出发时间" else if(a.status=="pending") "待确认" else "正在生效"
                val statusColor=when { expired -> TextSecondary; a.status=="pending" -> Attention; else -> Success }
                val departure=a.pickup_time.ifBlank {a.time_window}
                val largeText=LocalDensity.current.fontScale>1.2f
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if(largeText || maxWidth<260.dp) Column(verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(a.date,Modifier.weight(1f),fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(status,color=statusColor,style=MaterialTheme.typography.labelLarge,maxLines=1,softWrap=false)
                        }
                        Text(departure,color=TextSecondary,maxLines=1,overflow=TextOverflow.Ellipsis)
                    } else Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(a.date,fontWeight=FontWeight.Bold,maxLines=1)
                        Spacer(Modifier.width(16.dp))
                        Text(departure,Modifier.weight(1f),color=TextSecondary,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(status,color=statusColor,style=MaterialTheme.typography.labelLarge,maxLines=1,softWrap=false)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        RoutePoint(placeTitle(a.pickup.ifBlank {a.origin}), Brand, expired)
                        RoutePoint(placeTitle(a.dropoff.ifBlank {a.destination}), Success, expired)
                    }
                    Text("${a.people} 人", color=TextSecondary, style=MaterialTheme.typography.bodyMedium, maxLines=1, softWrap=false)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("车主：${a.driver_name}", Modifier.weight(1f), color=if(expired) TextSecondary else DriverWarm, maxLines=1, overflow=TextOverflow.Ellipsis)
                    Text(priceText(a.total_price_cents), color=if(expired) TextSecondary else Brand, fontWeight=FontWeight.Bold)
                }
            }
        }
    }
}

@Composable private fun RoutePoint(text: String, dot: Color, expired: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(7.dp).background(if(expired) TextSecondary else dot, CircleShape))
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if(expired) TextSecondary else TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable fun ContactBlock(phone:String,wechat:String,onChat:(()->Unit)?=null,chatEnabled:Boolean=true) {
    val context=LocalContext.current
    if(phone.isBlank() && wechat.isBlank() && onChat==null)return
    Surface(color=BrandSoft,shape=MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("联系对方",style=MaterialTheme.typography.titleMedium)
            if(onChat!=null)Row(verticalAlignment=Alignment.CenterVertically) {
                Text("对话：")
                FilledTonalButton(onClick=onChat,enabled=chatEnabled,colors=ButtonDefaults.filledTonalButtonColors(containerColor=CardSurface,contentColor=Brand),modifier=Modifier.weight(1f)) {Icon(Icons.Outlined.ChatBubbleOutline,null);Spacer(Modifier.width(8.dp));Text("点击进入APP内对话")}
            }
            if(phone.isNotBlank())ContactLine("电话：点击拨打",phone,"电话号码") {dial(context,phone)}
            if(wechat.isNotBlank())ContactLine("微信号：$wechat",wechat,"微信号")
        }
    }
}
@Composable private fun ContactLine(label:String,value:String,kind:String,click:(()->Unit)?=null) {
    val context=LocalContext.current
    Row(verticalAlignment=Alignment.CenterVertically) {
        if(click!=null) {
            Text("电话：")
            FilledTonalButton(onClick=click,colors=ButtonDefaults.filledTonalButtonColors(containerColor=CardSurface,contentColor=Brand),modifier=Modifier.weight(1f)) {Icon(Icons.Outlined.Call,null);Spacer(Modifier.width(8.dp));Text("点击拨打")}
        } else Text(label,Modifier.weight(1f))
        if(click==null) IconButton(onClick={ (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText(kind,value)) }) {Icon(Icons.Outlined.ContentCopy,"复制$kind")}
    }
}
@Composable fun OrderContactSettingsPage(state:RideState,vm:RideViewModel,back:()->Unit) {
    val user=state.user ?: return
    Column(Modifier.fillMaxSize()) {
        PageBar("在订单中提供联系方式",back)
        Column(Modifier.weight(1f).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            ContactSettingsPanel(user,state,vm)
        }
    }
}
@Composable fun ContactSettingsPanel(user:User,state:RideState,vm:RideViewModel) {
    var number by remember(user) {mutableStateOf(user.order_phone.ifBlank {user.phone})}
    var phone by remember(user) {mutableStateOf(user.show_phone)}
    var wechat by remember(user) {mutableStateOf(user.wechat)}
    var showWechat by remember(user) {mutableStateOf(user.show_wechat)}
    Panel {
        Text("电话",style=MaterialTheme.typography.titleMedium)
        Field("联系电话",number,{number=it.take(30)})
        Row(verticalAlignment=Alignment.CenterVertically) {Text("展示电话",Modifier.weight(1f));Switch(phone,{phone=it})}
        Field("微信号",wechat,{wechat=it.take(80)})
        Row(verticalAlignment=Alignment.CenterVertically) {Text("展示微信号",Modifier.weight(1f));Switch(showWechat,{showWechat=it})}
        ActionButton(onClick={vm.put("me/contact-settings",mapOf("phone" to number,"wechat" to wechat,"show_phone" to phone,"show_wechat" to showWechat),"联系方式已保存")},enabled=!state.busy && (!phone || number.isNotBlank()) && (!showWechat || wechat.isNotBlank())) {Text("保存联系方式")}
    }
}
