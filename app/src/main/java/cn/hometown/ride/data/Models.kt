package cn.hometown.ride.data

import java.time.OffsetDateTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ApplicationPhotoRef(val id: Int = 0, val kind: String = "")
data class User(val id: Int = 0, val name: String = "", val phone: String = "", val role: String = "passenger", val driver_status: String = "none", val vehicle: String = "", val vehicle_evidence: String = "", val blocked: Boolean = false, val vouch_count: Int = 0, val vouches: List<Vouch> = emptyList(), val photos: List<ApplicationPhotoRef> = emptyList(), val contact_phone: String = "", val order_phone: String = "", val wechat: String = "", val show_phone: Boolean = true, val show_wechat: Boolean = false, val hidden_orders: List<Int> = emptyList()) {
    val isDriver get() = role == "driver"
    val canDrive get() = isDriver && driver_status == "approved"
    val isPassenger get() = role == "passenger"
    val isAdmin get() = role == "admin"
}
data class DiscoverDriver(val id: Int = 0, val name: String = "", val role: String = "", val driver_status: String = "", val vehicle: String = "", val activity: Double = 0.0, val favorite: Boolean = false, val next_trip_date: String = "", val trip_count: Int = 0, val recent_agreements: Int = 0, val completed_agreements: Int = 0, val upcoming_open_trips: Int = 0)
data class DriverSchedule(val driver: User = User(), val trips: List<Trip> = emptyList(), val activity: Double = 0.0, val favorite: Boolean = false, val recent_agreements: Int = 0, val completed_agreements: Int = 0, val upcoming_open_trips: Int = 0)
data class Vouch(val name: String, val note: String)
data class VouchRequest(val id: Int = 0, val source_id: Int = 0, val source_name: String = "", val note: String = "")
data class Acquaintance(val id: Int = 0, val user_id: Int = 0, val name: String = "", val vehicle: String = "", val note: String = "", val status: String = "")
data class Auth(val token: String, val user: User)
data class Trip(val id: Int, val driver_id: Int, val driver_name: String, val date: String, val time_window: String, val origin: String, val destination: String, val capacity: Int, val reserved: Int, val remaining: Int, val status: String, val note: String, val updated_at: String, val group_id: Int = 0, val return_of_id: Int? = null)
data class Demand(val id: Int, val group_id: Int, val owner_id: Int, val passenger_name: String, val date: String, val time_window: String, val origin: String, val destination: String, val people: Int, val visibility: String, val status: String, val pickup: String = "", val dropoff: String = "", val selected_drivers: List<Int> = emptyList(), val note: String = "", val date_flexible: Boolean = false, val date_end: String = "", val revision: Int = 1, val return_of_id: Int? = null, val source_occurrence_id: Int? = null, val ride_mode: String = "carpool") {
    constructor() : this(id = 0, group_id = 0, owner_id = 0, passenger_name = "", date = "", time_window = "",
        origin = "", destination = "", people = 0, visibility = "", status = "")
}
data class Agreement(val id: Int, val trip_id: Int, val driver_id: Int, val passenger_id: Int?, val occurrence_id: Int?, val passenger_name: String, val driver_name: String, val date: String, val time_window: String, val origin: String, val destination: String, val people: Int, val status: String, val source: String, val pickup: String = "", val dropoff: String = "", val pickup_time: String = "", val contact_phone: String = "", val contact_wechat: String = "", val note: String = "", val total_price_cents: Int? = null, val ride_mode: String = "carpool", val driver_ignored: Boolean = false) {
    // Gson must run the constructor when private fields are omitted by the server.
    constructor() : this(id = 0, trip_id = 0, driver_id = 0, passenger_id = null, occurrence_id = null,
        passenger_name = "", driver_name = "", date = "", time_window = "", origin = "", destination = "",
        people = 0, status = "", source = "")
}
data class Notice(val id: Int, val text: String, val read: Boolean, val created_at: String, val category: String = "other")
fun Notice.isAdminMessage() = category == "account"
data class Post(val id: Int, val name: String, val text: String, val created_at: String)
data class Transfer(val id: Int, val agreement_id: Int, val target_trip_id: Int, val target_driver_id: Int, val date: String, val people: Int, val status: String, val note: String, val origin: String, val destination: String, val passenger_name:String?=null,val source_driver_name:String?=null)
data class Place(val title: String, val address: String, val latitude: Double, val longitude: Double,
    val city: String? = null, val id: String? = null, val distanceMeters: Double? = null, val children: List<Place>? = null)
