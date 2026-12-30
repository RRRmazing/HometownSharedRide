package cn.hometown.ride
import cn.hometown.ride.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
class PhysicalHistoryApiParityTest:PhysicalConversationNetwork() {
 @Test fun phoneApiAndVisibleHistoryAgree() {
  startApp();awaitMainRoot()
  val repo=RideRepository(instrumentation.targetContext)
  val actions=runBlocking {repo.initialize();repo.get("agreements/41/history").asJsonArray.map {it.asJsonObject.get("action").asString}}
  check(actions==listOf("车主接单","车主转移订单给新车主")) {"Server history differs from expected visible labels"}
  nav("行程");click("有效订单",scroll=false);find("¥150",scroll=true);click("车主：盛开的花",scroll=true)
  click("约定历史",scroll=true);find("车主接单",scroll=true);find("车主转移订单给新车主",scroll=true)
  check(roots().flatMap(::nodes).none {it.text?.toString()?.contains("seed_order_contact")==true})
  screenshot("history-api-phone-parity")
  status("Phone public API returned the same two Chinese labels as the visible history; no business or settings writes.")
 }
}
