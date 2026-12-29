package cn.hometown.ride.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.hometown.ride.data.*

data class DemandPair(val outbound:Demand,val returning:Demand?=null) {
    val legs get()=listOfNotNull(outbound,returning)
    val active get()=legs.filter {it.status in listOf("open","matched")}
    val section get()=when {
        active.isEmpty()->3
        active.any {!it.date_flexible && it.date<rideToday().toString()}->0
        active.all {it.date_flexible}->2
        else->1
    }
    val nextDate get()=(active.ifEmpty {legs}).minOf {it.date}
}
fun pairDemands(demands:List<Demand>):List<DemandPair> {
    val ids=demands.map {it.id}.toSet()
    return demands.filter {it.return_of_id==null || it.return_of_id !in ids}.map {root ->
        DemandPair(root,demands.firstOrNull {it.return_of_id==root.id})
    }.sortedWith(compareBy<DemandPair> {it.section}.thenComparator {a,b -> if(a.section==3)b.nextDate.compareTo(a.nextDate) else a.nextDate.compareTo(b.nextDate)}.thenBy {it.outbound.id})
}

data class DemandSeries(val key:String,val pairs:List<DemandPair>,val references:Set<Int>) {
    val activePairs get()=pairs.filter {it.section!=3}
}

/** Only explicit batch/source/return links form a series; matching routes never do. */
fun groupDemandSeries(demands:List<Demand>):List<DemandSeries> {
    val parent=mutableMapOf<Int,Int>()
    fun root(id:Int):Int {
        val next=parent.getOrPut(id){id}
        if(next!=id)parent[id]=root(next)
        return parent.getValue(id)
    }
    fun join(a:Int,b:Int) {val x=root(a);val y=root(b);if(x!=y)parent[maxOf(x,y)]=minOf(x,y)}
    demands.forEach {d ->root(d.id);d.return_of_id?.let {join(d.id,it)};d.source_occurrence_id?.let {join(d.id,it)}}
    demands.filter {it.group_id>0}.groupBy {it.group_id}.values.forEach {batch ->batch.drop(1).forEach {join(batch.first().id,it.id)}}
    return pairDemands(demands).groupBy {root(it.outbound.id)}.values.map {pairs ->
        val legs=pairs.flatMap {it.legs}
        val sources=legs.filter {it.return_of_id==null}.mapNotNull {it.source_occurrence_id}
        val key=if(sources.isNotEmpty())"s${sources.min()}"else"g${legs.minOf {it.group_id}}"
        DemandSeries(key,pairs,legs.flatMap {listOfNotNull(it.id,it.source_occurrence_id,it.return_of_id)}.toSet())
    }
}

@Composable fun DemandSeriesPage(seriesKey:String,state:RideState,vm:RideViewModel,back:()->Unit,open:(String)->Unit) {
    Column(Modifier.fillMaxSize()) {
        PageBar("多趟行程",back)
        MyDemandList(state,vm,open,Modifier.weight(1f),seriesKey)
    }
}

private data class DemandRemoval(val pair:DemandPair,val id:Int,val confirmed:Boolean=false,val hiding:Boolean=false)