data class Interest(val id: Int = 0, val trip_id:Int?=null, val driver_id: Int = 0, val driver_name: String = "", val occurrence_id: Int = 0, val date: String = "", val origin: String = "", val destination: String = "", val status: String = "", val passenger_name: String = "", val people: Int = 1, val date_flexible: Boolean = false, val date_end: String = "", val total_price_cents: Int? = null, val stale: Boolean = false, val source: String = "driver_interest", val can_inquire: Boolean = false, val note: String = "", val invited_by_passenger: Boolean = false, val time_window: String = "", val ride_mode: String = "carpool", val contact_phone: String = "", val contact_wechat: String = "", val voices: List<IntentVoice> = emptyList())

data class ContactInfo(val name: String = "", val phone: String = "", val mutual: Boolean = false, val wechat: String = "")
fun priceText(cents: Int?) = cents?.let { "¥" + java.math.BigDecimal(it).movePointLeft(2).stripTrailingZeros().toPlainString() } ?: "尚未报价"
data class RouteSummary(val origin: String, val destination: String, val people: Int)
data class HistoryEntry(val action: String, val created_at: String)
fun rideToday(): LocalDate = LocalDate.now(ZoneId.of("Asia/Shanghai"))

fun displayTime(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.of("Asia/Shanghai")).format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
}.getOrDefault(iso.take(16).replace('T', ' '))

fun statusText(status: String) = when (status) {
    "pending" -> "待确认"
    "confirmed", "matched" -> "已约好"
    "cancelled" -> "已取消"
    "rejected" -> "未承接"
    "withdrawn" -> "已撤回"
    "completed" -> "已完成"
    "paused" -> "暂停接新申请"
    "approved" -> "已通过准入"
    "accepted" -> "已接替"
    "open" -> "寻找中"
    "none" -> "尚未申请"
    else -> status
}

fun rideModeLabel(mode:String) = if(mode=="charter") "包整车" else "拼车"

val applicationPhotoKinds = listOf("id_card", "driving_license", "vehicle_license", "vehicle")
fun applicationPhotoLabel(kind: String) = when (kind) {
    "id_card" -> "身份证"
    "driving_license" -> "驾驶证"
    "vehicle_license" -> "行驶证"
    "vehicle" -> "车辆照片"
    else -> "证明材料"
}

data class IntentVoice(val id:Int=0,val duration_ms:Int=0)

data class Conversation(val id:Int=0,val pinned:Boolean=false,val trip_id:Int?=null,val date_flexible:Boolean=false,val date_end:String="",val can_confirm_date:Boolean=false,val other_id:Int=0,val other_name:String="",val interest_id:Int?=null,val occurrence_id:Int=0,val date:String="",val time_window:String="",val origin:String="",val destination:String="",val people:Int=1,val total_price_cents:Int?=null,val last_text:String="",val last_id:Int=0,val unread:Int=0)
data class ChatMessage(val id:Int=0,val sender_id:Int=0,val text:String="",val duration_ms:Int=0,val created_at:String="",val request_key:String="",val kind:String="text",val payload:ChatPayload=ChatPayload())


data class ChatPayload(val agreement_id:Int?=null,val event:String="",val transfer_id:Int?=null,val transfer_status:String="",val new_driver_id:Int?=null,val new_driver_name:String="",val contact_phone:String="",val contact_wechat:String="",val conversation_id:Int?=null,val latitude:Double?=null,val longitude:Double?=null,val title:String="",val address:String="")
data class SharedChatLocation(val user_id:Int=0,val name:String="",val latitude:Double=0.0,val longitude:Double=0.0,val updated_at:Double=0.0)
