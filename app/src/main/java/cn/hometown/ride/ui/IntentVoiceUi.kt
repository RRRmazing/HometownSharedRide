package cn.hometown.ride.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cn.hometown.ride.data.*
import java.io.File
import kotlinx.coroutines.delay

data class IntentDraftVoice(val remoteId:Int?=null,val path:String?=null,val durationMs:Int)
fun limitedCharacters(value:String,max:Int):String { val points=value.codePoints().limit(max.toLong()).toArray();return String(points,0,points.size) }
private fun routeCity(region:String):String? = region.split("·").map{it.trim()}.firstOrNull{it.endsWith("市") || it.endsWith("州") || it.endsWith("盟") || it.endsWith("地区")}?.takeIf{it.isNotBlank()}
/** A driver trip can take this demand only when both travel in the same city direction. */
fun routeDirectionMatches(demandOrigin:String,demandDestination:String,tripOrigin:String,tripDestination:String):Boolean {
    val from=routeCity(demandOrigin) ?: return true
    val to=routeCity(demandDestination) ?: return true
    val tripFrom=routeCity(tripOrigin) ?: return true
    val tripTo=routeCity(tripDestination) ?: return true
    return from==tripFrom && to==tripTo
}

private object VoicePlaybackSession {var owner:Any?=null;var stop:(()->Unit)?=null}
@Composable fun VoicePlayerButton(label:String,source:Pair<String,Map<String,String>>,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val owner=remember(source.first) {Any()}
    val lifecycle=(context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    var player by remember(source.first) {mutableStateOf<MediaPlayer?>(null)}
    var playing by remember(source.first) {mutableStateOf(false)}
    var loading by remember(source.first) {mutableStateOf(false)}
    var failed by remember(source.first) {mutableStateOf(false)}
    fun finishPlayback() {
        player?.release();player=null;playing=false;loading=false
        if(VoicePlaybackSession.owner===owner){VoicePlaybackSession.owner=null;VoicePlaybackSession.stop=null}
    }
    DisposableEffect(source.first,lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver {_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)finishPlayback()}
        lifecycle?.addObserver(observer)
        onDispose {lifecycle?.removeObserver(observer);finishPlayback()}
    }
    OutlinedButton(onClick={
        if(playing || loading)finishPlayback()
        else {
            VoicePlaybackSession.stop?.invoke();VoicePlaybackSession.owner=owner;VoicePlaybackSession.stop={finishPlayback()}
            failed=false;loading=true
            runCatching {
                player=MediaPlayer().apply {
                    if(source.first.startsWith("http"))setDataSource(context,android.net.Uri.parse(source.first),source.second) else setDataSource(source.first)
                    setOnPreparedListener {loading=false;playing=true;it.start()}
                    setOnCompletionListener {finishPlayback()}
                    setOnErrorListener {_,_,_->failed=true;finishPlayback();true}
                    prepareAsync()
                }
            }.onFailure {failed=true;finishPlayback()}
        }
    },modifier=modifier.heightIn(min=RideSpace.control)) {
        Icon(if(playing)Icons.Outlined.Stop else Icons.Outlined.PlayArrow,null)
        Text(if(failed) "播放失败，点击重试" else if(loading) "正在载入" else if(playing) "停止播放" else label)
    }
}

