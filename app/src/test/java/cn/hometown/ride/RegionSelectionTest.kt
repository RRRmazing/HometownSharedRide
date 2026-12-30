package cn.hometown.ride

import cn.hometown.ride.ui.*
import org.junit.Assert.*
import org.junit.Test

class RegionSelectionTest {
    private val index=regionIndex(listOf(
        RegionProvince("广东省",listOf(RegionCity("河源市",listOf("东源县","源城区")),RegionCity("广州市",listOf("天河区","番禺区")))),
        RegionProvince("北京市",listOf(RegionCity("市辖区",listOf("朝阳区","海淀区"))))))
    @Test fun searchCanJumpToCityOrDistrictAndSelectBroaderRegions() {
        val city=RegionNode("广东省","河源市")
        assertTrue(regionChoices(index,RegionNode(),"河源").contains(city))
        assertEquals("广东省 · 河源市",city.label)
        assertEquals(listOf("东源县"),regionChoices(index,city,"东源").map {it.name})
        assertEquals(listOf("东源县","源城区"),regionChoices(index,city,"").map {it.name})
        assertEquals("广东省",city.parent().label)
    }
    @Test fun municipalityDoesNotRequirePickingSyntheticCity() {
        val choices=regionChoices(index,RegionNode("北京市"),"")
        assertEquals(listOf("朝阳区","海淀区"),choices.map {it.name})
        assertEquals("北京市 · 朝阳区",choices.first().label)
        assertEquals(RegionNode("北京市"),choices.first().parent())
    }
    @Test fun searchStaysWithinSelectedRegion() {
        assertTrue(regionChoices(index,RegionNode("广东省","河源市"),"天河").isEmpty())
        assertEquals("广东省 · 广州市 · 天河区",regionChoices(index,RegionNode(),"天河").single().label)
    }
}