@Composable fun MyDemandList(state:RideState,vm:RideViewModel,open:(String)->Unit,modifier:Modifier=Modifier,seriesKey:String?=null) {
    var deleting by remember {mutableStateOf<Demand?>(null)}
    var removal by remember {mutableStateOf<DemandRemoval?>(null)}
    // Retain the original card while the successful refresh removes it from server data.
    // Release this snapshot only after the exit animation; failed requests never highlight.
    val displayDemands=remember(state.myDemands,removal?.pair) {
        val ids=state.myDemands.map {it.id}.toSet()
        state.myDemands+removal?.pair?.legs.orEmpty().filter {it.id !in ids}
    }
    val allSeries=remember(displayDemands) {groupDemandSeries(displayDemands)}
    val directSeries=allSeries.firstOrNull {it.key==seriesKey}
    var scopeReferences by rememberSaveable(seriesKey) {mutableStateOf(directSeries?.references?.toList().orEmpty())}
    LaunchedEffect(seriesKey,directSeries?.references) {
        if(seriesKey!=null && directSeries!=null)scopeReferences=(scopeReferences+directSeries.references).distinct()
    }
    val shownSeries=if(seriesKey==null)allSeries.filter {it.activePairs.isNotEmpty()}
        else allSeries.filter {it.key==seriesKey || it.references.any {id ->id in scopeReferences}}
    val pairs=shownSeries.flatMap {it.activePairs}.distinctBy {it.outbound.id}
    LaunchedEffect(removal?.id,removal?.confirmed) {
        val current=removal ?: return@LaunchedEffect
        if(current.confirmed) {
            delay(RideMotion.deleteHighlight.toLong())
            removal=current.copy(hiding=true)
            delay(RideMotion.deleteCollapse.toLong()+32)
            removal=null
        }
    }
    LaunchedEffect(state.busy,removal?.id) {
        if(!state.busy && removal?.confirmed==false)removal=null
    }
    @Composable fun renderPair(pair:DemandPair,rowModifier:Modifier=Modifier,embedded:Boolean=false,seriesOpen:(()->Unit)?=null) {
        val current=removal?.takeIf {it.pair.outbound.id==pair.outbound.id}
        AnimatedDemandPair(pair,state.copy(busy=state.busy || removal!=null),open,
            markedId=current?.takeIf {it.confirmed}?.id,hiding=current?.hiding==true,
            modifier=rowModifier,embedded=embedded,onSeries=seriesOpen) {deleting=it}
    }
    LazyColumn(modifier.fillMaxWidth(),contentPadding=PaddingValues(bottom=24.dp)) {
        if(pairs.isEmpty())item {EmptyState(if(seriesKey==null)"还没有活动需求，去找车页面填写"else"这组出行暂无活动需求")}
        if(seriesKey==null) items(shownSeries,key={it.key}) {series ->
            renderPair(series.activePairs.first(),Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=tween(RideMotion.deleteCollapse)),
                seriesOpen=if(series.activePairs.size>1){{open("demand-series/${series.key}")}}else null)
        } else if(pairs.isNotEmpty()) item(key="series-card") {
            Surface(color=DemandGroupSurface,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth().padding(RideSpace.page).testTag("demand-series-card")) {
                Column(Modifier.padding(RideSpace.small),verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    DemandRouteHeader(pairs.first().outbound,state.copy(busy=state.busy || removal!=null),open,Modifier.padding(start=RideSpace.gap,end=RideSpace.gap,top=RideSpace.gap))
                    pairs.forEach {pair ->key(pair.outbound.id) {renderPair(pair,embedded=true)}}
                }
            }
        }
    }
    deleting?.let {d ->
        val pair=pairs.firstOrNull {d.id in it.legs.map {leg ->leg.id}}
        val both=d.return_of_id==null && pair?.returning!=null
        ConfirmDialog(if(both)"删除去程和回程"else"删除这趟需求",
            "${d.date} · ${placeTitle(d.pickup).ifBlank {d.origin}} → ${placeTitle(d.dropoff).ifBlank {d.destination}}。"+
                (if(both)"删除去程会连同对应的回程一起删除。"else if(d.return_of_id!=null)"只删除回程，去程保留。"else "删除这趟去程。")+
                "相关待确认或已约好订单会取消，释放座位并通知车主；已完成订单与历史保留。",{deleting=null}) {
            if(pair!=null && !state.busy && removal==null) {
                removal=DemandRemoval(pair,d.id)
                deleting=null
                vm.post("demands/${d.id}/remove",success=if(both)"去程和回程已删除"else"这趟需求已删除") {
                    removal=removal?.copy(confirmed=true)
                }
            }
        }
    }
}

