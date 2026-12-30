package cn.hometown.ride.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

// Region values may stop at province, city or district; no fabricated coordinates.
data class RegionCity(val name:String,val areas:List<String> = emptyList())
data class RegionProvince(val name:String,val cities:List<RegionCity> = emptyList())
private fun syntheticCity(name:String)=name in listOf("市辖区","县") || name.contains("直辖")
fun formatRegion(province:String,city:String,area:String):String =
    listOf(province,city.takeUnless {it==province || syntheticCity(it)}.orEmpty(),area).filter {it.isNotBlank()}.joinToString(" · ")
fun loadChinaRegions(context:Context):List<RegionProvince> = runCatching {
    val type=object:TypeToken<List<RegionProvince>>(){}.type
    context.assets.open("china_regions.json").bufferedReader(Charsets.UTF_8).use {Gson().fromJson<List<RegionProvince>>(it.readText(),type)}.orEmpty()
}.getOrDefault(emptyList())
private fun prefs(context:Context,userId:Int)=context.getSharedPreferences("ride_regions_$userId",Context.MODE_PRIVATE)
fun recentRegions(context:Context,userId:Int)=prefs(context,userId).getString("recent","").orEmpty().split('\n').filter {it.isNotBlank()}
fun frequentRegions(context:Context,userId:Int)=prefs(context,userId).getString("favorites","").orEmpty().split('\n').filter {it.isNotBlank()}.distinct()
fun rememberRegion(context:Context,userId:Int,region:String) {
    if(region.isBlank())return
    prefs(context,userId).edit().putString("recent",(listOf(region)+recentRegions(context,userId).filter {it!=region}).take(8).joinToString("\n")).apply()
}
fun saveFrequentRegion(context:Context,userId:Int,region:String) {
    prefs(context,userId).edit().putString("favorites",(frequentRegions(context,userId)+region).distinct().joinToString("\n")).apply()
}
fun deleteSavedRegion(context:Context,userId:Int,key:String,region:String) {
    require(key in listOf("recent","favorites"))
    val list=if(key=="recent")recentRegions(context,userId)else frequentRegions(context,userId)
    prefs(context,userId).edit().putString(key,list.filter {it!=region}.joinToString("\n")).apply()
}

data class RegionNode(val province:String="",val city:String="",val area:String="") {
    val key get()="$province|$city|$area"
    val label get()=formatRegion(province,city,area).ifBlank {"全国"}
    val name get()=area.ifBlank {city.ifBlank {province.ifBlank {"全国"}}}
    fun parent()=when {area.isNotEmpty()->RegionNode(province,if(syntheticCity(city) || city==province)""else city);city.isNotEmpty()->RegionNode(province);else->RegionNode()}
    fun within(scope:RegionNode)=scope.area.isEmpty() && (scope.province.isEmpty() || province==scope.province) && (scope.city.isEmpty() || city==scope.city) && key!=scope.key
}
fun regionIndex(provinces:List<RegionProvince>):List<RegionNode> = buildList {
    provinces.forEach {p->add(RegionNode(p.name));p.cities.forEach {c->
        if(!syntheticCity(c.name) && c.name!=p.name)add(RegionNode(p.name,c.name))
        c.areas.forEach {a->add(RegionNode(p.name,c.name,a))}
    }}
}
fun regionChoices(index:List<RegionNode>,scope:RegionNode,keyword:String):List<RegionNode> {
    val query=keyword.trim()
    return index.filter {node->node.within(scope) && if(query.isNotBlank())node.label.contains(query,ignoreCase=true)else node.parent().key==scope.key}
}

