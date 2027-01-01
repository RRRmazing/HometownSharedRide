package cn.hometown.ride.ui

import cn.hometown.ride.data.*

data class IntentEntry(val interest:Interest,val agreement:Agreement?=null) {
    val key get()=agreement?.let {"agreement-${it.id}"} ?: "interest-${interest.id}"
    val route get()=agreement?.let {"offer/${it.id}"} ?: "interest/${interest.id}"
}

fun agreementIntent(a:Agreement,state:RideState):Interest {
    val original=state.interests.firstOrNull {it.occurrence_id==a.occurrence_id && it.driver_id==a.driver_id}
    return (original ?: Interest()).copy(trip_id=a.trip_id,driver_id=a.driver_id,driver_name=a.driver_name,
        occurrence_id=a.occurrence_id ?: 0,passenger_name=a.passenger_name,date=a.date,time_window=a.time_window,
        origin=a.origin,destination=a.destination,people=a.people,total_price_cents=a.total_price_cents,
        status=if(a.status=="pending")"open"else a.status,source="driver_interest",ride_mode=a.ride_mode)
}

/** One pending quote per relationship; confirmed orders leave the intent lists. */
fun sentIntentEntries(state:RideState):List<IntentEntry> {
    val offers=state.agreements.filter {it.status=="pending" && it.source=="driver_offer"}
    val represented=state.agreements.filter {it.status in listOf("pending","confirmed","completed")}
        .map {it.occurrence_id to it.driver_id}.toSet()
    val quotes=state.interests.filter {it.source=="driver_interest" && it.total_price_cents!=null && it.status=="open" && (it.occurrence_id to it.driver_id) !in represented}
    return offers.map {IntentEntry(agreementIntent(it,state),it)}+quotes.map {IntentEntry(it)}
}

/** Hiding is local to this driver: a quotation neither reserves seats nor hides it from others. */
fun findingPassengerDemands(state:RideState):List<Demand> {
    val user=state.user ?: return emptyList()
    val handling=state.interests.filter {it.driver_id==user.id && it.status=="open"}.map {it.occurrence_id}.toSet()+
        state.agreements.filter {it.driver_id==user.id && it.status in listOf("pending","confirmed")}.mapNotNull {it.occurrence_id}
    return state.demands.filter {it.status=="open" && it.id !in handling}
}

fun loginRoles()=listOf("passenger_driver" to "乘客/车主","admin" to "管理员")
fun conversationKinds(driver:Boolean)=if(driver)listOf("全部","指定行程","有效订单","乘客意向","我的意向","熟人认证")else listOf("全部","有效订单","车主意向","我的邀请")
fun sortedConversations(rows:List<Conversation>)=rows.sortedWith(compareByDescending<Conversation> {it.pinned}.thenByDescending {it.last_id}.thenByDescending {it.id})
fun conversationTripId(c:Conversation,state:RideState):Int? {
    val owner=state.user?.takeIf {it.isDriver} ?: return null
    val id=c.trip_id ?: state.agreements.filter {it.occurrence_id==c.occurrence_id && it.driver_id==owner.id && it.passenger_id==c.other_id && it.status in listOf("pending","confirmed","completed")}.maxByOrNull {it.id}?.trip_id
    return id?.takeIf {trip->state.myTrips.any {it.id==trip && it.driver_id==owner.id}}
}
fun conversationKind(c:Conversation,state:RideState):String {
    val driver=state.user?.isDriver==true
    val related=state.agreements.filter {it.occurrence_id==c.occurrence_id &&
        if(driver)it.passenger_id==c.other_id else it.driver_id==c.other_id}
    if(related.any {it.status=="confirmed"})return "有效订单"
    related.filter {it.status=="pending"}.maxByOrNull {it.id}?.let {
        return if(it.source=="driver_offer")if(driver)"我的意向"else"车主意向" else if(driver)"乘客意向"else"我的邀请"
    }
    if(related.any {it.status=="completed"})return "历史订单"
    val interest=state.interests.firstOrNull {it.id==c.interest_id}
    if(interest!=null && interest.status=="open")return if(interest.source=="driver_interest")if(driver)"我的意向"else"车主意向"else if(driver)"乘客意向"else"我的邀请"
    return "历史对话"
}

fun bracketedName(name:String)="【${name.removePrefix("【").removeSuffix("】")}】"

fun hasConversationOrder(c:Conversation,state:RideState)=state.agreements.any {
    it.occurrence_id==c.occurrence_id && it.status in listOf("confirmed","completed") &&
        if(state.user?.isDriver==true)it.driver_id==state.user.id && it.passenger_id==c.other_id
        else it.passenger_id==state.user?.id && it.driver_id==c.other_id
}
