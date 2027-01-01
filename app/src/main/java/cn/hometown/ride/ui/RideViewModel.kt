package cn.hometown.ride.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.hometown.ride.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class RideState(
    val demandPairs: Boolean = false,
    val connectionStatus: String = "",
    val initialized: Boolean = false, val busy: Boolean = false, val user: User? = null,
    val undoNoticeId: Int? = null, val undoConversationId: Int? = null, val server: String = "https://hometown-shared-ride-api.onrender.com/", val message: String? = null,
    val trips: List<Trip> = emptyList(), val demands: List<Demand> = emptyList(),
    val myTrips: List<Trip> = emptyList(), val myDemands: List<Demand> = emptyList(),
    val pastDemands: List<Demand> = emptyList(),
    val agreements: List<Agreement> = emptyList(), val transfers: List<Transfer> = emptyList(),
    val notices: List<Notice> = emptyList(), val posts: List<Post> = emptyList(),
    val drivers: List<User> = emptyList(), val adminUsers: List<User> = emptyList(),
    val profile: User? = null, val places: List<Place> = emptyList(),
    val chatLocations:List<SharedChatLocation> = emptyList(),val sharingChatId:Int?=null,
    val conversations:List<Conversation> = emptyList(), val chatId:Int?=null, val chatMessages:List<ChatMessage> = emptyList(),
    val interests: List<Interest> = emptyList(), val vouchRequests: List<VouchRequest> = emptyList(), val acquaintances: List<Acquaintance> = emptyList(), val routeSummary: List<RouteSummary> = emptyList(),
    val history: List<HistoryEntry> = emptyList(), val historyId: Int? = null, val routeTripId: Int? = null,
    val demandDetail: Demand? = null,
    val discoverDrivers: List<DiscoverDriver> = emptyList(), val driverSchedule: DriverSchedule? = null
)

/** Debug-build only bridge for automated UI tests; the login screen has no visible server setting. */
object DebugServerBridge {
    @Volatile var change: ((String) -> Unit)? = null
    @Volatile var current: (() -> String)? = null
}

class RideViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = RideRepository(app)
    private val placeRepository by lazy { PlaceRepository(app.applicationContext) }
    var lastPlaceCity: String = ""
        private set
    private val mutable = MutableStateFlow(RideState())
    val state = mutable.asStateFlow()
    private val mutableMapConsent=MutableStateFlow(false)
    val mapConsent=mutableMapConsent.asStateFlow()
    fun acceptMapPrivacy() {mutableMapConsent.value=true;viewModelScope.launch {repository.acceptMapPrivacy()}}
    private val mutableDraft = MutableStateFlow("")
    val draft = mutableDraft.asStateFlow()
    private var draftAccount: Int? = null
    fun saveDraft(json: String) {
        val id = mutable.value.user?.id ?: return
        mutableDraft.value = json
        viewModelScope.launch { repository.saveDraft(id, json) }
    }
    fun contact(kind: String, id: Int, finished: (ContactInfo) -> Unit) = task(refresh = false) {
        val info = repository.decode<ContactInfo>(repository.post("contacts/$kind/$id/open", mapOf("consent" to true, "phone_confirmed" to true)))
        finished(info)
    }

    init {
        viewModelScope.launch {
            try {
                repository.initialize()
                mutableMapConsent.value=repository.mapPrivacyAccepted()
                mutable.update { it.copy(server = repository.baseUrl) }
                if (repository.token.isNotEmpty()) { awaitServer(); loadAll() }
            } catch (e: Exception) { handle(e) }
            finally { mutable.update { it.copy(initialized = true, busy = false, connectionStatus = "") } }
        }
    }

    private fun handle(e: Exception) {
        if(e is kotlinx.coroutines.TimeoutCancellationException) {mutable.update {it.copy(message="云端唤醒超时，请稍后重试",connectionStatus="")};return}
        if (e is CancellationException) throw e
        val message = if (e is HttpException) {
            val raw = e.response()?.errorBody()?.string()
            try {
                val detail = repository.gson.fromJson(raw, com.google.gson.JsonObject::class.java).get("detail")
                if (detail.isJsonPrimitive) detail.asString else "信息填写不完整或格式不正确，请检查日期、手机号和人数"
            } catch (_: Exception) { "请求失败（${e.code()}），请稍后重试" }
        } else if (e is java.io.IOException) "暂时无法连接服务，请检查服务地址和网络，稍后重试" else e.message ?: "操作失败，请重试"
        if (e is HttpException && e.code() == 401) mutable.update { RideState(initialized = true, server = it.server, message = message) }
        else mutable.update { it.copy(message = message) }
    }

    private var snapshotGeneration=0L
    private suspend fun loadAll() {
        val generation=++snapshotGeneration
        val snapshotToken=repository.token
        val user = repository.decode<User>(repository.get("me"))
        if (draftAccount != user.id) {
            mutableDraft.value = repository.readDraft(user.id)
            lastPlaceCity=repository.recentPlaces(user.id).firstOrNull()?.city.orEmpty()
            draftAccount = user.id
        }
        val profileId = mutable.value.profile?.id.takeIf { mutable.value.user?.id == user.id }
        // Publish one complete snapshot so a failed refresh cannot mix accounts or versions.
        val pairSupport = try { repository.decode<com.google.gson.JsonObject>(repository.get("features")).get("demand_pairs")?.asBoolean == true }
            catch(e:CancellationException) {throw e} catch(_:Exception) {false}
        val next = RideState(demandPairs = pairSupport, initialized = true, busy = true, server = repository.baseUrl, user = user,
            trips = if (!user.isAdmin) repository.decode(repository.get("trips")) else emptyList(), demands = if (user.isDriver) repository.decode(repository.get("demands")) else emptyList(),
            myTrips = if (user.isDriver) repository.decode(repository.get("trips", mapOf("mine" to "true"))) else emptyList(),
            myDemands = if (user.isPassenger) repository.decode(repository.get("demands", mapOf("mine" to "true"))) else emptyList(),
            pastDemands = if(user.isPassenger)repository.decode<List<Demand>>(repository.get("demands",mapOf("mine" to "true","history" to "true"))).filter {it.status in listOf("completed","cancelled")}else emptyList(),
            agreements = repository.decode(repository.get("agreements")), transfers = if (user.isDriver) repository.decode(repository.get("transfers")) else emptyList(),
            notices = repository.decode(repository.get("notices")), posts = repository.decode(repository.get("posts")),
            interests = repository.decode(repository.get("interests")),
            conversations = if(user.isAdmin)emptyList() else try {repository.decode(repository.get("conversations"))} catch(e:HttpException) {if(e.code()==404)emptyList() else throw e},
            sharingChatId=mutable.value.sharingChatId.takeIf {mutable.value.user?.id==user.id},
            chatLocations=if(mutable.value.user?.id==user.id)mutable.value.chatLocations else emptyList(),
            chatId=mutable.value.chatId.takeIf {mutable.value.user?.id==user.id},
            chatMessages=if(mutable.value.user?.id==user.id)mutable.value.chatMessages else emptyList(),
            drivers = repository.decode(repository.get("drivers")),
            profile = profileId?.let { repository.decode<User>(repository.get("users/$it")) },
            vouchRequests = if (user.canDrive) try {repository.decode(repository.get("vouches/pending"))} catch(e:HttpException) {if(e.code()==404)emptyList() else throw e} else emptyList(),
            acquaintances = if (user.canDrive) try {repository.decode(repository.get("vouches/acquaintances"))} catch(e:HttpException) {if(e.code()==404)emptyList() else throw e} else emptyList(),
            adminUsers = if (user.isAdmin) repository.decode(repository.get("admin/users")) else emptyList())
        if(generation==snapshotGeneration && repository.token==snapshotToken) {
            val current=mutable.value
            mutable.value=next.copy(busy=current.busy,message=current.message,undoNoticeId=current.undoNoticeId,undoConversationId=current.undoConversationId,
                demandDetail=current.demandDetail.takeIf {current.user?.id==user.id},
                chatId=current.chatId.takeIf {current.user?.id==user.id},chatMessages=if(current.user?.id==user.id)current.chatMessages else emptyList(),
                sharingChatId=current.sharingChatId.takeIf {current.user?.id==user.id},chatLocations=if(current.user?.id==user.id)current.chatLocations else emptyList())
        }
    }

    private suspend fun awaitServer() = repository.awaitServer {text->mutable.update {it.copy(connectionStatus=text)}}
    private fun task(success: String? = null, refresh: Boolean = true, wake: Boolean = true, onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                if(wake)awaitServer()
                block()
                if (refresh) try { loadAll() } catch(e:java.io.IOException) {
                    if(success==null)throw e
                    mutable.update {it.copy(message="$success；列表刷新暂未完成，请稍后刷新")}
                    onSuccess()
                    return@launch
                }
                if (success != null) mutable.update { it.copy(message = success) }
                onSuccess()
            } catch (e: Exception) {
                if (e is HttpException && e.code() == 403 && repository.token.isNotBlank()) runCatching { loadAll() }
                handle(e)
            }
            finally { mutable.update { it.copy(busy = false, connectionStatus = "") } }
        }
    }

    fun clearMessage() = mutable.update { it.copy(message = null, undoNoticeId = null, undoConversationId = null) }
    suspend fun readDemandForm(key:String):String = mutable.value.user?.id?.let {repository.readDemandForm(it,key)}.orEmpty()
    fun saveDemandForm(key:String,value:String) {
        val id=mutable.value.user?.id ?: return
        viewModelScope.launch {repository.saveDemandForm(id,key,value)}
    }
    fun message(text: String) = mutable.update { it.copy(message = text) }
    /** Debug-build only hook for automated UI tests; there is no user-facing server setting. */
    fun configureServer(url: String) {
        viewModelScope.launch {
            try { repository.server(url); mutable.update { it.copy(server = repository.baseUrl) } }
            catch (e: Exception) { handle(e) }
        }
    }
    fun refresh() = task { }
    fun login(server: String, phone: String, password: String, name: String?, role: String? = null) = task(wake = false) {
        repository.server(server)
        mutable.value = RideState(initialized = true, busy = true, server = repository.baseUrl)
        awaitServer()
        repository.authenticate(phone.trim(), password, name?.trim(), role)
    }
    fun logout() = task(refresh = false, wake = false) {
        try { repository.logout() }
        finally { mutableDraft.value = ""; draftAccount = null; mutable.value = RideState(initialized = true, server = repository.baseUrl) }
    }
    fun switchSpace() = task {
        val previous = mutable.value.user ?: return@task
        check(!previous.isAdmin) {"管理员不提供角色空间切换"}
        val role = if(previous.isDriver) "passenger" else "driver"
        // End sharing using the old space's session before replacing its token.
        sharingJob?.cancel(); sharingJob=null
        val sharingId=mutable.value.sharingChatId
        mutable.update {it.copy(sharingChatId=null,chatLocations=it.chatLocations.filter {p->p.user_id!=previous.id})}
        sharingId?.let { repository.delete("conversations/$it/location") }
        chatLoadJob?.cancel()
        val user = repository.switchSpace(role)
        ++snapshotGeneration
        draftAccount=null;mutableDraft.value="";lastPlaceCity=""
        mutable.value=RideState(initialized=true,busy=true,server=repository.baseUrl,user=user,
            message=if(user.isDriver)"已进入车主空间"else"已进入用户空间")
    }
    fun post(path: String, body: Any = emptyMap<String, String>(), success: String = "已保存", onSuccess: () -> Unit = {}) = task(success, onSuccess = onSuccess) { repository.post(path, body) }
    fun applyDriver(note: String, photos: Map<String, ByteArray>) = post("drivers/apply", mapOf(
        "note" to note,
        "photos" to applicationPhotoKinds.map { kind ->
            mapOf("kind" to kind, "data_base64" to android.util.Base64.encodeToString(requireNotNull(photos[kind]), android.util.Base64.NO_WRAP))
        }
    ), "申请已提交，请联系管理员核查")
    suspend fun adminPhoto(userId: Int, photoId: Int): ByteArray? = try {
        repository.media("admin/users/$userId/photos/$photoId")
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    fun put(path: String, body: Any, success: String = "已更新并通知乘客", onSuccess: () -> Unit = {}) = task(success, onSuccess = onSuccess) { repository.put(path, body) }
    fun interestVoiceSource(interestId:Int,voiceId:Int):Pair<String,Map<String,String>> = (repository.baseUrl+"interests/$interestId/voices/$voiceId") to mapOf("Authorization" to "Bearer ${repository.token}")
    fun sendDriverIntent(id:Int,price:Int,note:String,clips:List<IntentDraftVoice>,requestKey:String,done:()->Unit,tripId:Int?=null) = task("搭载意向已发送",onSuccess=done) {
        val voices=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {clips.map {clip ->
            if(clip.remoteId!=null)mapOf("id" to clip.remoteId,"duration_ms" to clip.durationMs) else {
                val file=java.io.File(requireNotNull(clip.path));check(file.length()<=1000000) {"录音过大，请重新录制"}
                mapOf("data_base64" to android.util.Base64.encodeToString(file.readBytes(),android.util.Base64.NO_WRAP),"duration_ms" to clip.durationMs)
            }
        }}
        val result=repository.post("demands/$id/interest",mapOf("total_price_cents" to price,"note" to note,"voices" to voices,"share_contact" to true,"request_key" to requestKey,"trip_id" to tripId)).asJsonObject
        val demand=mutable.value.demands.firstOrNull {it.id==id}
        val user=mutable.value.user
        if(demand!=null && user!=null)mutable.update {state->
            val old=state.interests.firstOrNull {it.occurrence_id==id && it.driver_id==user.id} ?: Interest()
            val sent=old.copy(id=result.get("id").asInt,trip_id=tripId,driver_id=user.id,driver_name=user.name,occurrence_id=id,
                passenger_name=demand.passenger_name,date=demand.date,time_window=demand.time_window,origin=demand.origin,destination=demand.destination,
                people=demand.people,status=demand.status,total_price_cents=price,source="driver_interest",note=note,stale=false)
            state.copy(interests=state.interests.filterNot {it.occurrence_id==id && it.driver_id==user.id}+sent)
        }
    }
    fun withdrawSentIntent(interestId:Int?,agreementId:Int?,done:()->Unit)=task("已撤回搭载意向",onSuccess=done) {
        if(agreementId!=null)repository.post("agreements/$agreementId/cancel?pending_only=true",emptyMap<String,String>())
        if(interestId!=null)repository.post("interests/$interestId/withdraw",emptyMap<String,String>())
        mutable.update {it.copy(interests=it.interests.filterNot {i->i.id==interestId},agreements=it.agreements.map {a->if(a.id==agreementId)a.copy(status="cancelled")else a})}
    }
    fun openConversation(interestId:Int,open:(String)->Unit) {
        var id=0
        task("对话已打开",onSuccess={open("chat/$id")}) {id=repository.decode<Conversation>(repository.post("interests/$interestId/conversation")).id}
    }
    fun openAgreementConversation(agreementId:Int,open:(String)->Unit) {
        var id=0
        task(onSuccess={open("chat/$id")}) {id=repository.decode<Conversation>(repository.post("agreements/$agreementId/conversation")).id}
    }
    private var conversationsLoading=false
    private var chatLoadJob:kotlinx.coroutines.Job?=null
    private var chatForeground=true
    private var businessRefreshPending=false
    fun refreshConversations() {
        refreshBusinessSnapshot()
    }
    fun refreshBusinessSnapshot() {
        if(mutable.value.user==null || mutable.value.busy || conversationsLoading)return
        conversationsLoading=true
        val owner=mutable.value.user?.id
        val token=repository.token
        val generation=snapshotGeneration
        viewModelScope.launch {try {
        if(mutable.value.user?.isAdmin==false) {
            val chats=repository.decode<List<Conversation>>(repository.get("conversations"))
            mutable.update {if(it.user?.id==owner && repository.token==token && snapshotGeneration==generation && !it.busy)it.copy(conversations=sortedConversations(chats))else it}
        }
        loadAll()
    } catch(e:CancellationException){throw e} catch(_:Exception) {} finally {conversationsLoading=false}}}
    fun enterChat(id:Int,foreground:Boolean=true) {chatLoadJob?.cancel();chatForeground=foreground;mutable.update {it.copy(chatId=id,chatMessages=if(it.chatId==id)it.chatMessages else emptyList())};loadChat(id)}
    fun setChatForeground(id:Int,value:Boolean) {if(mutable.value.chatId==id){chatForeground=value;if(value)loadChat(id) else {chatLoadJob?.cancel();stopChatSharing(id)}}}
    fun leaveChat(id:Int) {stopChatSharing(id);if(mutable.value.chatId==id)chatLoadJob?.cancel();mutable.update {if(it.chatId==id)it.copy(chatId=null) else it};refreshConversations()}
    fun loadChat(id:Int,older:Boolean=false) {
        val cutoff=System.currentTimeMillis()/1000.0-90
        mutable.update {it.copy(chatLocations=it.chatLocations.filter {point->point.updated_at>=cutoff})}
        val owner=mutable.value.user?.id ?: return
        val session=repository.token
        if(!chatForeground || chatLoadJob?.isActive==true)return
        chatLoadJob=viewModelScope.launch {try {
        if(mutable.value.chatId!=id)return@launch
        val first=mutable.value.chatMessages.firstOrNull()?.id
        val rows=repository.decode<List<ChatMessage>>(repository.get("conversations/$id/messages",if(older && first!=null)mapOf("before_id" to first.toString()) else emptyMap()))
        if(rows.any {m->m.kind=="order_event" && mutable.value.chatMessages.none {it.id==m.id && it.payload==m.payload && it.text==m.text}})businessRefreshPending=true
        mutable.update {if(it.chatId==id && it.user?.id==owner && repository.token==session)it.copy(chatMessages=(if(older)it.chatMessages+rows else it.chatMessages.filter {m->m.id<(rows.firstOrNull()?.id ?: Int.MIN_VALUE)}+rows).distinctBy {m->m.id}.sortedBy {m->m.id}) else it}
        val locations=repository.decode<List<SharedChatLocation>>(repository.get("conversations/$id/locations"))
        mutable.update {if(it.chatId==id && it.user?.id==owner && repository.token==session)it.copy(chatLocations=locations)else it}
        if(businessRefreshPending) {
            loadAll()
            businessRefreshPending=false
        }
        if(chatForeground && mutable.value.chatId==id && mutable.value.user?.id==owner && repository.token==session && rows.isNotEmpty())repository.post("conversations/$id/read",mapOf("last_id" to rows.last().id))
    } catch(e:CancellationException){throw e} catch(e:Exception){if(mutable.value.chatMessages.isEmpty())handle(e)}}}
    private var sharingJob:kotlinx.coroutines.Job?=null
    fun startChatSharing(id:Int) = task(refresh=false) {
        check(mutableMapConsent.value) {"请先同意地图服务"}
        val point=placeRepository.locate(fresh=true)
        repository.put("conversations/$id/location",mapOf("latitude" to point.latitude,"longitude" to point.longitude))
        mutable.update {it.copy(sharingChatId=id)}
        sharingJob?.cancel()
        sharingJob=viewModelScope.launch {
            try {while(mutable.value.sharingChatId==id) {
                kotlinx.coroutines.delay(10000)
                val next=placeRepository.locate(fresh=true)
                repository.put("conversations/$id/location",mapOf("latitude" to next.latitude,"longitude" to next.longitude))
            }} catch(e:CancellationException){throw e} catch(_:Exception) {stopChatSharing(id);message("定位或网络中断，位置共享已结束")}
        }
        loadChat(id)
    }
    fun stopChatSharing(id:Int) {
        if(mutable.value.sharingChatId!=id)return
        sharingJob?.cancel();sharingJob=null
        mutable.update {it.copy(sharingChatId=null,chatLocations=it.chatLocations.filter {p->p.user_id!=it.user?.id})}
        viewModelScope.launch {runCatching {repository.delete("conversations/$id/location")}}
    }
    fun sendChatPlace(id:Int,place:Place,done:()->Unit)=task(refresh=false,onSuccess={loadChat(id);refreshConversations();done()}) {
        repository.post("conversations/$id/attachments",mapOf("kind" to "location","request_key" to java.util.UUID.randomUUID().toString(),"latitude" to place.latitude,"longitude" to place.longitude,"title" to place.title.take(120),"address" to place.address.take(300)))
    }
    fun sendChatImage(id:Int,uri:android.net.Uri,key:String,done:()->Unit)=task(refresh=false,onSuccess={loadChat(id);refreshConversations();done()}) {
        val bytes=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val resolver=getApplication<Application>().contentResolver
            val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true}
            resolver.openInputStream(uri).use {android.graphics.BitmapFactory.decodeStream(it,null,bounds)}
            check(bounds.outWidth>0 && bounds.outHeight>0) {"无法读取这张图片"}
            var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600)sample*=2
            val bitmap=resolver.openInputStream(uri).use {android.graphics.BitmapFactory.decodeStream(it,null,android.graphics.BitmapFactory.Options().apply {inSampleSize=sample})} ?: error("无法读取图片")
            try {java.io.ByteArrayOutputStream().use {out->bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,75,out);out.toByteArray().also {check(it.size<=1000000) {"图片过大，请选择较小图片"}}}} finally {bitmap.recycle()}
        }
        repository.post("conversations/$id/attachments",mapOf("kind" to "image","request_key" to key,"image_base64" to android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP)))
    }
    suspend fun chatImage(id:Int,mid:Int)=repository.media("conversations/$id/messages/$mid/image")
    fun agreeIntent(id:Int,price:Int,open:(String)->Unit) {
        var order=0
        task("已约好",onSuccess={open("ride/$order")}) {order=repository.post("interests/$id/accept",mapOf("expected_price_cents" to price)).asJsonObject.get("id").asInt}
    }
    fun confirmDemandDate(id:Int,day:String,window:String,done:()->Unit)=task("已通知报价车主重新核对",onSuccess=done) {repository.post("demands/$id/confirm-date",mapOf("date" to day,"time_window" to window))}
    fun publishDriverTrips(items:List<Map<String,Any>>,returnTime:String,done:()->Unit)=task(if(returnTime.isNotBlank())"已发布 ${items.size*2} 趟行程" else "已发布 ${items.size} 趟行程",onSuccess=done) {
        require(items.isNotEmpty())
        val outbound=if(items.size==1)listOf(repository.decode<Trip>(repository.post("trips",items.first())))else repository.decode<List<Trip>>(repository.post("trips/batch",mapOf("items" to items)))
        if(returnTime.isNotBlank()) {
            val returns=outbound.map { t -> mapOf<String,Any>("date" to t.date,"time_window" to returnTime,"origin" to t.destination,"destination" to t.origin,"capacity" to t.capacity,"note" to t.note,"return_of_id" to t.id) }
            repository.post("trips/batch",mapOf("items" to returns))
        }
    }
    fun chatVoiceSource(cid:Int,mid:Int):Pair<String,Map<String,String>> = (repository.baseUrl+"conversations/$cid/messages/$mid/voice") to mapOf("Authorization" to "Bearer ${repository.token}")
    fun sendChatText(id:Int,text:String,key:String,done:()->Unit) = task(refresh=false,onSuccess={loadChat(id);refreshConversations();done()}) {
        repository.post("conversations/$id/messages",mapOf("text" to text,"request_key" to key))
    }
    fun sendChatVoice(id:Int,clip:IntentDraftVoice,done:()->Unit) = task(refresh=false,onSuccess={loadChat(id);refreshConversations();done()}) {
        val file=java.io.File(requireNotNull(clip.path))
        val encoded=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {check(file.length()<=1000000);android.util.Base64.encodeToString(file.readBytes(),android.util.Base64.NO_WRAP)}
        repository.post("conversations/$id/messages",mapOf("voice_base64" to encoded,"duration_ms" to clip.durationMs,"request_key" to file.name))
    }
    fun deleteOrderEntry(id: Int) = task("订单已从列表移除") { repository.delete("agreements/$id/list-entry") }
    fun deleteNotice(id: Int) = task("消息已删除", onSuccess = { mutable.update { it.copy(undoNoticeId = id) } }) { repository.delete("notices/$id") }
    fun restoreNotice(id: Int) = post("notices/$id/restore", success = "消息已恢复")
    fun deleteConversation(id: Int) = task("对话已删除", onSuccess = { mutable.update { it.copy(undoConversationId = id) } }) { repository.delete("conversations/$id") }
    fun pinConversation(c:Conversation)=task(if(c.pinned)"已取消置顶"else"已置顶对话") {
        val changed=repository.decode<Conversation>(repository.put("conversations/${c.id}/pin",mapOf("pinned" to !c.pinned)))
        mutable.update {it.copy(conversations=sortedConversations(it.conversations.map {old->if(old.id==changed.id)changed else old}))}
    }
    fun restoreConversation(id: Int) = post("conversations/$id/restore", success = "对话已恢复")
    fun publishDemand(body: Any, finished: (Int) -> Unit) {
        var id = 0
        task("需求已发布", onSuccess = { finished(id) }) {
            id = repository.decode<List<Demand>>(repository.post("demands", body)).first().id
        }
    }
    fun publishJourneys(body: Any, finished: (List<Demand>) -> Unit) {
        var result: List<Demand> = emptyList()
        // Publishing is committed by this response. Navigation must not depend on
        // unrelated list requests succeeding after the server has accepted the demand.
        task("需求已发布", refresh = false, onSuccess = { finished(result) }) {
            result = repository.decode(repository.post("demands", body))
            val ids=result.map {it.id}.toSet()
            mutable.update {it.copy(myDemands=it.myDemands.filterNot {d ->d.id in ids}+result)}
        }
    }
    fun profile(id: Int) = task(refresh = false) { mutable.update { it.copy(profile = repository.decode(repository.get("users/$id"))) } }
    fun demandDetail(id: Int) = task(refresh = false) { mutable.update { it.copy(demandDetail = repository.decode(repository.get("demands/$id"))) } }
    fun closeProfile() = mutable.update { it.copy(profile = null) }
    fun searchPlaces(keyword: String) = task(refresh = false) {
        val places = repository.decode<List<Place>>(repository.get("places", mapOf("keyword" to keyword)))
        mutable.update { it.copy(places = places) }
    }
    suspend fun findPlaces(keyword: String, city: String, near: Place?): List<Place> {
        if (mutableMapConsent.value && android.os.Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("arm") == true) {
            try { return placeRepository.search(keyword, city, near) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Existing web service remains a fallback for a disabled SDK key. */ }
        }
        return repository.decode(repository.get("places", buildMap { put("keyword", keyword); if(city.isNotBlank())put("region",city) }))
    }
    suspend fun resolvePlace(latitude: Double, longitude: Double): ResolvedPlace {
        check(mutableMapConsent.value) { "请先同意地图服务" }
        return placeRepository.resolve(latitude, longitude)
    }
    suspend fun locatePlace(): Place {
        check(mutableMapConsent.value) { "请先同意地图服务" }
        return placeRepository.locate()
    }
    fun recentDevicePlace(): Place? = if(mutableMapConsent.value)placeRepository.recentDevicePlace()else null
    suspend fun recentPlaces(): List<Place> = mutable.value.user?.id?.let { repository.recentPlaces(it) }.orEmpty()
    fun rememberPlace(place: Place) {
        place.city?.takeIf {it.isNotBlank()}?.let {lastPlaceCity=it}
        val id=mutable.value.user?.id ?: return
        viewModelScope.launch { repository.rememberPlace(id,place) }
    }
    suspend fun favoritePlaces(): List<FavoritePlace> = mutable.value.user?.id?.let { repository.favoritePlaces(it) }.orEmpty()
    suspend fun saveFavoritePlace(place: Place, remark: String) { mutable.value.user?.id?.let { repository.saveFavoritePlace(it, place, remark) } }
    suspend fun deleteFavoritePlace(place: Place) { mutable.value.user?.id?.let { repository.deleteFavoritePlace(it, place) } }
    suspend fun clearRecentPlaces() { mutable.value.user?.id?.let { repository.clearRecentPlaces(it) } }
    fun routeSummary(tripId: Int) = task(refresh = false) {
        val rows = repository.decode<List<RouteSummary>>(repository.get("trips/$tripId/route-summary"))
        mutable.update { it.copy(routeSummary = rows, routeTripId = tripId) }
    }
    fun history(id: Int) = task(refresh = false) {
        val rows = repository.decode<List<HistoryEntry>>(repository.get("agreements/$id/history"))
        mutable.update { it.copy(history = rows, historyId = id) }
    }
    fun discoverDrivers(q: String = "", date: String = "", favoritesFirst: Boolean = false) = task(refresh = false) {
        val rows = repository.decode<List<DiscoverDriver>>(repository.get("drivers/discover", buildMap {
            put("q", q); if (date.isNotBlank()) put("date", date); put("favorites_first", favoritesFirst.toString())
        }))
        mutable.update { it.copy(discoverDrivers = rows) }
    }
    fun driverSchedule(id: Int) = task(refresh = false) {
        mutable.update { it.copy(driverSchedule = repository.decode(repository.get("drivers/$id/schedule"))) }
    }
    fun favoriteDriver(id: Int, active: Boolean, q: String, date: String, favoritesFirst: Boolean) = task(success = if (active) "已取消红心" else "已标记红心", refresh = false) {
        if (active) repository.delete("me/favorite-drivers/$id") else repository.put("me/favorite-drivers/$id", emptyMap<String, String>())
        val rows = repository.decode<List<DiscoverDriver>>(repository.get("drivers/discover", buildMap {
            put("q", q); if (date.isNotBlank()) put("date", date); put("favorites_first", favoritesFirst.toString())
        }))
        mutable.update { it.copy(discoverDrivers = rows, driverSchedule = it.driverSchedule?.let { s -> if (s.driver.id == id) s.copy(favorite = !active) else s }) }
    }
    fun createAndApply(trip: Trip, people: Int, pickup: String, dropoff: String, phone: Boolean, onSuccess: () -> Unit = {}) = task("申请已发送，车主确认后才算约好", onSuccess = onSuccess) {
        val existing = mutable.value.myDemands.firstOrNull { it.date == trip.date && it.origin == trip.origin && it.destination == trip.destination && it.pickup == pickup && it.dropoff == dropoff && it.people == people && it.status in listOf("open", "matched") }
        require(existing?.status != "matched") { "这次出行已有约定，请先到我的安排查看" }
        val items = listOf(mapOf("date" to trip.date, "time_window" to trip.time_window, "origin" to trip.origin, "destination" to trip.destination, "people" to people, "pickup" to pickup, "dropoff" to dropoff))
        val occurrenceId = existing?.id ?: repository.decode<List<Demand>>(repository.post("demands", mapOf("title" to "搭乘申请", "items" to items))).first().id
        repository.post("trips/${trip.id}/applications", mapOf("occurrence_id" to occurrenceId, "source" to if (phone) "phone" else "app", "share_contact" to true))
    }
}
