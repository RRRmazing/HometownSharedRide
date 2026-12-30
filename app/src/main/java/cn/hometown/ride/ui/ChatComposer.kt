package cn.hometown.ride.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

data class ChatRecording(val cancelling:Boolean=false,val seconds:Int=0,val level:Float=0f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ChatComposer(id:Int,state:RideState,vm:RideViewModel,onLocation:(Boolean)->Unit,onRecording:(ChatRecording?)->Unit) {
    var text by rememberSaveable(id) {mutableStateOf("")}
    var key by rememberSaveable(id) {mutableStateOf(UUID.randomUUID().toString())}
    var voice by rememberSaveable(id) {mutableStateOf(false)}
    var expanded by rememberSaveable(id) {mutableStateOf(false)}
    var locations by remember {mutableStateOf(false)}
    var pendingVoice by remember {mutableStateOf<IntentDraftVoice?>(null)}
    var pendingImage by remember {mutableStateOf<android.net.Uri?>(null)}
    var imageKey by remember {mutableStateOf("")}
    var cameraUri by remember {mutableStateOf<android.net.Uri?>(null)}
    val ownedFiles=remember {mutableListOf<File>()}
    val context=LocalContext.current
    val keyboard=LocalSoftwareKeyboardController.current
    fun sendVoice(clip:IntentDraftVoice) {pendingVoice=clip;vm.sendChatVoice(id,clip) {File(clip.path!!).delete();pendingVoice=null}}
    fun sendImage(uri:android.net.Uri) {pendingImage=uri;vm.sendChatImage(id,uri,imageKey) {pendingImage=null}}
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri->uri?.let {imageKey=UUID.randomUUID().toString();sendImage(it)}}
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) {ok->if(ok)cameraUri?.let {imageKey=UUID.randomUUID().toString();sendImage(it)}}
    DisposableEffect(id) {onDispose {ownedFiles.forEach {it.delete()}}}
    fun sendText() {if(text.isNotBlank() && !state.busy)vm.sendChatText(id,text,key) {text="";key=UUID.randomUUID().toString()}}
    Surface(color=ChatInputSurface,shadowElevation=1.dp) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color=Border)
            Row(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=6.dp),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                IconButton(onClick={voice=!voice;expanded=false;keyboard?.hide()},enabled=!state.busy) {Icon(if(voice)Icons.Outlined.Keyboard else Icons.Outlined.VolumeUp,if(voice)"切换到键盘模式"else"切换到语音模式",Modifier.size(32.dp).border(1.5.dp,TextPrimary,CircleShape).padding(5.dp))}
                if(voice)HoldToTalk(Modifier.weight(1f),!state.busy && pendingVoice==null,{clip->ownedFiles.add(File(clip.path!!));sendVoice(clip)},onRecording,vm::message)
                else BasicTextField(text,{text=limitedCharacters(it,1000);key=UUID.randomUUID().toString()},enabled=!state.busy,maxLines=5,textStyle=MaterialTheme.typography.bodyLarge,
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Send),keyboardActions=KeyboardActions(onSend={sendText()}),
                    modifier=Modifier.weight(1f).heightIn(min=44.dp,max=140.dp).background(Color.White,MaterialTheme.shapes.extraSmall).semantics {contentDescription="发送消息"},
                    decorationBox={inner->Box(Modifier.padding(horizontal=10.dp,vertical=10.dp),contentAlignment=Alignment.CenterStart) {if(text.isEmpty())Text("发送消息",color=TextSecondary);inner()}})
                FilledTonalButton(onClick={sendText()},enabled=!state.busy && !voice && text.isNotBlank(),contentPadding=PaddingValues(horizontal=10.dp),modifier=Modifier.heightIn(min=44.dp)) {Text("发送")}
                IconButton(onClick={expanded=!expanded;keyboard?.hide()},enabled=!state.busy) {Icon(Icons.Outlined.AddCircleOutline,"更多功能",Modifier.size(30.dp))}
            }
            pendingVoice?.takeIf {!state.busy}?.let {clip->Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {Text("语音待发送",Modifier.weight(1f));TextButton(onClick={sendVoice(clip)}) {Text("重试")};TextButton(onClick={File(clip.path!!).delete();pendingVoice=null}) {Text("取消")}}}
            pendingImage?.takeIf {!state.busy}?.let {uri->Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {Text("图片待发送",Modifier.weight(1f));TextButton(onClick={sendImage(uri)}) {Text("重试")};TextButton(onClick={pendingImage=null}) {Text("取消")}}}
            if(expanded)Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=24.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                ChatTool("相册",Icons.Outlined.PhotoLibrary) {expanded=false;gallery.launch("image/*")}
                ChatTool("拍摄",Icons.Outlined.PhotoCamera) {
                    expanded=false
                    val dir=File(context.cacheDir,"chat-camera").apply {mkdirs()};val file=File.createTempFile("photo-",".jpg",dir);ownedFiles.add(file)
                    cameraUri=FileProvider.getUriForFile(context,context.packageName+".chatfiles",file)
                    runCatching {camera.launch(cameraUri!!)}.onFailure {vm.message("当前设备没有可用相机")}
                }
                ChatTool("位置",Icons.Outlined.LocationOn) {locations=true}
            }
        }
    }
    if(locations)ModalBottomSheet(onDismissRequest={locations=false},dragHandle=null) {
        TextButton(onClick={locations=false;expanded=false;onLocation(false)},Modifier.fillMaxWidth().height(64.dp)) {Text("发送位置",style=MaterialTheme.typography.titleLarge)}
        HorizontalDivider(color=Border)
        TextButton(onClick={locations=false;expanded=false;onLocation(true)},Modifier.fillMaxWidth().height(64.dp)) {Text("共享实时位置",style=MaterialTheme.typography.titleLarge)}
        HorizontalDivider(Modifier.height(8.dp),color=ChatInputSurface)
        TextButton(onClick={locations=false},Modifier.fillMaxWidth().height(64.dp)) {Text("取消",style=MaterialTheme.typography.titleLarge)}
    }
}

