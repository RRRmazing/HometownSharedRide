package cn.hometown.ride.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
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
    val initialTime=remember(d.id) {DepartureTime.from(d)}
    var startTime by rememberSaveable {mutableStateOf(initialTime.start)}
    var finishTime by rememberSaveable {mutableStateOf(initialTime.finish)}
    var legacyTime by rememberSaveable {mutableStateOf(initialTime.legacy)}
    val selection=DepartureTime(startTime,finishTime,legacyTime)
    var flexible by rememberSaveable {mutableStateOf(d.flexible)}
    val context=LocalContext.current
    val today=rideToday()
    fun calendar(label:String,value:String,change:(String)->Unit) {
        val initial=runCatching {LocalDate.parse(value)}.getOrDefault(today.plusDays(1))
        DatePickerDialog(context,{_,y,m,d2->change(LocalDate.of(y,m+1,d2).toString())},initial.year,initial.monthValue-1,initial.dayOfMonth).apply {
            setTitle(label);datePicker.minDate=System.currentTimeMillis()-1000;show()
        }
    }
    fun pickTime(start:Boolean) {
        val value=if(start)startTime else finishTime
        val initial=runCatching {LocalTime.parse(value)}.getOrDefault(LocalTime.of(9,0))
        TimePickerDialog(context,{_,h,m ->
            val selected=LocalTime.of(h,m).format(DateTimeFormatter.ofPattern("HH:mm"))
            if(start)startTime=selected else finishTime=selected
            legacyTime=""
        },initial.hour,initial.minute,true).apply {setTitle(if(start)"开始时间" else "结束时间");show()}
    }
    val valid=day.isNotBlank() && selection.valid && runCatching {LocalDate.parse(day)>=today && (!flexible || LocalDate.parse(end)>=LocalDate.parse(day))}.getOrDefault(false)
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=CardSurface) {
        Column(Modifier.fillMaxWidth().heightIn(max=720.dp).padding(horizontal=24.dp).navigationBarsPadding()) {
            Text("什么时候出发？",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()).padding(top=20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    FilterChip(selected=!flexible,onClick={flexible=false},label={Text("确定日期")})
                    FilterChip(selected=flexible,onClick={flexible=true},label={Text("日期待定")})
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    (0L..6L).map {today.plusDays(it)}.forEach {date ->
                        val text=when(date) {today->"今天";today.plusDays(1)->"明天";today.plusDays(2)->"后天";else->date.format(DateTimeFormatter.ofPattern("M/d"))}
                        Surface(onClick={day=date.toString()},modifier=Modifier.weight(1f),shape=RoundedCornerShape(10.dp),color=if(day==date.toString())BrandSoft else Canvas) {
                            Column(Modifier.padding(horizontal=1.dp,vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(text,style=MaterialTheme.typography.labelSmall,maxLines=1,color=if(day==date.toString())Brand else TextPrimary,fontWeight=FontWeight.Medium)
                                Text("周${listOf("一","二","三","四","五","六","日")[date.dayOfWeek.value-1]}",style=MaterialTheme.typography.bodySmall,color=TextSecondary)
                            }
                        }
                    }
                }
                ScheduleRow(if(flexible)"最早日期"else"出发日期",day.ifBlank {"选择其他日期"}) {calendar(if(flexible)"最早日期"else"出发日期",day) {day=it}}
                if(flexible)ScheduleRow("最晚日期",end.ifBlank {"请选择"}) {calendar("最晚日期",end.ifBlank {day}) {end=it}}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text("出发时间",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                    TextButton(onClick={startTime="";finishTime="";legacyTime=""},enabled=!selection.empty) {Text("清除时间")}
                }
                Surface(shape=RoundedCornerShape(RideShape.bubble),color=Canvas,modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Schedule,null,Modifier.size(20.dp),tint=Brand)
                            OutlinedButton(onClick={pickTime(true)},modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("departure-start").semantics {contentDescription="设置开始时间"},contentPadding=PaddingValues(horizontal=4.dp,vertical=10.dp),shape=MaterialTheme.shapes.small) {
                                Text(startTime.ifBlank {"--:--"},style=MaterialTheme.typography.bodyLarge,maxLines=1)
                            }
                            Text("—",color=TextSecondary)
                            OutlinedButton(onClick={pickTime(false)},modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("departure-finish").semantics {contentDescription="设置结束时间"},contentPadding=PaddingValues(horizontal=4.dp,vertical=10.dp),shape=MaterialTheme.shapes.small) {
                                Text(finishTime.ifBlank {"--:--"},style=MaterialTheme.typography.bodyLarge,maxLines=1)
                            }
                            if(selection.empty)Text("时间随意",Modifier.widthIn(max=64.dp),style=MaterialTheme.typography.bodySmall,color=TextSecondary)
                        }
                        if(legacyTime.isNotBlank())Text(legacyTime,style=MaterialTheme.typography.bodySmall,color=TextSecondary)
                    }
                }
                if(!selection.valid)Text("结束时间不能早于开始时间",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
            }
            ActionButton(onClick={save(d.copy(date=day,end=if(flexible)end else "",time=selection.text(),flexible=flexible,departureStart=startTime,departureFinish=finishTime))},enabled=valid,modifier=Modifier.fillMaxWidth().padding(vertical=18.dp).heightIn(min=52.dp)) {Text("确定本趟时间")}
        }
    }

}

@Composable private fun ScheduleRow(label:String,value:String,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f));Text(value,color=Brand);Icon(Icons.Outlined.ChevronRight,null,tint=TextSecondary)
    }
}
