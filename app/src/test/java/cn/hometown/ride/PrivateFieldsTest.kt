package cn.hometown.ride

import cn.hometown.ride.data.Agreement
import cn.hometown.ride.data.Demand
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class PrivateFieldsTest {
    private val gson = Gson()

    @Test fun pendingDriverResponseOmitsPrivateDetailsWithoutBreakingTheRoster() {
        val a = gson.fromJson("""{"id":12,"trip_id":3,"driver_id":4,"passenger_id":1,"occurrence_id":8,"passenger_name":"乘客","driver_name":"车主","date":"2026-12-29","time_window":"下午","origin":"河源","destination":"广州","people":1,"status":"pending","source":"app","note":""}""", Agreement::class.java)
        assertEquals("pending", a.status)
        assertTrue(a.pickup_time.isBlank())
        assertTrue(a.pickup.isBlank())
        assertTrue(a.dropoff.isBlank())
        assertTrue(a.contact_phone.isBlank())
    }

    @Test fun visibleDemandContainsOnlyCoarseLocations() {
        val d = gson.fromJson("""{"id":8,"group_id":2,"owner_id":1,"passenger_name":"乘客","date":"2026-12-29","time_window":"下午","origin":"河源","destination":"广州","people":1,"status":"open","visibility":"all"}""", Demand::class.java)
        assertTrue(d.pickup.isBlank())
        assertTrue(d.dropoff.isBlank())
        assertEquals("河源", d.origin)
    }

    @Test fun confirmedResponseDisplaysOnlyDetailsActuallyReturnedByTheServer() {
        val a = gson.fromJson("""{"status":"confirmed","pickup_time":"14:30","pickup":"广场东门","dropoff":"学校南门","contact_phone":"13800000003"}""", Agreement::class.java)
        assertEquals("14:30", a.pickup_time)
        assertEquals("广场东门", a.pickup)
        assertEquals("13800000003", a.contact_phone)
    }
}
