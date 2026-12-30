package cn.hometown.ride

import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** Independent emulator storage regression; actual UI runs in PhysicalFavoritePlacesTest. */
class FavoritePlacesTest {
    @Test fun atomicHistoryAndAccountScopedFavoritesSurviveRepositoryRecreation() = runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val descriptor=instrumentation.uiAutomation.executeShellCommand("getprop ro.kernel.qemu")
        check(android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use {it.readText().trim()}=="1")
        val repo=RideRepository(instrumentation.targetContext)
        val owner=990028
        val otherOwner=990029
        val point=Place("测试大学北门","测试路18号",23.0,113.0,id="history-test")
        try {
            repo.clearRecentPlaces(owner)
            repo.deleteFavoritePlace(owner,point)
            repo.deleteFavoritePlace(otherOwner,point)
            coroutineScope {
                (1..8).map {index -> async {repo.rememberPlace(owner,point.copy(title="测试站$index",id="test-$index"))} }.awaitAll()
            }
            assertEquals(8,repo.recentPlaces(owner).size)
            repo.rememberPlace(owner,point)
            repo.rememberPlace(owner,point.copy(latitude=23.0001,id=null))
            assertEquals(1,repo.recentPlaces(owner).count {it.title==point.title})
            repo.saveFavoritePlace(owner,point,"家")
            repo.saveFavoritePlace(owner,point.copy(latitude=23.0001,id=null),"学校")
            assertEquals(listOf("学校"),RideRepository(instrumentation.targetContext).favoritePlaces(owner).map {it.remark})
            assertTrue(repo.favoritePlaces(otherOwner).isEmpty())
            repo.clearRecentPlaces(owner)
            assertEquals(1,repo.favoritePlaces(owner).size)
            repo.deleteFavoritePlace(owner,point)
            assertTrue(repo.favoritePlaces(owner).isEmpty())
        } finally {
            repo.clearRecentPlaces(owner)
            repo.deleteFavoritePlace(owner,point)
            repo.deleteFavoritePlace(otherOwner,point)
        }
    }
}
