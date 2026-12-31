package cn.hometown.ride

import cn.hometown.ride.data.User
import cn.hometown.ride.data.memberManagementDrivers
import cn.hometown.ride.data.nameInitialLetter
import cn.hometown.ride.data.pendingDriverApplications
import cn.hometown.ride.data.sortMembers
import org.junit.Assert.assertEquals
import org.junit.Test

class MemberSortTest {
    @Test fun initialsCoverChineseLatinAndSpecials() {
        assertEquals('A', nameInitialLetter("阿林师傅"))
        assertEquals('L', nameInitialLetter("刘建国"))
        assertEquals('S', nameInitialLetter("盛开的花"))
        assertEquals('X', nameInitialLetter("小谢"))
        assertEquals('B', nameInitialLetter("bob"))
        assertEquals('#', nameInitialLetter("123车主"))
        assertEquals('#', nameInitialLetter("★顺风车"))
        assertEquals('#', nameInitialLetter(""))
    }

    @Test fun sortsByInitialThenNewestFirstWithSpecialsLast() {
        val members = listOf(
            User(id = 1, name = "小谢"),
            User(id = 2, name = "★特殊"),
            User(id = 3, name = "刘建国"),
            User(id = 4, name = "阿林师傅"),
            User(id = 5, name = "小张"),
            User(id = 6, name = "123"),
            User(id = 7, name = "Bob")
        )
        assertEquals(listOf("阿林师傅", "Bob", "刘建国", "小张", "小谢", "123", "★特殊"), sortMembers(members).map { it.name })
    }

    @Test fun memberManagementExcludesAdminsAndPassengersAndApplicationsOnlyPending() {
        val users = listOf(
            User(id = 1, name = "管理员", role = "admin"),
            User(id = 2, name = "乘客", role = "passenger", driver_status = "none"),
            User(id = 3, name = "待审核", role = "passenger", driver_status = "pending"),
            User(id = 4, name = "已驳回", role = "passenger", driver_status = "rejected"),
            User(id = 5, name = "车主甲", role = "driver", driver_status = "approved")
        )
        assertEquals(listOf(5), memberManagementDrivers(users).map { it.id })
        assertEquals(listOf(3), pendingDriverApplications(users).map { it.id })
    }
}
