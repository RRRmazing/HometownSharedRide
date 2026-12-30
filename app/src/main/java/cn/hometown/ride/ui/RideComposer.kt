package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import cn.hometown.ride.data.*
import java.time.LocalDate
import java.util.UUID

data class JourneyDraft(val id: String = UUID.randomUUID().toString(), val pickup: String = "", val dropoff: String = "",
    val date: String = "", val time: String = "时间随意", val people: Int = 1, val note: String = "", val flexible: Boolean = false, val end: String = "", val departureStart: String? = null, val departureFinish: String? = null, val rideMode: String = "carpool", val sourceOccurrenceId: Int? = null, val returnOfId: Int? = null) {
    fun valid() = pickup.isNotBlank() && dropoff.isNotBlank() && people in 1..7 && time.isNotBlank() && runCatching {
        val start = LocalDate.parse(date)
        start >= rideToday() && (!flexible || LocalDate.parse(end) >= start)
    }.getOrDefault(false)
    fun payload(): Map<String, Any> = buildMap {
        put("ride_mode",rideMode); put("date",date); put("time_window",time); put("pickup",pickup); put("dropoff",dropoff); put("people",people); put("note",note)
        put("date_flexible",flexible); if(flexible)put("date_end",end)
    }
}
data class JourneyEnvelope(val key: String = UUID.randomUUID().toString(), val items: List<JourneyDraft> = listOf(JourneyDraft()))
fun limitedNote(value: String): String = value.codePoints().limit(80).toArray().let { String(it,0,it.size) }
fun placeTitle(value: String) = savedPlaceTitle(value)
fun journeyDate(d: JourneyDraft) = if(d.date.isBlank()) "选择出行时间" else "${d.date}${if(d.flexible) " 至 ${d.end} · 日期待定" else " · ${d.time}"}"

@Composable fun PassengerNote(value:String, maxLength:Int = 80, placeholder:String = "备注（选填）", change:(String)->Unit) {
    Surface(shape=MaterialTheme.shapes.small,border=androidx.compose.foundation.BorderStroke(1.dp,Border),modifier=Modifier.fillMaxWidth()) {
        Box(Modifier.padding(12.dp)) {
            BasicTextField(value,{change(it.codePoints().limit(maxLength.toLong()).toArray().let { points -> String(points,0,points.size) })},Modifier.fillMaxWidth().padding(bottom=24.dp).testTag("本趟备注").semantics {contentDescription="本趟备注"},textStyle=TextStyle(color=TextPrimary,fontSize=16.sp,lineHeight=23.sp),minLines=2,maxLines=4,
                decorationBox={inner->Box {if(value.isBlank())Text(placeholder,color=TextSecondary);inner()}})
            Text("${value.codePointCount(0,value.length)}/$maxLength",Modifier.align(Alignment.BottomEnd),style=MaterialTheme.typography.labelMedium,color=TextSecondary)
        }
    }
}

@Composable fun PlaceEditor(state:RideState,vm:RideViewModel,initial:String,title:String,select:(String)->Unit,close:()->Unit) {
    LocationPickerPage(state,vm,initial,title,selected={select(it.savedValue())},manual=select,close=close)
}
