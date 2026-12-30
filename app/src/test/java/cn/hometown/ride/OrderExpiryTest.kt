package cn.hometown.ride
import cn.hometown.ride.data.Agreement
import cn.hometown.ride.ui.orderExpired
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test
class OrderExpiryTest {
    @Test fun exactPickupOverridesWindowAndWindowExpiresAtEnd() {
        val a=Agreement().copy(date="2026-12-30",time_window="14:00—16:00")
        assertFalse(orderExpired(a,LocalDateTime.parse("2026-12-30T15:00:00")))
        assertTrue(orderExpired(a,LocalDateTime.parse("2026-12-30T16:01:00")))
        assertTrue(orderExpired(a.copy(pickup_time="14:30"),LocalDateTime.parse("2026-12-30T15:00:00")))
        assertFalse(orderExpired(a,LocalDateTime.parse("2026-12-29T20:00:00")))
    }
}
