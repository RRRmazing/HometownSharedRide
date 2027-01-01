package cn.hometown.ride

import cn.hometown.ride.data.Demand
import cn.hometown.ride.data.User
import cn.hometown.ride.ui.*
import org.junit.Assert.*
import org.junit.Test

class PassengerPlacesTest {
    private val demand = Demand().copy(id=7, owner_id=1, origin="粗略起点区域", destination="粗略终点区域", pickup="村口便利店东门", dropoff="学校南门")
    @Test fun ownCurrentAndHistoricalDemandsKeepTheirExactStops() {
        val user=User(id=1)
        assertEquals(PassengerStops(demand.pickup,demand.dropoff),passengerStops(RideState(user=user,myDemands=listOf(demand)),7))
        assertEquals(PassengerStops(demand.pickup,demand.dropoff),passengerStops(RideState(user=user,pastDemands=listOf(demand.copy(status="cancelled"))),7))
    }
    @Test fun anotherOwnersDemandIsNeverUsedForPassengerPlaces() {
        assertEquals(PassengerStops(),passengerStops(RideState(user=User(id=2),myDemands=listOf(demand)),7))
        assertEquals(PassengerStops(),passengerStops(RideState(user=User(id=1,role="driver"),myDemands=listOf(demand)),7))
    }
    @Test fun missingExactStopsAreNotReplacedWithRegions() {
        assertEquals(PassengerStops(),passengerStops(RideState(user=User(id=1),myDemands=listOf(demand.copy(pickup="",dropoff=""))),7))
        assertEquals(PassengerStops(),passengerStops(RideState(user=User(id=1),myDemands=listOf(demand)),8))
    }
}
