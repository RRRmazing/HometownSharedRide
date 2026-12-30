package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
    var favoritesOpen by rememberSaveable { mutableStateOf(false) }
    var favoriteTarget by remember { mutableStateOf<Place?>(null) }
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
    if(favoritesOpen) {
        FavoritePlacesPage(vm, ::choose) { favoritesOpen=false }
        return
    }
    BackHandler(onBack=close)
    Surface(Modifier.fillMaxSize(), color=Canvas) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(top=8.dp,end=16.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回") }
                Surface(Modifier.weight(1f),shape=RoundedCornerShape(18.dp),color=CardSurface) {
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
            Surface(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),shape=MaterialTheme.shapes.medium,color=CardSurface) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={keyboard?.hide();favoritesOpen=true},modifier=Modifier.weight(1f).heightIn(min=56.dp)) {
                        Icon(Icons.Outlined.BookmarkBorder,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text("常用地址")
                    }
                    if(allowMap) {
                        VerticalDivider(Modifier.height(24.dp))
                        TextButton(onClick={keyboard?.hide();mapOpen=true},modifier=Modifier.weight(1f).heightIn(min=56.dp)) {
                            Icon(Icons.Outlined.Map,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text("地图选点")
                        }
                    }
                }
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
                    items(recent) { p -> PlaceResultRow(p,onLongClick={keyboard?.hide();favoriteTarget=p},onClick={choose(p)}) }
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
    favoriteTarget?.let { place ->
        var remark by remember(place) { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }
        var saveError by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest={if(!saving)favoriteTarget=null},title={Text("设为常用地址")},text={
            Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
                PassengerNote(remark,maxLength=18,placeholder="填写备注") {remark=it}
                Text(place.title,style=MaterialTheme.typography.titleMedium)
                if(place.address.isNotBlank())Text(place.address,color=TextSecondary,style=MaterialTheme.typography.bodyMedium)
                if(saveError.isNotBlank())Text(saveError,color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={ActionButton(enabled=remark.isNotBlank() && !saving,onClick={
            saving=true
            scope.launch {
                try {vm.saveFavoritePlace(place,remark);favoriteTarget=null}
                catch(e:CancellationException) {throw e}
                catch(_:Exception) {saveError="保存失败，请重试"}
                finally {saving=false}
            }
        }) {Text("确认")}},dismissButton={TextButton(enabled=!saving,onClick={favoriteTarget=null}) {Text("取消")}})
    }
    if(mapOpen)MapPicker(state,vm,initial,{manual(it)}) {mapOpen=false}
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun PlaceResultRow(place: Place, selected: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick=onClick,onLongClick=onLongClick,onLongClickLabel=if(onLongClick!=null)"设为常用地址" else null).padding(vertical=16.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Icon(if(selected)Icons.Outlined.CheckCircle else Icons.Outlined.LocationOn,null,Modifier.padding(top=3.dp).size(20.dp),tint=if(selected)Brand else TextSecondary)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(place.title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Medium,color=if(selected)Brand else TextPrimary)
            if(place.address.isNotBlank())Text(place.address,style=MaterialTheme.typography.bodySmall,color=TextSecondary)
        }
        place.distanceMeters?.let { distance -> Text(if(distance<1000)"${distance.toInt()}m" else "%.1fkm".format(distance/1000),color=TextSecondary,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=4.dp)) }
    }
}

@Composable internal fun FavoritePlacesPage(vm: RideViewModel, select: (Place) -> Unit, close: () -> Unit) {
    var favorites by remember { mutableStateOf(emptyList<FavoritePlace>()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf<FavoritePlace?>(null) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try { favorites=vm.favoritePlaces() }
        catch(e:CancellationException) {throw e}
        catch(_:Exception) {error="常用地址读取失败，请返回重试"}
        finally {loading=false}
    }
    BackHandler(onBack=close)
    Surface(Modifier.fillMaxSize(),color=Canvas) {
        Column(Modifier.fillMaxSize()) {
            PageBar("常用地址",close)
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error.isNotBlank())Text(error,Modifier.padding(20.dp),color=MaterialTheme.colorScheme.error)
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(20.dp)) {
                if(!loading && favorites.isEmpty() && error.isBlank())item {
                    Text("暂无常用地址，长按最近选择中的地点即可添加",Modifier.padding(vertical=24.dp),color=TextSecondary)
                }
                items(favorites) { favorite ->
                    Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        val isChecked=checked==favorite
                        Surface(modifier=Modifier.weight(1f).selectable(selected=isChecked,role=androidx.compose.ui.semantics.Role.Checkbox,onClick={checked=if(isChecked)null else favorite}),
                            shape=MaterialTheme.shapes.small,color=CardSurface,
                            border=androidx.compose.foundation.BorderStroke(1.dp,if(isChecked)Brand else Border)) {
                            Row(Modifier.padding(end=12.dp,top=12.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Checkbox(checked=isChecked,onCheckedChange={checked=if(it)favorite else null},modifier=Modifier.semantics {contentDescription="勾选${favorite.remark}"})
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(favorite.remark,style=MaterialTheme.typography.titleMedium)
                                    Text(favorite.place.title,style=MaterialTheme.typography.bodyLarge)
                                    if(favorite.place.address.isNotBlank())Text(favorite.place.address,color=TextSecondary,style=MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        IconButton(enabled=!deleting,onClick={
                            deleting=true
                            scope.launch {
                                try {vm.deleteFavoritePlace(favorite.place);favorites=vm.favoritePlaces();if(checked==favorite)checked=null;error=""}
                                catch(e:CancellationException) {throw e}
                                catch(_:Exception) {error="删除失败，请重试"}
                                finally {deleting=false}
                            }
                        }) {Icon(Icons.Outlined.Delete,"删除${favorite.remark}",tint=Danger)}
                    }
                }
            }
            ActionButton(onClick={checked?.let {select(it.place)}},enabled=checked!=null && !deleting,
                modifier=Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) {Text("使用此地址")}
        }
    }
}
