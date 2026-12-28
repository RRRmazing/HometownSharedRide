package cn.hometown.ride.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.math.BigDecimal

fun quoteCents(value:String):Int? = runCatching {
    if(!Regex("\\d{1,6}(\\.\\d{1,2})?").matches(value.trim()))return null
    BigDecimal(value.trim()).movePointRight(2).intValueExact().takeIf {it in 1..10000000}
}.getOrNull()

@Composable fun QuoteDialog(title:String,description:String,people:Int,state:RideState,initial:Int?=null,send:(Int)->Unit,close:()->Unit) {
    var price by remember {mutableStateOf(initial?.let {BigDecimal(it).movePointLeft(2).toPlainString()} ?: "")}
    var consent by remember {mutableStateOf(false)}
    TaskPage(onDismissRequest=close,title={Text(title)},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(description);Text("本次合计 · $people 人",fontWeight=FontWeight.SemiBold)
        Field("本次总价（元）",price,{price=it})
        Text("仅这位乘客和你可见",color=TextSecondary)
        Row {Checkbox(consent,{consent=it});Text("确认我的联系号码 ${state.user?.phone.orEmpty()}，并向这位乘客开放",Modifier.padding(top=12.dp))}
        Text("意愿不占座，乘客同意后才约好",color=TextSecondary)
    }},confirmButton={ActionButton(onClick={quoteCents(price)?.let(send)},enabled=!state.busy && consent && quoteCents(price)!=null) {Text("发送报价与意愿")}},dismissButton={TextButton(onClick=close) {Text("返回")}})
}

@Composable fun InquiryAction(kind:String,id:Int,state:RideState,vm:RideViewModel) {
    val context=LocalContext.current
    var show by remember {mutableStateOf(false)}
    var consent by remember {mutableStateOf(false)}
    var contact by remember {mutableStateOf<ContactInfo?>(null)}
    TextButton(onClick={show=true},enabled=!state.busy) {Text("询问 / 联系")}
    if(show)AlertDialog(onDismissRequest={show=false;contact=null;consent=false},title={Text(contact?.name ?: "询问对方")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(contact==null) {
            Text("查看对方号码，同时向对方开放你的号码。联系不等于约好。")
            Row {Checkbox(consent,{consent=it});Text("确认我的号码 ${state.user?.phone.orEmpty()}，同意双方开放",Modifier.padding(top=12.dp))}
        } else {
            Text(contact!!.phone,style=MaterialTheme.typography.headlineSmall)
            Text("可复制后尝试添加微信，对方需允许手机号搜索",color=TextSecondary)
            TextButton(onClick={val manager=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;manager.setPrimaryClip(ClipData.newPlainText("联系电话",contact!!.phone));vm.message("号码已复制")}) {Text("复制号码")}
        }
    }},confirmButton={if(contact==null)TextButton(onClick={vm.contact(kind,id){contact=it}},enabled=consent && !state.busy) {Text("确认开放并查看")}
        else TextButton(onClick={dial(context,contact!!.phone)}) {Text("拨打电话")}},dismissButton={TextButton(onClick={show=false;contact=null;consent=false}) {Text("关闭")}})
}

@Composable fun InterestRow(i:Interest,state:RideState,vm:RideViewModel,open:(String)->Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row {Text(if(state.user?.isDriver==true)i.passenger_name else i.driver_name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Text(priceText(i.total_price_cents),fontWeight=FontWeight.Bold,color=Brand)}
        Text("${i.date}${if(i.date_flexible)" 至 ${i.date_end} · 日期待定" else ""} · ${i.people}人 · 本次总价")
        Text("${i.origin} → ${i.destination}",color=TextSecondary)
        if(i.stale)Text("需求已修改，请重新核对报价",color=Danger)
        if(i.status=="open")WrapRow {
            if(i.can_inquire)InquiryAction("interest",i.id,state,vm) else Text("等待对方询问开放联系",color=TextSecondary)
            if(state.user?.isDriver==true) {
                if(!i.date_flexible && !i.stale)TextButton(onClick={open("offer/${i.occurrence_id}")}) {Text("选择行程邀请")}
                TextButton(onClick={open("quote/${i.occurrence_id}")}) {Text("修改报价")}
                TextButton(onClick={vm.post("interests/${i.id}/withdraw",success="意愿已撤回")}) {Text("撤回")}
            } else {
                TextButton(onClick={open("driver/${i.driver_id}")}) {Text("看车主计划")}
                if(i.date_flexible)TextButton(onClick={open("edit-demand/${i.occurrence_id}")}) {Text("协商后确定日期")}
            }
        }
        HorizontalDivider(color=Border)
    }
}
