package cn.hometown.ride

import cn.hometown.ride.ui.*
import org.junit.Assert.*
import org.junit.Test

class DepartureTimeTest {
    @Test fun noClocksOrSingleClockHaveUnambiguousMeaning() {
        assertEquals("时间随意",DepartureTime().text())
        assertEquals("09:00 准时出发",DepartureTime(finish="09:00").text())
        assertEquals("09:00 准时出发",DepartureTime(start="09:00").text())
        assertEquals("09:00—10:00",DepartureTime("09:00","10:00").text())
        assertTrue(DepartureTime("09:00","09:00").valid)
        assertFalse(DepartureTime("10:00","09:00").valid)
    }
    @Test fun existingRangesExactTimesAndLegacyDescriptionsRemainReadable() {
        assertEquals(DepartureTime("09:00","10:00"),DepartureTime.parse("09:00—10:00"))
        assertEquals("09:00",DepartureTime.parse("09:00 出发").finish)
        assertTrue(DepartureTime.parse("时间可协商").empty)
        assertEquals("上午，电话联系",DepartureTime.parse("上午，电话联系").text())
    }
    @Test fun localDraftKeepsTheChosenSideAndPayloadUsesExactDeparture() {
        val selection=DepartureTime(start="09:00")
        val d=JourneyDraft(time=selection.text(),departureStart=selection.start,departureFinish=selection.finish)
        assertEquals(selection,DepartureTime.from(d))
        assertEquals("09:00 准时出发",d.payload()["time_window"])
        val stale=d.copy(time="12:00—13:00")
        assertEquals(DepartureTime("12:00","13:00"),DepartureTime.from(stale))
    }
}
