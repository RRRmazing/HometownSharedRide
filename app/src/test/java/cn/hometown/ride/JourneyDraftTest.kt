package cn.hometown.ride

import cn.hometown.ride.ui.*
import cn.hometown.ride.data.rideToday
import org.junit.Assert.*
import org.junit.Test

class JourneyDraftTest {
    @Test fun noteLimitDoesNotSplitSupplementaryCharacters() {
        val input="🚗".repeat(100)
        val output=limitedNote(input)
        assertEquals(80,output.codePointCount(0,output.length))
        assertEquals("🚗".repeat(80),output)
    }
    @Test fun moneyDoesNotRoundOrAcceptScientificNotation() {
        assertEquals(12001,quoteCents("120.01"))
        assertNull(quoteCents("120.001"))
        assertNull(quoteCents("1e3"))
        assertNull(quoteCents("0"))
        assertNull(quoteCents("100000.01"))
    }
    @Test fun eachJourneyKeepsOwnPeopleNoteAndUnselectedReturnIsInvalid() {
        val first=JourneyDraft(pickup="村口",dropoff="学校",date=rideToday().plusDays(1).toString(),people=1,note="第一趟")
        val next=JourneyDraft(pickup=first.pickup,dropoff=first.dropoff,people=3,note="第二趟")
        assertTrue(first.valid());assertFalse(next.valid())
        assertEquals(1,first.payload()["people"]);assertEquals(3,next.payload()["people"])
        assertEquals("第一趟",first.payload()["note"]);assertEquals("第二趟",next.payload()["note"])
    }
}
