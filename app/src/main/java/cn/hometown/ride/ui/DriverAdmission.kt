package cn.hometown.ride.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import cn.hometown.ride.data.User
import cn.hometown.ride.data.applicationPhotoKinds
import cn.hometown.ride.data.applicationPhotoLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

@Composable fun DriverJoinEntry(user:User, open:()->Unit) {
    Surface(onClick=open,color=BrandSoft,shape=RoundedCornerShape(RideShape.field),modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
        Row(Modifier.padding(20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Outlined.DirectionsCar,null,Modifier.size(44.dp),tint=Brand)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("成为顺风车车主",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Text(if(user.driver_status=="pending")"申请审核中 · 查看进度" else "顺路同行，分享空座",style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
            }
            Icon(Icons.Outlined.ChevronRight,"申请成为车主",tint=Brand)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DriverAdmissionPage(user:User,busy:Boolean,back:()->Unit,onError:(String)->Unit={},submit:(String,Map<String,ByteArray>)->Unit) {
    var editing by rememberSaveable {mutableStateOf(false)}
    val savedNote = user.vehicle_evidence.ifBlank { user.vehicle }
    var note by rememberSaveable(user.id) {mutableStateOf(savedNote)}
    var acknowledged by rememberSaveable {mutableStateOf(false)}
    val photos = remember(user.id) { mutableStateMapOf<String, ByteArray>() }
    var chooseKind by remember { mutableStateOf<String?>(null) }
    var pendingKind by remember { mutableStateOf<String?>(null) }
    var cameraKind by remember { mutableStateOf<String?>(null) }
    var cameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun acceptPhoto(kind:String, uri:android.net.Uri) {
        scope.launch {
            try { photos[kind] = readApplicationPhoto(context, uri) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { onError(e.message ?: "无法读取这张图片") }
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val kind = pendingKind; pendingKind = null
        if (uri != null && kind != null) acceptPhoto(kind, uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val kind = cameraKind; val uri = cameraUri; cameraKind = null; cameraUri = null
        if (ok && kind != null && uri != null) acceptPhoto(kind, uri)
    }
    fun capture(kind:String) {
        val dir = File(context.cacheDir,"chat-camera").apply { mkdirs() }
        val file = File.createTempFile("driver-application-",".jpg",dir)
        val uri = FileProvider.getUriForFile(context,context.packageName+".chatfiles",file)
        cameraKind = kind; cameraUri = uri
        runCatching { camera.launch(uri) }.onFailure { cameraKind = null; cameraUri = null; onError("当前设备没有可用相机") }
    }
    BackHandler(enabled=editing) {editing=false}
    val pending=user.driver_status=="pending"
    LaunchedEffect(pending) {if(pending)editing=false}
    Column(Modifier.fillMaxSize().background(Canvas).imePadding()) {
        PageBar(if(editing)"填写车主资料" else "成为顺风车车主",{if(editing)editing=false else back()})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(24.dp)) {
            if(!editing) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Canvas,BrandSoft,Canvas))).padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(if(pending)"你的车主申请已提交" else "回家的路，一起走",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Text(if(pending)"审核通过前，仍使用乘客身份" else "有车有空座，就带上顺路的乡亲",color=TextSecondary)
                    Box(Modifier.fillMaxWidth().height(132.dp),contentAlignment=Alignment.Center) {
                        Icon(Icons.Outlined.DirectionsCar,null,Modifier.size(124.dp),tint=Brand)
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        JoinBenefit("顺路同行",Icons.Outlined.Route)
                        JoinBenefit("自主安排",Icons.Outlined.Schedule)
                        JoinBenefit("熟人认识",Icons.Outlined.PeopleOutline)
                    }
                }
                Column(Modifier.padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
                    Text(if(pending)"申请进度" else "申请成为车主",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    AdmissionStep("01","填写备注并上传照片",if(pending)"已提交备注与 4 张证明材料" else "备注、身份证、驾驶证、行驶证和车辆照片",pending)
                    AdmissionStep("02","管理员核查","管理员核查申请资料后决定准入",false)
                    if(pending) {
                        HorizontalDivider(color=Border)
                        Text(savedNote.ifBlank { "已提交申请备注和证明材料" },style=MaterialTheme.typography.bodyLarge)
                        Text("申请资料由管理员核查，准入由管理员决定",color=TextSecondary)
                    }
                    if(user.driver_status=="rejected") Text("上次申请未通过，请核对资料后重新提交。",color=MaterialTheme.colorScheme.error)
                }
            } else {
                Column(Modifier.padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
                    Text("先认识你的爱车",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    Text("申请备注",style=MaterialTheme.typography.titleMedium)
                    Field("备注",note,{note=it.take(200)},lines=3)
                    Text("证明材料",style=MaterialTheme.typography.titleMedium)
                    Text("参照顺风车平台常见要求，请提交身份证、驾驶证、行驶证和车辆照片 4 张照片，单张不超过 1MB。",style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
                    applicationPhotoKinds.chunked(2).forEach { rowKinds ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            rowKinds.forEach { kind ->
                                ApplicationPhotoCard(kind,photos[kind],Modifier.weight(1f)) { chooseKind = kind }
                            }
                        }
                    }
                    Row(verticalAlignment=Alignment.Top) {
                        Checkbox(checked=acknowledged,onCheckedChange={acknowledged=it})
                        Text("我确认资料真实。审核通过后账号转为车主，提交前需先处理完活动乘客需求和乘车安排。",Modifier.padding(top=12.dp),style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Surface(color=CardSurface) {
            ActionButton(onClick={if(editing)submit(note.trim(),photos.toMap())else editing=true},
                enabled=!busy && !pending && (!editing || (note.trim().length>=2 && applicationPhotoKinds.all { photos[it] != null } && acknowledged)),
                modifier=Modifier.fillMaxWidth().padding(20.dp).heightIn(min=52.dp)) {
                Text(if(pending)"申请审核中" else if(editing)"提交车主申请" else if(user.driver_status=="rejected")"修改资料，重新申请" else "立即申请成为车主")
            }
        }
    }
    chooseKind?.let { kind ->
        ModalBottomSheet(onDismissRequest={chooseKind=null},dragHandle=null) {
            val label = applicationPhotoLabel(kind)
            TextButton(onClick={chooseKind=null;pendingKind=kind;gallery.launch("image/*")},Modifier.fillMaxWidth().height(64.dp)) {Text("从相册选择$label",style=MaterialTheme.typography.titleLarge)}
            HorizontalDivider(color=Border)
            TextButton(onClick={chooseKind=null;capture(kind)},Modifier.fillMaxWidth().height(64.dp)) {Text("拍摄$label",style=MaterialTheme.typography.titleLarge)}
            HorizontalDivider(Modifier.height(8.dp),color=ChatInputSurface)
            TextButton(onClick={chooseKind=null},Modifier.fillMaxWidth().height(64.dp)) {Text("取消",style=MaterialTheme.typography.titleLarge)}
        }
    }
}

@Composable private fun ApplicationPhotoCard(kind:String,bytes:ByteArray?,modifier:Modifier,onClick:()->Unit) {
    val label = applicationPhotoLabel(kind)
    Surface(onClick=onClick,shape=MaterialTheme.shapes.medium,color=CardSurface,modifier=modifier.testTag("photo-$kind")) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(label,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            val image = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it,0,it.size) } }
            if (image != null) {
                Image(image.asImageBitmap(),contentDescription="${label}照片",modifier=Modifier.fillMaxWidth().height(108.dp).clip(MaterialTheme.shapes.small),contentScale=ContentScale.Crop)
                Text("点击更换",color=Brand,style=MaterialTheme.typography.bodySmall)
            } else {
                Box(Modifier.fillMaxWidth().height(108.dp).background(BrandSoft,MaterialTheme.shapes.small),contentAlignment=Alignment.Center) {
                    Icon(Icons.Outlined.PhotoCamera,contentDescription="添加${label}照片",tint=Brand,modifier=Modifier.size(32.dp))
                }
                Text("添加照片",color=Brand,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private suspend fun readApplicationPhoto(context:android.content.Context,uri:android.net.Uri):ByteArray = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply {inJustDecodeBounds=true}
    resolver.openInputStream(uri)?.use {BitmapFactory.decodeStream(it,null,bounds)}
    require(bounds.outWidth>0 && bounds.outHeight>0) {"无法读取这张图片"}
    var sample=1
    while (maxOf(bounds.outWidth,bounds.outHeight)/sample>1600) sample*=2
    val bitmap = resolver.openInputStream(uri)?.use {BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply {inSampleSize=sample})} ?: error("无法读取图片")
    try {
        ByteArrayOutputStream().use {out->bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,75,out);out.toByteArray().also {check(it.size<=1000000) {"图片过大，请选择较小图片"}}}
    } finally {bitmap.recycle()}
}

@Composable private fun JoinBenefit(text:String,icon:androidx.compose.ui.graphics.vector.ImageVector) {
    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Icon(icon,null,tint=Brand);Text(text,style=MaterialTheme.typography.labelLarge)
    }
}
@Composable private fun AdmissionStep(number:String,title:String,detail:String,done:Boolean) {
    Row(horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.Top) {
        Surface(color=if(done)MintSoft else BrandSoft,shape=RoundedCornerShape(12.dp)) {
            Text(if(done)"✓"else number,Modifier.padding(12.dp),color=if(done)Success else Brand,fontWeight=FontWeight.Bold)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium);Text(detail,style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
        }
    }
}
