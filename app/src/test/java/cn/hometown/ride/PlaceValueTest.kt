package cn.hometown.ride

import cn.hometown.ride.data.*
import cn.hometown.ride.ui.placeTitle
import org.junit.Assert.*
import org.junit.Test

class PlaceValueTest {
    @Test fun selectedRestaurantKeepsItsNameAddressAndCoordinatesSeparately() {
        val restaurant=Place("某某餐厅（大学城店）", "广州市番禺区某路12号",23.053123,113.405678)
        val saved=restaurant.savedValue()
        assertEquals(restaurant.title,placeTitle(saved))
        assertEquals(restaurant.address,savedPlaceAddress(saved))
        assertEquals(restaurant.latitude,savedPlace(saved)!!.latitude,0.000001)
        assertEquals(restaurant.longitude,savedPlace(saved)!!.longitude,0.000001)
        assertFalse(placeTitle(saved).contains("113.405678"))
    }
    @Test fun oldCoordinatesAreReadableButNotDisplayedAndTypedLocationsRemainUsable() {
        assertEquals("村口",placeTitle("村口 (23.123456,114.123456)"))
        assertEquals("村口",placeTitle("村口"))
        assertEquals("Cafe (East Branch)",placeTitle("Cafe (East Branch)"))
        assertEquals("品味餐厅 广州市天河店",placeTitle("品味餐厅 广州市天河店"))
        assertEquals("Cafe (East Branch)",placeTitle("Cafe (East Branch) (23.1,113.4)"))
        assertEquals("华南理工大学(大学城校区)",placeTitle("华南理工大学(大学城校区) 广东省广州市番禺区大学城外环东路382号 (23.1,113.4)"))
        assertNull(savedPlace("村口"))
        assertNull(savedPlace("错误 (91.0,114.0)"))
    }
    @Test fun swappingAndRoundTripReusePreserveExactSelectedPlace() {
        val a=Place("小区东门","某市某路",23.1,113.4).savedValue()
        val b=Place("某某餐厅","某市某街",23.2,113.5).savedValue()
        val reversed=cn.hometown.ride.ui.JourneyDraft(pickup=b,dropoff=a)
        assertEquals("某某餐厅",placeTitle(reversed.pickup))
        assertEquals(113.5,savedPlace(reversed.pickup)!!.longitude,0.000001)
        assertEquals("小区东门",placeTitle(reversed.dropoff))
        assertFalse(reversed.valid())
    }
}
