package cn.hometown.ride
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import cn.hometown.ride.data.*
import cn.hometown.ride.ui.*
import org.junit.Rule
import org.junit.Test
import java.io.File
class OrderCardLargeTextTest {
 @get:Rule val compose=createComposeRule()
 private fun verify(expired:Boolean) {
  var removed=false
  val a=Agreement().copy(id=990,date=if(expired)"2000-01-01" else "2099-01-01",time_window="14:00—16:00",origin="镇中心广场东门",destination="天河客运站B口",driver_name="盛开的花",people=2,status="confirmed",total_price_cents=15000)
  compose.setContent {val d=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(d.density,1.5f)) {RideTheme {Column(Modifier.width(320.dp)) {OrderCard(a,false,{removed=true},{})}}}}
  compose.onNodeWithText("¥150").assertIsDisplayed()
  compose.onNodeWithText("2 人").assertIsDisplayed()
  compose.onNodeWithText("车主：盛开的花").assertIsDisplayed()
  compose.onNodeWithText("14:00—16:00").assertIsDisplayed()
  compose.onNodeWithText(if(expired)"已过出发时间" else "正在生效").assertIsDisplayed()
  repeat(4) {
   compose.onNodeWithTag("notice-990").performTouchInput {swipeLeft(durationMillis=300)}
   compose.waitForIdle()
   if(expired)compose.onNodeWithText("移除记录").assertIsEnabled() else compose.onNodeWithText("移除记录").assertIsNotEnabled()
   compose.onNodeWithTag("notice-990").performTouchInput {swipeRight(durationMillis=300)}
   compose.waitForIdle()
  }
  val bitmap=compose.onRoot().captureToImage().asAndroidBitmap()
  File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"order-large-$expired.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
  check(!removed)
 }
 @Test fun active()=verify(false)
 @Test fun expired()=verify(true)
}
