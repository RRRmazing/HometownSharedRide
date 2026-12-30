package cn.hometown.ride
import cn.hometown.ride.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
class PhysicalConversationReviewTest:PhysicalConversationNetwork() {
 @Test fun originalAccountSeesIntentAndConversationWithoutBusinessWrites() {
  startApp();awaitMainRoot()
  val repo=RideRepository(instrumentation.targetContext)
  val original=runBlocking {repo.initialize();repo.decode<User>(repo.get("me"))}
  val token=repo.token
  val orders=runBlocking {repo.get("agreements").toString()}
  nav("行程");click("车主意向",scroll=false);find("¥138",scroll=true);click("盛开的花",scroll=true)
  find("车主搭载意向");find("¥138");find("车主备注",scroll=true)
  find("可以商量",partial=true,scroll=true);screenshot("physical-intent-138-detail")
  click("点击进入APP内对话",scroll=true);find("发送消息");find("可以商量",partial=true,scroll=true)
  fill("发送消息","核验草稿，不发送");fill("发送消息","")
  screenshot("physical-conversation-detail")
  nav("对话");check(roots().flatMap(::nodes).none {it.text?.toString() in listOf("出行助手","系统通知")});find("盛开的花")
  val labels=roots().flatMap(::nodes).mapNotNull {it.contentDescription?.toString()}.filter {it.startsWith("导航：")}.toSet()
  check(labels==setOf("导航：找车","导航：行程","导航：对话","导航：我的"))
  screenshot("physical-conversation-list")
  check(runBlocking {repo.get("agreements").toString()}==orders)
  check(runBlocking {repo.decode<User>(repo.get("me"))}.id==original.id && repo.token==token)
  status("Real phone passed: original login, active138-yuan intent and driver nickname, contact/detail, initial intent note in conversation, editable unsent draft, four navigation items, human conversations only, agreements unchanged. No microphone recording or message sent on real phone.")
 }
}