@Composable internal fun AnimatedDemandPair(pair:DemandPair,state:RideState,open:(String)->Unit,
    markedId:Int?=null,hiding:Boolean=false,modifier:Modifier=Modifier,embedded:Boolean=false,onSeries:(()->Unit)?=null,cancel:(Demand)->Unit={}) {
    AnimatedVisibility(visible=!(hiding && markedId==pair.outbound.id),modifier=modifier,
        exit=fadeOut(tween(RideMotion.deleteCollapse))+shrinkVertically(tween(RideMotion.deleteCollapse),shrinkTowards=Alignment.Top)) {
        DemandPairRow(pair,state,open,markedId,hiding,embedded,onSeries,cancel)
    }
}

private fun Modifier.deletionTone(marked:Boolean):Modifier = if(!marked)this else drawWithCache {
    val paint=Paint().apply {colorFilter=ColorFilter.colorMatrix(ColorMatrix().apply {setToSaturation(0f)})}
    onDrawWithContent {
        drawContext.canvas.saveLayer(Rect(Offset.Zero,size),paint)
        drawContent()
        drawContext.canvas.restore()
    }
}

@Composable private fun DemandPairRow(pair:DemandPair,state:RideState,open:(String)->Unit,markedId:Int?,hiding:Boolean,embedded:Boolean,onSeries:(()->Unit)?,cancel:(Demand)->Unit) {
    var menu by rememberSaveable(pair.outbound.id) {mutableStateOf(false)}
    val root=pair.outbound
    val wholeMarked=markedId==root.id
    Surface(color=if(wholeMarked)DeletionSurface else if(embedded)androidx.compose.ui.graphics.Color.Transparent else DemandGroupSurface,shape=MaterialTheme.shapes.medium,
        border=if(wholeMarked)BorderStroke(RideSpace.deletionBorder,DeletionOutline)else null,
        modifier=Modifier.fillMaxWidth().padding(horizontal=if(embedded)0.dp else RideSpace.page,vertical=if(embedded)0.dp else RideSpace.small).testTag("demand-group-${root.id}").deletionTone(wholeMarked)) {
        Column(Modifier.padding(RideSpace.gap),verticalArrangement=Arrangement.spacedBy(RideSpace.gap)) {
            if(!embedded)DemandRouteHeader(root,state,open,onSeries=onSeries)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked=maxWidth<310.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f
                val pairedLegWidth=(maxWidth-RideSpace.small)/2
                @Composable fun leg(index:Int,d:Demand,modifier:Modifier) {
                    val marked=wholeMarked || markedId==d.id
                    Surface(color=if(marked)DeletionSurface else if(index==0)OutboundSurface else ReturnSurface,shape=MaterialTheme.shapes.small,
                        border=BorderStroke(if(marked)RideSpace.deletionBorder else 1.dp,if(marked)DeletionOutline else DemandOutline),
                        modifier=modifier.testTag(if(marked)"deleting-demand-${d.id}"else"demand-surface-${d.id}").deletionTone(marked)) {
                        Row(Modifier.height(IntrinsicSize.Min)) {
                            DemandLeg(d,if(index==0)"去程"else"回程",state,open,Modifier.weight(1f))
                            VerticalDivider(Modifier.fillMaxHeight(),color=DemandOutline)
                            Column(Modifier.width(RideSpace.control).fillMaxHeight()) {
                                if(index==0) {
                                    IconButton(onClick={menu=!menu},enabled=state.demandPairs && !state.busy,modifier=Modifier.weight(1f).fillMaxWidth().testTag("demand-add-${d.id}")) {Icon(Icons.Outlined.Add,"添加出行",tint=Brand)}
                                    HorizontalDivider(color=DemandOutline)
                                }
                                IconButton(onClick={cancel(d)},enabled=!state.busy && state.demandPairs,modifier=Modifier.weight(1f).fillMaxWidth().testTag("demand-remove-${d.id}")) {Icon(Icons.Outlined.Remove,"删除${if(index==0)"去程"else"回程"}",tint=Danger)}
                            }
                        }
                    }
                }
                val hideReturn=hiding && markedId==pair.returning?.id
                if(stacked) Column(verticalArrangement=Arrangement.spacedBy(RideSpace.small)) {
                    leg(0,root,Modifier.fillMaxWidth())
                    pair.returning?.let {back ->
                        AnimatedVisibility(visible=!hideReturn,exit=fadeOut(tween(RideMotion.deleteCollapse))+shrinkVertically(tween(RideMotion.deleteCollapse))) {
                            leg(1,back,Modifier.fillMaxWidth())
                        }
                    }
                } else Row {
                    leg(0,root,Modifier.weight(1f))
                    pair.returning?.let {back ->
                        AnimatedVisibility(visible=!hideReturn,exit=fadeOut(tween(RideMotion.deleteCollapse))+shrinkHorizontally(tween(RideMotion.deleteCollapse),shrinkTowards=Alignment.End)) {
                            Row {
                                Spacer(Modifier.width(RideSpace.small))
                                leg(1,back,Modifier.width(pairedLegWidth))
                            }
                        }
                    }
                }
            }
            if(menu && !state.busy) Surface(color=CardSurface,shape=MaterialTheme.shapes.small) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    TextButton(onClick={menu=false;open("reuse-demand/${root.id}/false")}) {Text("再来一趟")}
                    TextButton(onClick={menu=false;open("reuse-demand/${root.id}/true")},enabled=pair.returning==null) {Text(if(pair.returning==null)"添加回程"else"已有回程")}

                }
            }
        }
    }
}