@Composable fun RegionPickerPage(title:String,state:RideState,onSelect:(String)->Unit,close:()->Unit) {
    val context=LocalContext.current;val userId=state.user?.id ?: 0
    val index=remember {regionIndex(loadChinaRegions(context))}
    var province by rememberSaveable {mutableStateOf("")};var city by rememberSaveable {mutableStateOf("")};var area by rememberSaveable {mutableStateOf("")}
    var keyword by rememberSaveable {mutableStateOf("")}
    var scopeMenu by remember {mutableStateOf(false)}
    var recent by remember {mutableStateOf(recentRegions(context,userId))}
    var favorites by remember {mutableStateOf(frequentRegions(context,userId))}
    var hint by remember {mutableStateOf("")}
    val scope=RegionNode(province,city,area)
    val choices=remember(index,scope,keyword) {regionChoices(index,scope,keyword)}
    fun navigate(node:RegionNode) {province=node.province;city=node.city;area=node.area;keyword=""}
    fun pick(value:String) {rememberRegion(context,userId,value);onSelect(value);close()}
    val up:()->Unit={if(scope.province.isEmpty())close() else navigate(scope.parent())}
    BackHandler(onBack=up)
    Surface(Modifier.fillMaxSize(),color=Canvas) {
        Column(Modifier.fillMaxSize().imePadding()) {
            PageBar(title,close)
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(RideSpace.page),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
                item {
                    Surface(color=CardSurface,shape=MaterialTheme.shapes.medium) {
                        Column(Modifier.padding(RideSpace.small),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                                Box(Modifier.weight(1f)) {
                                    Surface(shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Border)) {
                                        Row(Modifier.height(RideSpace.regionSearchHeight),verticalAlignment=Alignment.CenterVertically) {
                                            Text(scope.name,Modifier.weight(1f).padding(start=RideSpace.small),maxLines=2,overflow=TextOverflow.Ellipsis)
                                            Column {
                                                IconButton(onClick={navigate(scope.parent())},enabled=scope.province.isNotEmpty(),modifier=Modifier.size(RideSpace.control)) {Icon(Icons.Outlined.KeyboardArrowUp,"返回上一级区划")}
                                                IconButton(onClick={scopeMenu=true},modifier=Modifier.size(RideSpace.control)) {Icon(Icons.Outlined.KeyboardArrowDown,"选择上级区划")}
                                            }
                                        }
                                    }
                                    DropdownMenu(scopeMenu,{scopeMenu=false}) {
                                        val levels=buildList {add(RegionNode());if(province.isNotEmpty())add(RegionNode(province));if(city.isNotEmpty() && city!=province && !syntheticCity(city))add(RegionNode(province,city));if(area.isNotEmpty())add(scope)}
                                        levels.distinctBy {it.key}.forEach {node->DropdownMenuItem(text={Text(node.label)},onClick={navigate(node);scopeMenu=false})}
                                    }
                                }
                                OutlinedTextField(keyword,{keyword=it},singleLine=true,label={Text("搜索区域",maxLines=1)},modifier=Modifier.weight(1.15f).height(RideSpace.regionSearchHeight),shape=MaterialTheme.shapes.small)
                                TextButton(onClick={pick(scope.label)},enabled=scope.province.isNotEmpty(),contentPadding=PaddingValues(horizontal=4.dp)) {Text("确定")}
                            }
                            Text(scope.label,color=Brand,fontWeight=FontWeight.SemiBold)
                            HorizontalDivider(color=Border)
                            LazyColumn(Modifier.fillMaxWidth().height(RideSpace.regionListHeight)) {
                                if(choices.isEmpty())item {Text(if(area.isNotEmpty())"已选中，可点击确定"else"没有找到匹配区域",Modifier.padding(RideSpace.card),color=TextSecondary)}
                                items(choices,key={it.key}) {node->
                                    Surface(onClick={navigate(node)},color=CardSurface,modifier=Modifier.fillMaxWidth()) {
                                        Row(Modifier.heightIn(min=RideSpace.control).padding(horizontal=RideSpace.small,vertical=RideSpace.small),verticalAlignment=Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {Text(node.name);if(keyword.isNotBlank())Text(node.label,color=TextSecondary,style=MaterialTheme.typography.bodySmall)}
                                            Icon(Icons.Outlined.ChevronRight,null,tint=TextSecondary)
                                        }
                                    }
                                    HorizontalDivider(color=Border)
                                }
                            }
                        }
                    }
                }
                item {SavedRegionSection("最近使用",recent,true,{pick(it)},{r->saveFrequentRegion(context,userId,r);favorites=frequentRegions(context,userId);hint="已设为常用区域"}) {r->deleteSavedRegion(context,userId,"recent",r);recent=recentRegions(context,userId)}}
                item {SavedRegionSection("常用区域",favorites,false,{pick(it)},{}) {r->deleteSavedRegion(context,userId,"favorites",r);favorites=frequentRegions(context,userId)}}
                if(hint.isNotBlank())item {Text(hint,color=Success)}
            }
        }
    }
}

@Composable private fun SavedRegionSection(title:String,regions:List<String>,recent:Boolean,pick:(String)->Unit,longPress:(String)->Unit,delete:(String)->Unit) {
    var expanded by rememberSaveable {mutableStateOf(true)}
    var deleting by rememberSaveable {mutableStateOf(false)}
    Column(verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={expanded=!expanded},modifier=Modifier.weight(1f),contentPadding=PaddingValues(0.dp)) {
                Text(title,Modifier.weight(1f),color=TextPrimary,style=MaterialTheme.typography.titleMedium)
                Icon(if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,if(expanded)"收起$title"else"展开$title")
            }
            IconButton(onClick={deleting=!deleting;expanded=true},enabled=regions.isNotEmpty()) {Icon(Icons.Outlined.DeleteOutline,"管理$title",tint=if(deleting)Danger else TextSecondary)}
        }
        if(recent)Text("长按可设为常用区域",color=TextSecondary,style=MaterialTheme.typography.bodySmall)
        if(expanded) {
            if(regions.isEmpty())Text("暂无$title",color=TextSecondary,style=MaterialTheme.typography.bodySmall)
            regions.forEach {r->Box(Modifier.fillMaxWidth()) {
                Surface(color=BrandSoft,shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth().combinedClickable(onClick={if(!deleting)pick(r)},onLongClick={if(recent && !deleting)longPress(r)})) {
                    Text(r,Modifier.heightIn(min=RideSpace.control).padding(start=RideSpace.card,end=if(deleting)RideSpace.control else RideSpace.card,top=RideSpace.small,bottom=RideSpace.small))
                }
                if(deleting)IconButton(onClick={delete(r)},modifier=Modifier.align(Alignment.TopEnd)) {Icon(Icons.Outlined.Close,"删除$title：$r",tint=Danger)}
            }}
        }
    }
}
