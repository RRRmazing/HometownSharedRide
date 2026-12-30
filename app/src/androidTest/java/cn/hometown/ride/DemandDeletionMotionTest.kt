package cn.hometown.ride

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.Demand
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Focused rendering check: no login, backend, or real business mutations. */
class DemandDeletionMotionTest {
    @get:Rule val compose=createComposeRule()
    @Test fun greyTargetThenCollapseAndCompactToolbar() {
        val root=Demand().copy(id=1,group_id=1,people=1,date="2026-12-30",time_window="09:00—10:00",status="open",pickup="广场",dropoff="学校")
        val back=root.copy(id=2,return_of_id=1,date="2026-12-31",time_window="16:00—17:00")
        val pair=mutableStateOf(DemandPair(root,back))
        val mark=mutableStateOf<Int?>(null)
        val hiding=mutableStateOf(false)
        compose.mainClock.autoAdvance=false
        compose.setContent {RideTheme {
            Column(Modifier.width(400.dp)) {
                ToolbarAction("出行日历",onClick={})
                AnimatedDemandPair(pair.value,RideState(demandPairs=true),{},mark.value,hiding.value)
                Box(Modifier.fillMaxWidth().height(24.dp).testTag("following-card"))
            }
        }}
        fun advance(ms:Long=16) {compose.mainClock.advanceTimeBy(ms);compose.waitForIdle()}
        fun width():Float {
            val bounds=compose.onNodeWithTag("demand-leg-1",useUnmergedTree=true).getUnclippedBoundsInRoot()
            return (bounds.right-bounds.left).value
        }
        fun followingTop()=compose.onNodeWithTag("following-card").getUnclippedBoundsInRoot().top.value
        fun capture(name:String) {
            val bitmap=compose.onRoot().captureToImage().asAndroidBitmap()
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            File(context.getExternalFilesDir(null),"$name.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        }
        advance()
        val touchBounds=compose.onNodeWithTag("toolbar-action-出行日历").getUnclippedBoundsInRoot()
        val borderBounds=compose.onNodeWithTag("toolbar-frame-出行日历",useUnmergedTree=true).getUnclippedBoundsInRoot()
        val touch=(touchBounds.bottom-touchBounds.top).value
        val border=(borderBounds.bottom-borderBounds.top).value
        check(touch>=48 && border<=37) {"Toolbar touch=$touch, frame=$border"}
        val originalWidth=width()
        compose.runOnIdle {mark.value=2};advance()
        compose.onNodeWithTag("deleting-demand-2",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithTag("deleting-demand-1",useUnmergedTree=true).assertDoesNotExist()
        capture("delete-motion-return-highlight")
        compose.runOnIdle {hiding.value=true};advance(180)
        check(width()>originalWidth+5) {"Outbound did not expand during return exit"}
        advance(220)
        compose.onNodeWithTag("deleting-demand-2",useUnmergedTree=true).assertDoesNotExist()
        check(width()>originalWidth*1.6)
        compose.runOnIdle {pair.value=DemandPair(root);mark.value=null;hiding.value=false};advance(400)
        val top=followingTop()
        compose.runOnIdle {mark.value=1};advance()
        compose.onNodeWithTag("deleting-demand-1",useUnmergedTree=true).assertIsDisplayed()
        capture("delete-motion-group-highlight")
        compose.runOnIdle {hiding.value=true};advance(180)
        check(followingTop()<top-5) {"Following card did not move during group collapse"}
        advance(220)
        compose.onNodeWithTag("demand-group-1",useUnmergedTree=true).assertDoesNotExist()
    }
}
