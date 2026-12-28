package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable fun LocationPickerPage(state: RideState, vm: RideViewModel, initial: String = "", title: String = "选择地点",
    near: Place? = savedPlace(initial), allowMap: Boolean = true, selected: (Place) -> Unit, manual: (String) -> Unit, close: () -> Unit) {
    var keyword by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf(near?.city.orEmpty().ifBlank {vm.lastPlaceCity}) }
    var cityOpen by remember { mutableStateOf(false) }
    var manualOpen by remember { mutableStateOf(false) }
    var mapOpen by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var recent by remember { mutableStateOf(emptyList<Place>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    fun choose(place: Place) { keyboard?.hide(); vm.rememberPlace(place); selected(place) }
    LaunchedEffect(Unit) { recent=vm.recentPlaces(); focus.requestFocus() }
    LaunchedEffect(keyword, city, revision) {
        results=emptyList(); error=""; loading=keyword.isNotBlank()
        if(keyword.isNotBlank()) {
            delay(350)
            try { results=vm.findPlaces(keyword,city,near) }
            catch(e:CancellationException) { throw e }
            catch(_:Exception) { error="地点搜索暂不可用，请重试" }
            finally { loading=false }
        }
    }
    BackHandler(onBack=close)
    Surface(Modifier.fillMaxSize(), color=CardSurface) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(top=8.dp,end=16.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回") }
                Surface(Modifier.weight(1f),shape=RoundedCornerShape(18.dp),color=Canvas) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={cityOpen=true},contentPadding=PaddingValues(horizontal=12.dp)) {
                            Text(city.ifBlank { "全国" },modifier=Modifier.widthIn(max=76.dp),maxLines=1,overflow=TextOverflow.Ellipsis); Icon(Icons.Outlined.ArrowDropDown,null,Modifier.size(18.dp))
                        }
                        BasicTextField(keyword,{keyword=it.take(100)},Modifier.weight(1f).padding(vertical=16.dp,horizontal=10.dp).focusRequester(focus),
                            textStyle=MaterialTheme.typography.bodyLarge.copy(color=TextPrimary),singleLine=true,
                            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={revision++;keyboard?.hide()}),
                            decorationBox={inner -> Box {if(keyword.isBlank())Text(if(title.contains("上车"))"从哪里上车？"else"你要去哪里？",color=TextSecondary,maxLines=1,overflow=TextOverflow.Ellipsis);inner()}})
                        if(keyword.isNotEmpty())IconButton(onClick={keyword=""}) {Icon(Icons.Outlined.Close,"清空搜索")}
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={keyboard?.hide();manualOpen=true},modifier=Modifier.weight(1f)) {Text("找不到地点？手动填写",style=MaterialTheme.typography.bodyMedium)}
                if(allowMap)TextButton(onClick={keyboard?.hide();mapOpen=true}) {Icon(Icons.Outlined.Map,null,Modifier.size(20.dp));Spacer(Modifier.width(6.dp));Text("地图选点",style=MaterialTheme.typography.bodyMedium)}
            }
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=20.dp,vertical=8.dp)) {
                if(keyword.isBlank()) {
                    if(initial.isNotBlank()) {
                        item {Text("已选地点",color=TextSecondary,style=MaterialTheme.typography.labelLarge,modifier=Modifier.padding(vertical=10.dp))}
                        item {PlaceResultRow(savedPlace(initial) ?: Place(savedPlaceTitle(initial),savedPlaceAddress(initial),0.0,0.0), onClick={
                            savedPlace(initial)?.let(::choose) ?: manual(initial)
                        })}
                    }
                    if(recent.isNotEmpty()) item {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("最近选择",Modifier.weight(1f),color=TextSecondary,style=MaterialTheme.typography.labelLarge)
                            TextButton(onClick={scope.launch {vm.clearRecentPlaces();recent=emptyList()}}) {Text("清空")}
                        }
                    }
                    items(recent) { p -> PlaceResultRow(p,onClick={choose(p)}) }
                    if(recent.isEmpty() && initial.isBlank()) item {
                        Column(Modifier.fillMaxWidth().padding(vertical=32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Outlined.Search,null,Modifier.size(36.dp),tint=TextSecondary)
                            Text("搜索地点名称或详细地址",color=TextSecondary)
                        }
                    }
                } else {
                    if(error.isNotBlank()) item {
                        Column(Modifier.padding(vertical=24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text(error,color=TextSecondary)
                            TextButton(onClick={revision++}) {Text("重试")}
                        }
                    }
                    items(results) { p ->
                        PlaceResultRow(p,onClick={choose(p)})
                        if(!p.children.isNullOrEmpty()) FlowRow(Modifier.padding(start=32.dp,bottom=14.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            p.children.orEmpty().forEach {child ->
                                Surface(onClick={choose(child)},shape=RoundedCornerShape(12.dp),color=Canvas) {
                                    Text(child.title,Modifier.padding(horizontal=12.dp,vertical=12.dp),style=MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if(!loading && error.isBlank() && results.isEmpty())item {
                        Text("没有找到相关地点，试试切换城市、缩短关键词或地图选点",Modifier.padding(vertical=24.dp),color=TextSecondary)
                    }
                }
            }
        }
    }
    if(cityOpen) {
        var input by remember {mutableStateOf(city)}
        ModalBottomSheet(onDismissRequest={cityOpen=false},containerColor=CardSurface) {
            Column(Modifier.fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                Text("搜索城市",style=MaterialTheme.typography.titleLarge)
                Field("城市名称",input,{input=it.take(30)})
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf("全国","广州","河源","深圳","佛山","东莞","惠州").forEach {name ->
                        FilterChip(selected=city==name || (city.isBlank() && name=="全国"),onClick={city=if(name=="全国")"" else name;cityOpen=false},label={Text(name)})
                    }
                }
                ActionButton(onClick={city=input.trim();cityOpen=false},modifier=Modifier.fillMaxWidth()) {Text("确定城市")}
            }
        }
    }
    if(manualOpen) {
        var name by rememberSaveable {mutableStateOf(keyword.ifBlank {savedPlaceTitle(initial)})}
        var address by rememberSaveable {mutableStateOf(savedPlaceAddress(initial))}
        AlertDialog(onDismissRequest={manualOpen=false},title={Text("填写地点")},text={Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Field("地点名称或地址",name,{name=it.take(120)})
            Field("详细地址（选填）",address,{address=it.take(140)})
        }},confirmButton={TextButton(onClick={manual(name.trim()+if(address.isBlank())"" else "\n${address.trim()}")},enabled=name.isNotBlank()) {Text("使用此地点")}},dismissButton={TextButton(onClick={manualOpen=false}) {Text("取消")}})
    }
    if(mapOpen)MapPicker(state,vm,initial,{manual(it)}) {mapOpen=false}
}

@Composable internal fun PlaceResultRow(place: Place, selected: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=16.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Icon(if(selected)Icons.Outlined.CheckCircle else Icons.Outlined.LocationOn,null,Modifier.padding(top=3.dp).size(20.dp),tint=if(selected)Brand else TextSecondary)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(place.title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Medium,color=if(selected)Brand else TextPrimary)
            if(place.address.isNotBlank())Text(place.address,style=MaterialTheme.typography.bodySmall,color=TextSecondary)
        }
        place.distanceMeters?.let { distance -> Text(if(distance<1000)"${distance.toInt()}m" else "%.1fkm".format(distance/1000),color=TextSecondary,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=4.dp)) }
    }
}
