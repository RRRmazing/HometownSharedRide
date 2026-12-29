package cn.hometown.ride
import cn.hometown.ride.ui.*
import cn.hometown.ride.data.*
import org.junit.Assert.*
import org.junit.Test
class DemandPairTest {
    private fun d(id:Int,date:String,status:String="open",parent:Int?=null)=Demand(id,1,1,"乘客",date,"09:00","甲","乙",1,"all",status,return_of_id=parent)
    @Test fun explicitPairsSurviveSortAndHistoricalOppositeRoutesAreNeverGuessed() {
        val today=rideToday()
        val root=d(1,today.minusDays(1).toString(),"completed")
        val back=d(2,today.plusDays(3).toString(),parent=1)
        val single=d(3,today.plusDays(1).toString())
        val rows=pairDemands(listOf(back,root,single))
        assertEquals(listOf(3,1),rows.map {it.outbound.id})
        assertEquals(2,rows.last().returning?.id)
        assertEquals(2,pairDemands(listOf(root,single)).size)
    }
    @Test fun finishedPairsStayTogetherAndSortNewestFirst() {
        val rows=pairDemands(listOf(d(1,"2026-01-01","completed"),d(2,"2026-02-01","cancelled")))
        assertEquals(listOf(2,1),rows.map {it.outbound.id})
        assertTrue(rows.all {it.section==3})
    }
    @Test fun modeBelongsToThisDraftAndIsSubmittedExplicitly() {
        val go=JourneyDraft(rideMode="charter")
        assertEquals("charter",go.payload()["ride_mode"])
        assertEquals("carpool",JourneyDraft().payload()["ride_mode"])
        assertEquals("包整车",rideModeLabel("charter"))
    }
}