@Composable fun VoiceRecorderButton(enabled:Boolean,onReady:(IntentDraftVoice)->Unit,onRecording:(Boolean)->Unit={},error:(String)->Unit) {
    val context=LocalContext.current
    var recorder by remember {mutableStateOf<MediaRecorder?>(null)}
    var file by remember {mutableStateOf<File?>(null)}
    var started by remember {mutableLongStateOf(0L)}
    var elapsed by remember {mutableIntStateOf(0)}
    fun finish() {
        val current=recorder ?: return
        recorder=null;onRecording(false)
        val duration=(SystemClock.elapsedRealtime()-started).toInt().coerceAtMost(60000)
        val success=runCatching {current.stop()}.isSuccess
        current.release()
        val recorded=file;file=null
        if(success && duration>=500 && recorded!=null && recorded.length() in 16..1000000)onReady(IntentDraftVoice(path=recorded.absolutePath,durationMs=duration))
        else {recorded?.delete();error("录音太短或未录制成功，请重试")}
    }
    fun begin() {
        if(!enabled || recorder!=null)return
        val target=File.createTempFile("ride-voice-",".m4a",context.cacheDir)
        file=target
        runCatching {
            val r=if(Build.VERSION.SDK_INT>=31)MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            recorder=r
            r.setAudioSource(MediaRecorder.AudioSource.MIC);r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);r.setAudioEncodingBitRate(48000);r.setAudioSamplingRate(24000)
            r.setMaxDuration(60000);r.setOutputFile(target.absolutePath)
            r.setOnInfoListener {_,what,_->if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED)finish()}
            r.prepare();r.start();started=SystemClock.elapsedRealtime();elapsed=0;onRecording(true)
        }.onFailure {recorder?.release();recorder=null;file?.delete();file=null;error("无法开始录音，请检查麦克风权限")}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {if(it)begin() else error("未获得麦克风权限，仍可发送文字")}
    val lifecycle=(context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    DisposableEffect(lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver {_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP && recorder!=null)finish()}
        lifecycle?.addObserver(observer)
        onDispose {lifecycle?.removeObserver(observer)}
    }
    LaunchedEffect(recorder) {while(recorder!=null){elapsed=((SystemClock.elapsedRealtime()-started)/1000).toInt();delay(200)}}
    DisposableEffect(Unit) {onDispose {recorder?.let {runCatching {it.stop()};it.release()};file?.delete()}}
    OutlinedButton(onClick={if(recorder!=null)finish() else if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)begin() else permission.launch(Manifest.permission.RECORD_AUDIO)},enabled=enabled || recorder!=null) {
        Icon(if(recorder!=null)Icons.Outlined.Stop else Icons.Outlined.Mic,null)
        Text(if(recorder!=null) "完成录音 ${elapsed}s" else "录一条语音")
    }
}