@Composable private fun DemandLeg(d:Demand,label:String,state:RideState,open:(String)->Unit,modifier:Modifier) {
    val editable=d.status=="open" && state.agreements.none {it.occurrence_id==d.id && it.status in listOf("pending","confirmed")}
    Surface(onClick={open(if(editable)"edit-demand/${d.id}"else "demand/${d.id}")},enabled=!state.busy,color=androidx.compose.ui.graphics.Color.Transparent,shape=RectangleShape,modifier=modifier.testTag("demand-leg-${d.id}")) {
        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Text(label,style=MaterialTheme.typography.labelMedium,color=Brand)
                StatusTag(d.status)
            }
            Text(d.date,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold)
            Text(if(d.date_flexible)"至 ${d.date_end} · 日期待定"else d.time_window,style=MaterialTheme.typography.bodySmall)
            Text("${d.people}人 · ${rideModeLabel(d.ride_mode)}",style=MaterialTheme.typography.bodySmall,color=TextSecondary)
            if(d.status=="open")TextButton(onClick={open("matches/${d.id}")},enabled=!state.busy,contentPadding=PaddingValues(0.dp)) {Text("邀请车主")}
        }
    }
}


@Composable private fun DemandRouteHeader(root:Demand,state:RideState,open:(String)->Unit,modifier:Modifier=Modifier,onSeries:(()->Unit)?=null) {
    Row(modifier,verticalAlignment=Alignment.Top) {
        Column(Modifier.weight(1f).testTag("demand-route-${root.id}").clickable(enabled=!state.busy) {open("edit-demand-route/${root.id}")},verticalArrangement=Arrangement.spacedBy(4.dp)) {
            DemandEndpoint("起点",placeTitle(root.pickup).ifBlank {root.origin},Success)
            DemandEndpoint("终点",placeTitle(root.dropoff).ifBlank {root.destination},Brand)
        }
        if(onSeries!=null)TextButton(onClick=onSeries,enabled=!state.busy,contentPadding=PaddingValues(horizontal=4.dp)) {Text("【查看多趟】",style=MaterialTheme.typography.labelLarge)}
    }
}

@Composable private fun DemandEndpoint(label:String,place:String,color:androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(RideSpace.small)) {
        Text(label,style=MaterialTheme.typography.bodySmall)
        Box(Modifier.size(8.dp).background(color,CircleShape))
        Text(place,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f))
    }
}
