package cn.hometown.ride.ui

import java.time.LocalTime

/** The two independently editable clock fields; a single field means an exact departure. */
data class DepartureTime(val start:String="",val finish:String="",val legacy:String="") {
    val empty get()=start.isBlank() && finish.isBlank() && legacy.isBlank()
    val valid get()=start.isBlank() || finish.isBlank() || LocalTime.parse(finish)>=LocalTime.parse(start)
    fun text():String=when {
        start.isNotBlank() && finish.isNotBlank() && start!=finish -> "$start—$finish"
        start.isNotBlank() || finish.isNotBlank() -> "${start.ifBlank {finish}} 准时出发"
        legacy.isNotBlank() -> legacy
        else -> "时间随意"
    }
    companion object {
        fun parse(value:String):DepartureTime {
            if(value.isBlank() || value in listOf("时间随意","时间可协商"))return DepartureTime()
            val times=Regex("(?:[01]\\d|2[0-3]):[0-5]\\d").findAll(value).map {it.value}.toList()
            return when {
                times.size==2 -> DepartureTime(times[0],times[1])
                times.size==1 -> DepartureTime(finish=times[0])
                else -> DepartureTime(legacy=value)
            }
        }
        fun from(d:JourneyDraft):DepartureTime = if(d.departureStart!=null && d.departureFinish!=null)
            DepartureTime(d.departureStart,d.departureFinish).takeIf {it.text()==d.time} ?: parse(d.time)
            else parse(d.time)
    }
}