@Composable fun DriverIntentComposer(d:Demand,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit={}) {
    val existing=state.interests.find {it.occurrence_id==d.id && it.driver_id==state.user?.id}
    val detail=state.demandDetail?.takeIf {it.id==d.id && it.revision==d.revision}
    var detailRequested by remember(d.id,d.revision) {mutableStateOf(false)}
    LaunchedEffect(d.id,d.revision,state.busy) { if(detail==null && !state.busy && !detailRequested) { detailRequested=true; vm.demandDetail(d.id) } }
    val trips=if(d.date_flexible)emptyList()else state.myTrips.filter {it.date==d.date && it.status=="open" && it.remaining>=d.people && routeDirectionMatches(d.origin,d.destination,it.origin,it.destination)}
    var tripId by remember(d.id) {mutableStateOf(existing?.trip_id ?: trips.singleOrNull()?.id)}
    LaunchedEffect(trips.map {it.id}) {
        if(trips.none {it.id==tripId})tripId=null
        if(tripId==null && trips.size==1)tripId=trips.single().id
    }
    var price by remember(d.id) {mutableStateOf(existing?.total_price_cents?.let {java.math.BigDecimal(it).movePointLeft(2).toPlainString()} ?: "")}
    var note by remember(d.id) {mutableStateOf(existing?.note.orEmpty())}
    var consent by remember(d.id) {mutableStateOf(true)}
    var recording by remember {mutableStateOf(false)}
    var clips:List<IntentDraftVoice> by remember(d.id) {mutableStateOf<List<IntentDraftVoice>>(existing?.voices?.map {IntentDraftVoice(remoteId=it.id,durationMs=it.duration_ms)} ?: emptyList())}
    val requestKey=remember(d.id,price,note,clips,tripId) {java.util.UUID.randomUUID().toString()}
    val files=remember {mutableListOf<String>()}
    DisposableEffect(d.id) {onDispose {files.forEach {File(it).delete()}}}
    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar("发送搭载意向",back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            Panel {
                Text("${d.date} · ${d.time_window} · ${d.people} 人",fontWeight=FontWeight.Bold)
                if(detail!=null) {
                    PlaceStrip(detail.origin,detail.pickup,true,open)
                    PlaceStrip(detail.destination,detail.dropoff,false,open)
                } else {
                    RouteLine(d.origin,d.destination)
                    Text("正在读取乘客设置的精确地点…",color=TextSecondary,style=MaterialTheme.typography.bodySmall)
                }
            }
            if(!d.date_flexible) {
                Text("将乘客加入我的行程计划中的：",style=MaterialTheme.typography.titleMedium)
                trips.forEach {t->Row(verticalAlignment=Alignment.CenterVertically) {RadioButton(selected=tripId==t.id,onClick={tripId=t.id});Text("${t.time_window} · ${t.origin} → ${t.destination}",Modifier.weight(1f))}}
                if(trips.isEmpty())TextButton(onClick={open("publish")}) {Text("先发布这一天的行程")}
            }
            Field("本次总价（元）",price,{price=it})
            Field("备注（选填，最多80字）",note,{note=limitedCharacters(it,80)},lines=3)
            Text("${note.codePointCount(0,note.length)}/80",color=TextSecondary)
            Text("语音备注 · ${clips.size}/5",style=MaterialTheme.typography.titleMedium)
            clips.forEachIndexed {index,clip -> Row(verticalAlignment=Alignment.CenterVertically) {
                val source=clip.path?.let {it to emptyMap<String,String>()} ?: vm.interestVoiceSource(existing!!.id,clip.remoteId!!)
                VoicePlayerButton("语音 ${index+1} · ${(clip.durationMs+999)/1000}秒",source,Modifier.weight(1f))
                IconButton(onClick={clips=clips-clip},enabled=!state.busy && !recording) {Icon(Icons.Outlined.Delete,"删除语音 ${index+1}")}
            } }
            VoiceRecorderButton(!state.busy && clips.size<5,{clip->files.add(clip.path!!);clips=clips+clip},{recording=it},vm::message)
            Text("每条最长60秒，可录多条",color=TextSecondary)
            Row(verticalAlignment=Alignment.CenterVertically) {Checkbox(consent,{consent=it});Text("向乘客提供我在设置中选择的联系方式",Modifier.weight(1f))}
        }
        ActionButton(onClick={quoteCents(price)?.let {vm.sendDriverIntent(d.id,it,note,clips,requestKey,back,tripId)}},enabled=!state.busy && !recording && consent && quoteCents(price)!=null && (d.date_flexible || trips.any {it.id==tripId}),modifier=Modifier.fillMaxWidth().padding(RideSpace.page)) {Text("发送报价与搭载意向")}
    }
}

