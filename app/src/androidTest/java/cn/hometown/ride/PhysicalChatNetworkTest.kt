package cn.hometown.ride
import cn.hometown.ride.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
class PhysicalChatNetworkTest:PhysicalConversationNetwork() {
 @Test fun readAndWriteConnectionDiagnostic() {
  val repo=RideRepository(instrumentation.targetContext)
  runBlocking {
   repo.initialize();check(repo.baseUrl=="https://hometown-shared-ride-api.onrender.com/")
   val conversations=repo.decode<List<Conversation>>(repo.get("conversations"));check(conversations.isNotEmpty())
   val c=conversations.first();status("Public GET conversations passed; server address correct")
   repeat(3) {attempt->
    try {repo.post("conversations/${c.id}/read",mapOf("last_id" to c.last_id));status("Public POST read ${attempt+1} passed")}
    catch(e:Exception) {status("Public POST read ${attempt+1}: ${e.javaClass.simpleName}: ${e.message}");throw e}
   }
  }
 }
}
