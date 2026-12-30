package cn.hometown.ride

import cn.hometown.ride.data.Demand
import cn.hometown.ride.ui.*
import org.junit.Assert.*
import org.junit.Test

class DriverDemandFilterTest {
    private val fixed=Demand(id=1,group_id=1,owner_id=1,passenger_name="小林",date="2027-01-02",time_window="上午",origin="广东省 · 河源市 · 东源县",destination="广东省 · 广州市 · 天河区",people=1,visibility="drivers",status="open")
    private val flexible=fixed.copy(id=2,date="2027-01-03",date_flexible=true,date_end="2027-01-06",people=2,ride_mode="charter",origin="广东省 · 河源市 · 紫金县")
    private val rows=listOf(fixed,flexible)
    @Test fun dateMatchesFixedDayOrFlexibleRange() {
        assertEquals(listOf(1),filterDriverDemands(rows,DemandFilterProperty.DATE,"2027-01-02").map {it.id})
        assertEquals(listOf(2),filterDriverDemands(rows,DemandFilterProperty.DATE,"2027-01-05").map {it.id})
        assertTrue(filterDriverDemands(rows,DemandFilterProperty.DATE,"2027-01-07").isEmpty())
    }
    @Test fun regionsAndPeopleUseTheirOwnFields() {
        assertEquals(listOf(1),filterDriverDemands(rows,DemandFilterProperty.ORIGIN,"东源").map {it.id})
        assertEquals(2,filterDriverDemands(rows,DemandFilterProperty.DESTINATION,"天河").size)
        assertEquals(listOf(2),filterDriverDemands(rows,DemandFilterProperty.PEOPLE,"2").map {it.id})
        assertTrue(filterDriverDemands(rows,DemandFilterProperty.PEOPLE,"0").isEmpty())
    }
    @Test fun rideModeNeedsNoTextAndEmptyTextClearsOtherFilters() {
        assertEquals(listOf(1),filterDriverDemands(rows,DemandFilterProperty.CARPOOL,"").map {it.id})
        assertEquals(listOf(2),filterDriverDemands(rows,DemandFilterProperty.CHARTER,"").map {it.id})
        assertEquals(rows,filterDriverDemands(rows,DemandFilterProperty.DATE,""))
        assertEquals(listOf(fixed),filterDriverDemands(rows,DemandFilterProperty.PEOPLE,""))
    }
    @Test fun driverTripsMustMatchDemandDirection() {
        assertTrue(routeDirectionMatches("广东省 · 河源市 · 东源县","广东省 · 广州市 · 番禺区","广东省 · 河源市 · 紫金县","广东省 · 广州市 · 天河区"))
        assertTrue(routeDirectionMatches("河源市 · 东源县 · 仙塘镇","广州市 · 番禺区 · 小谷围街道","广东省 · 河源市 · 东源县","广东省 · 广州市 · 天河区"))
        assertTrue(routeDirectionMatches("广东省 · 河源市 · 紫金县","广东省 · 深圳市 · 龙岗区","广东省 · 河源市","广东省 · 深圳市 · 龙岗区"))
        assertFalse(routeDirectionMatches("广东省 · 广州市 · 番禺区","广东省 · 河源市 · 东源县","广东省 · 河源市 · 东源县","广东省 · 广州市 · 天河区"))
        assertFalse(routeDirectionMatches("广东省 · 河源市 · 东源县","广东省 · 广州市 · 天河区","广东省 · 河源市 · 紫金县","广东省 · 深圳市 · 龙岗区"))
        assertTrue(routeDirectionMatches("河源","广州","河源","广州"))
    }
}
