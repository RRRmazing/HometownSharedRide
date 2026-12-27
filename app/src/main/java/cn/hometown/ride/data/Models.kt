package cn.hometown.ride.data

import java.time.OffsetDateTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class User(val id: Int = 0, val name: String = "", val phone: String = "", val role: String = "passenger", val driver_status: String = "none", val vehicle: String = "", val vehicle_evidence: String = "", val blocked: Boolean = false, val vouch_count: Int = 0, val vouches: List<Vouch> = emptyList(), val contact_phone: String = "") {
    val isDriver get() = role == "driver"
    val canDrive get() = isDriver && driver_status == "approved"
    val isPassenger get() = role == "passenger"
    val isAdmin get() = role == "admin"
}
data class Vouch(val name: String, val note: String)
data class Auth(val token: String, val user: User)
data class Trip(val id: Int, val driver_id: Int, val driver_name: String, val date: String, val time_window: String, val origin: String, val destination: String, val capacity: Int, val reserved: Int, val remaining: Int, val status: String, val note: String, val updated_at: String)
data class Demand(val id: Int, val group_id: Int, val owner_id: Int, val passenger_name: String, val date: String, val time_window: String, val origin: String, val destination: String, val people: Int, val visibility: String, val status: String, val pickup: String = "", val dropoff: String = "") {
    constructor() : this(id = 0, group_id = 0, owner_id = 0, passenger_name = "", date = "", time_window = "",
        origin = "", destination = "", people = 0, visibility = "", status = "")
}
data class Agreement(val id: Int, val trip_id: Int, val driver_id: Int, val passenger_id: Int?, val occurrence_id: Int?, val passenger_name: String, val driver_name: String, val date: String, val time_window: String, val origin: String, val destination: String, val people: Int, val status: String, val source: String, val pickup: String = "", val dropoff: String = "", val pickup_time: String = "", val contact_phone: String = "", val note: String = "") {
    // Gson must run the constructor when private fields are omitted by the server.
    constructor() : this(id = 0, trip_id = 0, driver_id = 0, passenger_id = null, occurrence_id = null,
        passenger_name = "", driver_name = "", date = "", time_window = "", origin = "", destination = "",
        people = 0, status = "", source = "")
}
data class Notice(val id: Int, val text: String, val read: Boolean, val created_at: String)
data class Post(val id: Int, val name: String, val text: String, val created_at: String)
data class Transfer(val id: Int, val agreement_id: Int, val target_trip_id: Int, val target_driver_id: Int, val date: String, val people: Int, val status: String, val note: String, val origin: String, val destination: String)
data class Place(val title: String, val address: String, val latitude: Double, val longitude: Double)
data class Interest(val id: Int, val driver_id: Int, val driver_name: String, val occurrence_id: Int, val date: String, val origin: String, val destination: String, val status: String)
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
