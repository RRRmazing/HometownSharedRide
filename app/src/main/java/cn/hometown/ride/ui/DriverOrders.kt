package cn.hometown.ride.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import cn.hometown.ride.data.*

@Composable fun PassengerStrip(a: Agreement, index: Int, open: () -> Unit) {
    Surface(color=PassengerSurfaces[index % PassengerSurfaces.size],shape=MaterialTheme.shapes.small,
        modifier=Modifier.fillMaxWidth().clickable(onClick=open)) {
        Row(Modifier.heightIn(min=RideSpace.control).padding(RideSpace.card),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
            Text(a.passenger_name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
            Text("${a.people} 人",color=TextSecondary)
            Icon(Icons.Outlined.ChevronRight,null,tint=TextSecondary)
        }
    }
}

@Composable fun PassengerListCard(t: Trip, state: RideState, open: (String) -> Unit) {
    val passengers=state.agreements.filter {it.trip_id==t.id && it.status=="confirmed"}.sortedBy {it.id}
    Surface(color=CardSurface,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("乘客列表",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                Text("余 ${t.remaining} 座",color=Brand)
            }
            passengers.forEachIndexed {index,a->PassengerStrip(a,index) {open("ride/${a.id}")}}
            if(passengers.isEmpty())Text("还没有约好的乘客",color=TextSecondary)
            if(t.status=="open" && t.remaining>0)TextButton(onClick={open("offline/${t.id}")},enabled=!state.busy,modifier=Modifier.fillMaxWidth()) {Text("+ APP外的乘客")}
        }
    }
}

/** Only agreed passengers belong in active orders; requests live in dialogues. */
@Composable fun DriverOrdersTab(state: RideState, vm: RideViewModel, open: (String) -> Unit, modifier: Modifier = Modifier) {
    val tripIds=state.agreements.filter {it.status=="confirmed"}.map {it.trip_id}.toSet()
    val trips=state.myTrips.filter {it.id in tripIds}.sortedBy {it.date+it.time_window}
    LazyColumn(modifier.fillMaxWidth(),contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
        if(trips.isEmpty())item {EmptyState("暂无有效订单，约好后会在这里显示乘客列表")}
        items(trips,key={it.id}) {t->Surface(color=CardSurface,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth().clickable {open("trip-order/${t.id}")}) {
            Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
                Text("${t.date} · ${t.time_window}",style=MaterialTheme.typography.titleMedium)
                RouteLine(t.origin,t.destination)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("已约 ${t.reserved} 人 · 余 ${t.remaining} 座",Modifier.weight(1f),color=TextSecondary)
                    Text("查看乘客列表",color=Brand)
                    Icon(Icons.Outlined.ChevronRight,null,tint=Brand)
                }
            }
        }}
    }
}

@Composable fun DriverSentIntentsTab(state: RideState, vm: RideViewModel, open: (String) -> Unit, modifier: Modifier = Modifier) {
    val offers=state.agreements.filter {it.status=="pending" && it.source=="driver_offer"}.sortedBy {it.date}
    val represented=state.agreements.filter {it.status in listOf("pending","confirmed","completed")}.mapNotNull {it.occurrence_id}.toSet()
    val quotes=state.interests.filter {it.source=="driver_interest" && it.status=="open" && it.occurrence_id !in represented}.distinctBy {it.occurrence_id}
    LazyColumn(modifier.fillMaxWidth(),contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
        if(offers.isEmpty() && quotes.isEmpty())item {EmptyState("暂无发出的搭载意向")}
        items(offers,key={"offer-${it.id}"}) {a->Surface(color=CardSurface,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth().clickable {open("ride/${a.id}")}) {
            Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                Row {Text(a.passenger_name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold);Text(priceText(a.total_price_cents),color=Brand)}
                Text("${a.date} · ${a.time_window} · ${a.people} 人")
                Text("${a.origin} → ${a.destination}",color=TextSecondary)
                Tag("待对方同意 · 不占座")
            }
        }}
        items(quotes,key={"quote-${it.id}"}) {i->DriverIntentCard(i,passenger=true) {open("interest/${i.id}")}}
    }
}

@Composable fun PassengerIntentsTab(state: RideState, vm: RideViewModel, open: (String) -> Unit, modifier: Modifier = Modifier) {
    // A replied invitation belongs in My intents. Never show it again as a
    // second, differently formatted passenger invitation.
    val invitations=state.interests.filter {it.source=="passenger_inquiry" && it.status=="open"}.distinctBy {it.occurrence_id}
    LazyColumn(modifier.fillMaxWidth(),contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
        if(invitations.isEmpty())item {EmptyState("暂无乘客发来的出行意向")}
        items(invitations,key={it.id}) {i->Surface(color=CardSurface,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth().clickable {vm.openConversation(i.id,open)}) {
            Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                Text(i.passenger_name,style=MaterialTheme.typography.titleMedium)
                Text("${i.date}${if(i.date_flexible)" 至 ${i.date_end}"else ""} · ${i.time_window} · ${i.people} 人")
                Text("${i.origin} → ${i.destination}",color=TextSecondary)
                TextButton(onClick={vm.openConversation(i.id,open)},enabled=!state.busy) {Text("进入对话")}
            }
        }}
    }
}
