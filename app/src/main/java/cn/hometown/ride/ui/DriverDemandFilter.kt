package cn.hometown.ride.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate

enum class DemandFilterProperty(val label:String) {
    DATE("日期"),ORIGIN("起点区域"),DESTINATION("终点区域"),PEOPLE("人数"),CARPOOL("拼车"),CHARTER("专车")
}

fun filterDriverDemands(demands:List<Demand>,property:DemandFilterProperty,value:String):List<Demand> {
    val input=value.trim()
    return demands.filter {d->when(property) {
        DemandFilterProperty.DATE -> input.isEmpty() || d.date==input || (d.date_flexible && input>=d.date && input<=d.date_end)
        DemandFilterProperty.ORIGIN -> d.origin.contains(input,ignoreCase=true)
        DemandFilterProperty.DESTINATION -> d.destination.contains(input,ignoreCase=true)
        DemandFilterProperty.PEOPLE -> d.people==(if(input.isEmpty())1 else input.toIntOrNull())
        DemandFilterProperty.CARPOOL -> d.ride_mode=="carpool"
        DemandFilterProperty.CHARTER -> d.ride_mode=="charter"
    }}
}

@Composable fun DriverDemandFilters(property:DemandFilterProperty,value:String,changeProperty:(DemandFilterProperty)->Unit,changeValue:(String)->Unit) {
    val context=LocalContext.current
    var expanded by remember {mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(RideSpace.small),verticalAlignment=Alignment.CenterVertically) {
        when(property) {
            DemandFilterProperty.DATE -> Surface(onClick={
                val day=runCatching {LocalDate.parse(value)}.getOrDefault(rideToday().plusDays(1))
                DatePickerDialog(context,{_,y,m,d->changeValue(LocalDate.of(y,m+1,d).toString())},day.year,day.monthValue-1,day.dayOfMonth).show()
            },color=CardSurface,shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Border),modifier=Modifier.weight(1f).height(RideSpace.searchHeight).semantics {contentDescription="选择筛选日期"}) {
                Row(Modifier.padding(horizontal=RideSpace.small),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    Text(value.ifBlank {"选择日期"},Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,maxLines=1);Icon(Icons.Outlined.CalendarMonth,null,tint=Brand)
                }
            }
            DemandFilterProperty.CARPOOL,DemandFilterProperty.CHARTER -> Surface(color=CardSurface,shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Border),modifier=Modifier.weight(1f).height(RideSpace.searchHeight)) {
                Box(Modifier.padding(horizontal=RideSpace.card),contentAlignment=Alignment.CenterStart) {Text(property.label)}
            }
            DemandFilterProperty.PEOPLE -> Surface(color=CardSurface,shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Border),modifier=Modifier.weight(1f).height(RideSpace.searchHeight)) {
                val people=(value.toIntOrNull() ?: 1).coerceIn(1,10)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                    IconButton(onClick={changeValue((people-1).toString())},enabled=people>1) {Icon(Icons.Outlined.Remove,"减少筛选人数")}
                    Text(people.toString(),style=MaterialTheme.typography.titleMedium)
                    IconButton(onClick={changeValue((people+1).toString())},enabled=people<10) {Icon(Icons.Outlined.Add,"增加筛选人数")}
                }
            }
            else -> OutlinedTextField(value,changeValue,singleLine=true,
                label={Text(if(property==DemandFilterProperty.ORIGIN)"搜索起点区域"else"搜索终点区域")},
                modifier=Modifier.weight(1f).height(RideSpace.searchHeight),shape=MaterialTheme.shapes.small)
        }
        Box {
            Surface(onClick={expanded=true},color=BrandSoft,shape=MaterialTheme.shapes.small,modifier=Modifier.height(RideSpace.searchHeight).semantics {contentDescription="选择筛选属性"}) {
                Row(Modifier.padding(horizontal=RideSpace.small),verticalAlignment=Alignment.CenterVertically) {Text(property.label,maxLines=1);Icon(Icons.Outlined.ExpandMore,null,tint=Brand)}
            }
            DropdownMenu(expanded,{expanded=false}) {
                DemandFilterProperty.entries.forEach {p->DropdownMenuItem(text={Text(p.label)},onClick={changeProperty(p);if(p==DemandFilterProperty.PEOPLE)changeValue("1");expanded=false})}
            }
        }
    }
}
