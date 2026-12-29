package cn.hometown.ride

import cn.hometown.ride.data.Demand
import cn.hometown.ride.ui.groupDemandSeries
import org.junit.Assert.*
import org.junit.Test

class DemandSeriesTest {
    private fun demand(id:Int,group:Int,source:Int?=null,back:Int?=null)=Demand().copy(
        id=id,group_id=group,date="2027-01-01",status="open",source_occurrence_id=source,return_of_id=back,
        origin="同一起点",destination="同一终点")
    @Test fun explicitClonesKeepIndependentPairsAndUnrelatedRoutesSeparate() {
        val series=groupDemandSeries(listOf(demand(1,10),demand(2,11,1,1),demand(3,12,1),demand(4,13,3,3),demand(5,20)))
        assertEquals(2,series.size)
        val linked=series.first {it.key=="s1"}
        assertEquals(listOf(1,3),linked.pairs.map {it.outbound.id})
        assertEquals(listOf(2,4),linked.pairs.map {it.returning?.id})
        assertEquals(1,series.last().pairs.size)
    }
    @Test fun batchLinkGroupsDatesWithoutGuessingByRoute() {
        val series=groupDemandSeries(listOf(demand(1,30),demand(2,30),demand(3,40)))
        assertEquals(listOf(2,1),series.map {it.pairs.size})
        assertEquals("g30",series.first().key)
    }
    @Test fun removedSourceCanStillLinkExistingClonesWithoutFabricatingCards() {
        val series=groupDemandSeries(listOf(demand(3,12,1),demand(4,13,1)))
        assertEquals(1,series.size)
        assertEquals("s1",series.single().key)
        assertEquals(setOf(3,4),series.single().pairs.map {it.outbound.id}.toSet())
        assertTrue(1 in series.single().references)
    }
}