@Composable private fun ChatTool(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit) {
    Column(Modifier.clickable(onClick=click),horizontalAlignment=Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick=click,modifier=Modifier.size(64.dp),shape=MaterialTheme.shapes.medium,colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=Color.White)) {Icon(icon,label,Modifier.size(30.dp))}
        Text(label,Modifier.padding(top=8.dp),color=TextSecondary)
    }
}

@Suppress("DEPRECATION")
@Composable private fun HoldToTalk(modifier:Modifier,enabled:Boolean,send:(IntentDraftVoice)->Unit,display:(ChatRecording?)->Unit,error:(String)->Unit) {
    val context=LocalContext.current
    var recorder by remember {mutableStateOf<MediaRecorder?>(null)}
    var file by remember {mutableStateOf<File?>(null)}
    var started by remember {mutableLongStateOf(0L)}
    var cancelling by remember {mutableStateOf(false)}
    val sendLatest by rememberUpdatedState(send);val displayLatest by rememberUpdatedState(display)
    fun finish(cancel:Boolean) {
        val r=recorder ?: return;recorder=null
        val duration=(SystemClock.elapsedRealtime()-started).toInt().coerceAtMost(60000)
        val ok=runCatching {r.stop()}.isSuccess;r.release();val target=file;file=null;displayLatest(null)
        if(cancel || !ok || duration<500 || target==null){target?.delete();if(!cancel)error("说话时间太短，请重试")}
        else sendLatest(IntentDraftVoice(path=target.absolutePath,durationMs=duration))
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {if(!it)error("未获得麦克风权限，可以使用文字")}
    val threshold=with(LocalDensity.current) {72.dp.toPx()}
    LaunchedEffect(recorder) {while(recorder!=null) {val duration=SystemClock.elapsedRealtime()-started;displayLatest(ChatRecording(cancelling,(duration/1000).toInt(),runCatching {recorder?.maxAmplitude?.div(32768f) ?: 0f}.getOrDefault(0f)));if(duration>=60000){finish(cancelling);break};delay(100)}}
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver {_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)finish(true)}
        lifecycle.addObserver(observer);onDispose {lifecycle.removeObserver(observer)}
    }
    DisposableEffect(Unit) {onDispose {recorder?.let {runCatching {it.stop()};it.release()};file?.delete();displayLatest(null)}}
    Box(modifier.heightIn(min=44.dp).background(Color.White,MaterialTheme.shapes.extraSmall).border(1.dp,Border,MaterialTheme.shapes.extraSmall).semantics {contentDescription="按住说话"}.pointerInput(enabled) {
        awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false)
            if(!enabled)return@awaitEachGesture
            if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){permission.launch(Manifest.permission.RECORD_AUDIO);return@awaitEachGesture}
            val target=File.createTempFile("chat-voice-",".m4a",context.cacheDir);file=target
            try {
                val r=if(Build.VERSION.SDK_INT>=31)MediaRecorder(context)else MediaRecorder();recorder=r
                r.setAudioSource(MediaRecorder.AudioSource.MIC);r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);r.setAudioEncodingBitRate(48000);r.setAudioSamplingRate(24000);r.setOutputFile(target.absolutePath);r.prepare();r.start();started=SystemClock.elapsedRealtime();cancelling=false
                displayLatest(ChatRecording())
                while(true) {val change=awaitPointerEvent().changes.firstOrNull {it.id==down.id} ?: break;cancelling=change.position.y < -threshold;change.consume();if(!change.pressed){finish(cancelling);break}}
                if(recorder!=null)finish(true)
            } catch(_:kotlinx.coroutines.CancellationException) {finish(true);throw kotlinx.coroutines.CancellationException()} catch(_:Exception) {finish(true);error("无法开始录音，请检查麦克风权限")}
        }
    },contentAlignment=Alignment.Center) {Text("按住 说话",style=MaterialTheme.typography.bodyLarge,modifier=Modifier.padding(vertical=10.dp))}
}

@Composable internal fun RecordingOverlay(recording:ChatRecording) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.68f)),contentAlignment=Alignment.Center) {
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Surface(color=if(recording.cancelling)Danger else ChatRecordingBubble,shape=MaterialTheme.shapes.large,modifier=Modifier.size(180.dp,100.dp)) {
                Canvas(Modifier.padding(30.dp)) {repeat(19) {i->val h=(.15f+recording.level.coerceIn(0f,1f)*(.5f+kotlin.math.abs(kotlin.math.sin(i*1.7f))))*size.height;val x=size.width*i/18;drawLine(Color.Black.copy(alpha=.65f),Offset(x,size.height/2-h/2),Offset(x,size.height/2+h/2),4.dp.toPx())}}
            }
            Text("${recording.seconds}s",color=Color.White,modifier=Modifier.padding(16.dp))
            Text(if(recording.cancelling)"松开取消"else"松开发送，上滑取消",color=Color.White,style=MaterialTheme.typography.titleLarge)
        }
    }
}
