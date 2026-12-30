package cn.hometown.ride
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test
class OrderContactMotionTest {
    @get:Rule val compose=createComposeRule()
    @Test fun swipeRevealReverseAndContactActions() {
        var deleted=false
        val a=Agreement().copy(id=908, date="2026-01-01", time_window="14:00—16:00",origin="镇中心广场东门",destination="天河客运站B口",people=1,driver_name="陈师傅",status="confirmed",total_price_cents=15000)
        compose.setContent { RideTheme { Column(Modifier.width(360.dp)) {
            OrderCard(a,false,{deleted=true},{})
            ContactBlock("13800000003","chen_driver")
        } } }
        compose.onNodeWithText("已过出发时间").assertIsDisplayed()
        compose.onNodeWithText("车主：陈师傅").assertIsDisplayed()
        compose.onNodeWithText("1 人").assertIsDisplayed()
        compose.onNodeWithText("镇中心广场东门").assertIsDisplayed()
        compose.onNodeWithText("天河客运站B口").assertIsDisplayed()
        compose.onNodeWithText("删除").assertDoesNotExist()
        compose.onNodeWithText("点击拨打").assertIsDisplayed()
        compose.onNodeWithText("13800000003").assertDoesNotExist()
        compose.onNodeWithContentDescription("复制电话号码").assertDoesNotExist()
        compose.onNodeWithContentDescription("复制微信号").assertIsDisplayed().performClick()
        val screenshot=compose.onRoot().captureToImage().asAndroidBitmap()
        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"order-contact-card.png").outputStream().use {screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        repeat(4) {
            compose.onNodeWithTag("notice-908").performTouchInput {swipeLeft(durationMillis=280)}
            compose.waitForIdle()
            compose.onNodeWithText("移除记录").assertIsEnabled()
            compose.onNodeWithTag("notice-908").performTouchInput {swipeRight(durationMillis=280)}
            compose.waitForIdle()
            compose.onNodeWithText("移除记录").assertIsNotEnabled()
        }
        compose.onNodeWithTag("notice-908").performTouchInput {swipeLeft(durationMillis=280)}
        compose.waitForIdle()
        compose.onNodeWithText("移除记录").performClick()
        compose.runOnIdle {check(deleted)}
    }
    @Test fun activeOrderShowsNewCardAndCannotBeRemoved() {
        var deleted=false
        val a=Agreement().copy(id=909, date="2099-01-01", time_window="14:00—16:00",origin="镇中心广场东门",destination="天河客运站B口",people=2,driver_name="盛开的花",status="confirmed",total_price_cents=15000)
        compose.setContent { RideTheme { Column(Modifier.width(360.dp)) { OrderCard(a,false,{deleted=true},{}) } } }
        compose.onNodeWithText("正在生效").assertIsDisplayed()
        compose.onNodeWithText("2099-01-01").assertIsDisplayed()
        compose.onNodeWithText("14:00—16:00").assertIsDisplayed()
        compose.onNodeWithText("车主：盛开的花").assertIsDisplayed()
        compose.onNodeWithText("2 人").assertIsDisplayed()
        compose.onNodeWithText("镇中心广场东门").assertIsDisplayed()
        compose.onNodeWithText("天河客运站B口").assertIsDisplayed()
        compose.onNodeWithText("¥150").assertIsDisplayed()
        compose.onNodeWithText("移除记录").assertIsNotEnabled()
        compose.onNodeWithTag("notice-909").performTouchInput {swipeLeft(durationMillis=280)}
        compose.waitForIdle()
        compose.onNodeWithText("移除记录").assertIsNotEnabled()
        val screenshot=compose.onRoot().captureToImage().asAndroidBitmap()
        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"order-active-card.png").outputStream().use {screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        compose.onNodeWithTag("notice-909").performTouchInput {swipeRight(durationMillis=280)}
        compose.waitForIdle()
        compose.onNodeWithText("移除记录").assertIsNotEnabled()
        compose.runOnIdle {check(!deleted)}
    }
}