@Composable fun DriverIntentCard(i:Interest,passenger:Boolean=false,stops:PassengerStops?=null,open:()->Unit) {
    Surface(shape=MaterialTheme.shapes.medium,color=CardSurface,modifier=Modifier.fillMaxWidth().padding(vertical=RideSpace.small).clickable(onClick=open)) {
        Column(Modifier.padding(RideSpace.card),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
            Row {Text(if(passenger)i.passenger_name else i.driver_name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Text(priceText(i.total_price_cents),color=Brand,fontWeight=FontWeight.Bold)}
            Text("${i.date} · ${i.time_window} · ${i.people} 人")
            if(stops!=null) PassengerPlaces(stops) else RouteLine(i.origin,i.destination)
            if(i.note.isNotBlank())Text(i.note,maxLines=2,color=TextSecondary)
            if(i.voices.isNotEmpty())Text("${i.voices.size} 条语音",color=Brand)
            if(i.stale)Text("需求已修改，请重新核对报价",color=Danger)
        }
    }
}

@Composable fun DriverIntentDetails(i:Interest,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit,agreement:Agreement?=null) {
    val liveOrder=agreement?.takeIf {it.status!="pending"} ?: state.agreements.firstOrNull {it.occurrence_id==i.occurrence_id && it.driver_id==i.driver_id && it.status=="confirmed"}
    if(liveOrder!=null) {AgreementDetails(liveOrder,state,vm,back,open);return}
    val own=state.user?.isDriver==true && i.driver_id==state.user.id
    val revision=state.demands.firstOrNull {it.id==i.occurrence_id}?.revision
    val detail=state.demandDetail?.takeIf {it.id==i.occurrence_id && (revision==null || it.revision==revision)}
    var requested by remember(i.occurrence_id,revision) {mutableStateOf(false)}
    var adjustQuote by remember {mutableStateOf(false)}
    var withdraw by remember {mutableStateOf(false)}
    LaunchedEffect(i.occurrence_id,revision,state.busy) {if(own && detail==null && !state.busy && !requested) {requested=true;vm.demandDetail(i.occurrence_id)}}
    Column(Modifier.fillMaxSize()) {
        PageBar(if(own)"我的搭载意向"else"车主搭载意向",back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            Panel {
                Text("${i.date} · ${i.time_window} · ${i.people} 人")
                if(state.user?.isPassenger==true) PassengerPlaces(passengerStops(state,i.occurrence_id))
                else {
                    PlaceStrip(i.origin,detail?.pickup.orEmpty(),true,open)
                    PlaceStrip(i.destination,detail?.dropoff.orEmpty(),false,open)
                }
            }
            Text(if(own)i.passenger_name else i.driver_name,style=MaterialTheme.typography.titleMedium)
            Text(priceText(i.total_price_cents),style=MaterialTheme.typography.headlineLarge,color=Brand,fontWeight=FontWeight.Bold)
            if(i.stale)Text("需求已修改，需车主重新核对报价",color=Danger)
            ContactBlock(i.contact_phone,i.contact_wechat,{if(agreement!=null)vm.openAgreementConversation(agreement.id,open)else vm.openConversation(i.id,open)},!state.busy)
            if(own && i.status=="open")TextButton(onClick={if(agreement!=null)adjustQuote=true else open("quote/${i.occurrence_id}")},enabled=!state.busy) {Text("调整意向与报价")}
            if(i.note.isNotBlank()) {Text("车主备注",style=MaterialTheme.typography.titleMedium);Text(i.note)}
            i.voices.forEachIndexed {index,v->VoicePlayerButton("语音 ${index+1} · ${(v.duration_ms+999)/1000}秒",vm.interestVoiceSource(i.id,v.id),Modifier.fillMaxWidth())}
            if(state.user?.isPassenger==true && i.status=="open" && !i.date_flexible && !i.stale && i.total_price_cents!=null)ActionButton(onClick={
                if(agreement!=null)vm.post("agreements/${agreement.id}/confirm",mapOf("expected_price_cents" to i.total_price_cents),"已约好") {open("ride/${agreement.id}")}
                else vm.agreeIntent(i.id,i.total_price_cents,open)
            },enabled=!state.busy,modifier=Modifier.fillMaxWidth()) {Text("同意报价并约好")}
            if(own && i.status=="open")TextButton(onClick={withdraw=true},enabled=!state.busy) {Text("撤回这次意向",color=Danger)}
            if(!own && agreement!=null)TextButton(onClick={vm.post("agreements/${agreement.id}/reject",success="已告知对方不合适",onSuccess=back)},enabled=!state.busy) {Text("不合适",color=Danger)}
            if(i.status!="open")StatusTag(i.status)
            TextButton(onClick={open("driver/${i.driver_id}")}) {Text("查看车主行程")}
        }
    }
    if(adjustQuote && agreement!=null)QuoteDialog("调整搭载报价","${i.date} · ${i.origin} → ${i.destination}",i.people,state,i.total_price_cents,
        {price->vm.put("agreements/${agreement.id}/quote",mapOf("total_price_cents" to price,"share_contact" to true),"报价已更新") {adjustQuote=false}}) {adjustQuote=false}
    if(withdraw)ConfirmDialog("撤回搭载意向","撤回后该需求会重新出现在找乘客页面。若对方已经确认，请在有效订单中沟通后取消约定。",{withdraw=false}) {
        vm.withdrawSentIntent(i.id.takeIf {it>0},agreement?.id,back)
    }
}
