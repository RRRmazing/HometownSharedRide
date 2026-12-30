package cn.hometown.ride
import cn.hometown.ride.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
class PhysicalHistoryApiParityTest:PhysicalConversationNetwork() {
 @Test fun phoneApiAndVisibleHistoryAgree() {
  startApp();awaitMainRoot()
  val repo=RideRepository(instrumentation.targetContext)
  val actions=runBlocking {repo.initialize();repo.get("agreements/41/history").asJsonArray.map {it.asJsonObject.get("action").asString}}
  check(actions.size==2 && actions.all {it.startsWith("【") && it.contains("】")}) {"Server history differs from expected visible labels"}
  nav("行程");click("有效订单",scroll=false);find("¥150",scroll=true);click("车主：盛开的花",scroll=true)
  find("联系对方",scroll=true);find("点击进入APP内对话",scroll=true)
  check(roots().flatMap(::nodes).none {it.text?.toString()=="查看确认、变更和接替记录"})
  click("点击进入APP内对话",scroll=true);find("发送消息")
  shell("input keyevent 4");Thread.sleep(400)
  click("约定历史",scroll=true);actions.forEach {find(it,scroll=true)}
  check(roots().flatMap(::nodes).none {it.text?.toString()?.contains("seed_order_contact")==true})
  screenshot("history-api-phone-parity")
  nav("行程");click("车主意向",scroll=false);click("盛开的花",scroll=true)
  find("联系对方",scroll=true);find("点击进入APP内对话",scroll=true);find("语音 1 · 8秒",scroll=true)
  check(roots().flatMap(::nodes).none {it.text?.toString()=="进入对话"})
  click("点击进入APP内对话",scroll=true);find("发送消息")
  status("Order and intent reuse in-app chat contact; bracketed actor history matches public API; intent includes supplied voice. No messages sent or settings changed.")
 }
}
