package cn.hometown.ride.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.rideToday
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun JourneyScheduleSheet(d:JourneyDraft,save:(JourneyDraft)->Unit,close:()->Unit) {
    var day by rememberSaveable {mutableStateOf(d.date)}
    var end by rememberSaveable {mutableStateOf(d.end)}
    var time by rememberSaveable {mutableStateOf(d.time)}
    var people by rememberSaveable {mutableIntStateOf(d.people)}
    var flexible by rememberSaveable {mutableStateOf(d.flexible)}
    var customTime by remember {mutableStateOf(false)}
    val context=LocalContext.current
    val today=rideToday()
    fun calendar(label:String,value:String,change:(String)->Unit) {
        val initial=runCatching {LocalDate.parse(value)}.getOrDefault(today.plusDays(1))
        DatePickerDialog(context,{_,y,m,d2->change(LocalDate.of(y,m+1,d2).toString())},initial.year,initial.monthValue-1,initial.dayOfMonth).apply {
            setTitle(label);datePicker.minDate=System.currentTimeMillis()-1000;show()
        }
    }
    fun pickTime() {
        val initial=runCatching {LocalTime.parse(time.substringBefore("—"))}.getOrDefault(LocalTime.of(9,0))
        TimePickerDialog(context,{_,h,m ->
            val start=LocalTime.of(h,m)
            val finish=start.plusHours(1)
            TimePickerDialog(context,{_,h2,m2 ->
                val last=LocalTime.of(h2,m2)
                if(last>start)time="$start—$last"
                else time="$start 出发"
            },finish.hour,finish.minute,true).apply {setTitle("最晚出发时间");show()}
        },initial.hour,initial.minute,true).apply {setTitle("最早出发时间");show()}
    }
    val valid=day.isNotBlank() && time.isNotBlank() && runCatching {LocalDate.parse(day)>=today && (!flexible || LocalDate.parse(end)>=LocalDate.parse(day))}.getOrDefault(false)
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=CardSurface) {
        Column(Modifier.fillMaxWidth().heightIn(max=720.dp).padding(horizontal=24.dp).navigationBarsPadding()) {
            Text("什么时候出发？",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()).padding(top=20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    FilterChip(selected=!flexible,onClick={flexible=false},label={Text("确定日期")})
                    FilterChip(selected=flexible,onClick={flexible=true},label={Text("日期待定")})
                }
                LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    items((0L..6L).map {today.plusDays(it)}) {date ->
                        val text=when(date) {today->"今天";today.plusDays(1)->"明天";today.plusDays(2)->"后天";else->date.format(DateTimeFormatter.ofPattern("M月d日"))}
                        Surface(onClick={day=date.toString()},shape=RoundedCornerShape(18.dp),color=if(day==date.toString())BrandSoft else Canvas) {
                            Column(Modifier.padding(horizontal=18.dp,vertical=14.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(text,color=if(day==date.toString())Brand else TextPrimary,fontWeight=FontWeight.Medium)
                                Text("周${listOf("一","二","三","四","五","六","日")[date.dayOfWeek.value-1]}",style=MaterialTheme.typography.bodySmall,color=TextSecondary)
                            }
                        }
                    }
                }
                ScheduleRow(if(flexible)"最早日期"else"出发日期",day.ifBlank {"选择其他日期"}) {calendar(if(flexible)"最早日期"else"出发日期",day) {day=it}}
                if(flexible)ScheduleRow("最晚日期",end.ifBlank {"请选择"}) {calendar("最晚日期",end.ifBlank {day}) {end=it}}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text("出发时间",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                    TextButton(onClick={time="时间可协商"}) {Text("时间可协商")}
                }
                Surface(onClick=::pickTime,shape=RoundedCornerShape(18.dp),color=Canvas,modifier=Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule,null,tint=Brand);Text(time,Modifier.weight(1f).padding(start=12.dp),style=MaterialTheme.typography.titleMedium);Icon(Icons.Outlined.ExpandMore,null)
                    }
                }
                TextButton(onClick={customTime=true},contentPadding=PaddingValues(0.dp)) {Text("填写时间说明")}
                Text("几人同行？",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    (1..7).forEach {count ->
                        Surface(onClick={people=count},shape=RoundedCornerShape(16.dp),color=if(people==count)BrandSoft else Canvas,modifier=Modifier.widthIn(min=62.dp)) {
                            Text("${count}人",Modifier.padding(horizontal=18.dp,vertical=15.dp),color=if(people==count)Brand else TextPrimary,fontWeight=FontWeight.Medium)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            ActionButton(onClick={save(d.copy(date=day,end=if(flexible)end else "",time=time,flexible=flexible,people=people))},enabled=valid,modifier=Modifier.fillMaxWidth().padding(vertical=18.dp).heightIn(min=52.dp)) {Text("确定本趟时间")}
        }
    }
    if(customTime) {
        var value by rememberSaveable {mutableStateOf(time)}
        AlertDialog(onDismissRequest={customTime=false},title={Text("出发时间说明")},text={Field("时间范围",value,{value=it.take(50)})},
            confirmButton={TextButton(onClick={time=value.trim();customTime=false},enabled=value.isNotBlank()) {Text("使用此时间")}},dismissButton={TextButton(onClick={customTime=false}) {Text("取消")}})
    }
}

@Composable private fun ScheduleRow(label:String,value:String,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f));Text(value,color=Brand);Icon(Icons.Outlined.ChevronRight,null,tint=TextSecondary)
    }
}
