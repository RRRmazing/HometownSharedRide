package cn.hometown.ride

import cn.hometown.ride.data.*
import org.junit.Assert.*
import org.junit.Test

class PlaceHistoryTest {
    @Test fun historyMergesCoordinateDriftAndProviderAliasesButKeepsDifferentBranches() {
        val newest=Place("大学北门","地址",23.0,113.0,id="poi1")
        val drift=newest.copy(latitude=23.0001,id=null)
        val alias=newest.copy(title="大学北门入口")
        val branch=newest.copy(latitude=24.0,id="poi2")
        assertEquals(listOf(newest,branch),uniquePlaces(listOf(newest,drift,alias,branch)))
        assertFalse(samePlace(newest,newest.copy(title="大学南门",id=null)))
    }
    @Test fun remarkLimitCountsUnicodeCharacters() {
        val remark=favoriteRemark("家😀".repeat(12))
        assertEquals(18,remark.codePointCount(0,remark.length))
        assertEquals("家😀".repeat(9),remark)
    }
}
