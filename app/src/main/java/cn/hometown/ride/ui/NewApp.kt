package cn.hometown.ride.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import cn.hometown.ride.data.*
import cn.hometown.ride.BuildConfig

@Composable fun HometownApp(vm: RideViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    RideTheme {
        val messages = remember { SnackbarHostState() }
        LaunchedEffect(state.message) { state.message?.let { val undoNotice = state.undoNoticeId; val undoConversation = state.undoConversationId
                val result = messages.showSnackbar(it, actionLabel = if (undoNotice != null || undoConversation != null) "撤销" else null)
                vm.clearMessage()
                if (result == SnackbarResult.ActionPerformed) { if (undoNotice != null) vm.restoreNotice(undoNotice) else if (undoConversation != null) vm.restoreConversation(undoConversation) } } }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (state.user != null) vm.refresh() }
        if (state.user == null) {
            DisposableEffect(vm) {
                if (BuildConfig.DEBUG) {
                    DebugServerBridge.change = vm::configureServer
                    DebugServerBridge.current = { vm.state.value.server }
                }
                onDispose {
                    if (BuildConfig.DEBUG) {
                        DebugServerBridge.change = null
                        DebugServerBridge.current = null
                    }
                }
            }
            Scaffold(snackbarHost = { SnackbarHost(messages) }, containerColor = Canvas) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    if (state.initialized) LoginScreen(state, vm) else CircularProgressIndicator(Modifier.align(Alignment.Center))
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(state.connectionStatus.isNotBlank())Text(state.connectionStatus,Modifier.align(Alignment.BottomCenter).background(CardSurface).padding(16.dp),color=Brand)
                }
            }
        } else key(state.user?.id, state.user?.role, state.user?.driver_status) { RideNavigation(state, vm, messages) }
    }
}

@Composable private fun RideNavigation(state: RideState, vm: RideViewModel, messages: SnackbarHostState) {
    val user = state.user ?: return
    val nav = rememberNavController()
    val homeMap=remember {HomeMapHolder()}
    DisposableEffect(homeMap) {onDispose {homeMap.destroy()}}
    val entry by nav.currentBackStackEntryAsState()
    val active = entry?.destination?.route ?: if (user.isAdmin) "me" else "home"
    val foreground=conversationForeground()
    LaunchedEffect(active,user.id,foreground) {
        if(!user.isAdmin && foreground && active in listOf("home","plans","interest/{id}","offer/{id}","ride/{id}","trip-order/{id}"))while(true) {
            vm.refreshBusinessSnapshot()
            kotlinx.coroutines.delay(10000)
        }
    }
    var composerTaskOpen by remember {mutableStateOf(false)}
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(rideToday().plusDays(1).toString()) }
    var people by rememberSaveable { mutableIntStateOf(1) }
    val roots = if (user.isAdmin) listOf("dialogs", "me") else listOf("home", "plans", "dialogs", "me")
    val labels = if (user.isAdmin) listOf("申请", "管理") else listOf(if (user.isDriver) "找乘客" else "找车", "行程", "对话", "我的")
    val icons = if (user.isAdmin) listOf(Icons.AutoMirrored.Outlined.Assignment, Icons.Outlined.ManageAccounts)
                else listOf(Icons.Outlined.Route, Icons.Outlined.CalendarMonth, Icons.Outlined.ChatBubbleOutline, Icons.Outlined.PersonOutline)
    val visited = remember { mutableStateListOf<String>() }
    LaunchedEffect(active) { if(active in roots && active !in visited)visited.add(active) }
    val back: () -> Unit = { nav.popBackStack(); Unit }
    val open: (String) -> Unit = { route -> nav.navigate(route) { if(route=="my-demands") {popUpTo(nav.graph.startDestinationId);restoreState=false}; launchSingleTop = true } }
    val showRootNavigation=active in roots && !(active=="home" && composerTaskOpen)
    Scaffold(containerColor = Canvas, snackbarHost = { SnackbarHost(messages) }, bottomBar = {
        if (showRootNavigation) NavigationBar(containerColor = CardSurface) {
            roots.forEachIndexed { i, route -> NavigationBarItem(
                modifier = Modifier.testTag("nav-$route").semantics { contentDescription = "导航：${labels[i]}" }, selected = active == route,
                onClick = { nav.navigate(route) {
                    popUpTo(nav.graph.startDestinationId) { saveState = true }
                    // Publishing leaves my-demands above home. Restoring that saved stack
                    // for home would immediately reopen my-demands instead of the composer.
                    restoreState = route != nav.graph.startDestinationRoute
                    launchSingleTop = true
                } },
                icon = {
                    val dot = (route=="dialogs" && (if (user.isAdmin) pendingDriverApplications(state.adminUsers).isNotEmpty()
                            else state.conversations.any {it.unread>0} || state.vouchRequests.isNotEmpty() || state.transfers.any {it.status=="pending" && it.target_driver_id==user.id}))
                        || (route=="me" && state.notices.any {it.isAdminMessage() && !it.read})
                    if (dot) BadgedBox(badge = { Badge() }) { Icon(icons[i], null) } else Icon(icons[i], null)
                },
                colors = NavigationBarItemDefaults.colors(indicatorColor = androidx.compose.ui.graphics.Color.Transparent),
                label = { Text(labels[i], maxLines = 2) }) }
        }
    }) { padding ->
        // Chat composer draws to the screen edge; the composer pads its own content for the system bar.
        val contentPadding = if (active == "chat/{id}") {
            val direction = LocalLayoutDirection.current
            PaddingValues(start = padding.calculateStartPadding(direction), top = padding.calculateTopPadding(), end = padding.calculateEndPadding(direction), bottom = 0.dp)
        } else padding
        Column(Modifier.fillMaxSize().padding(contentPadding).consumeWindowInsets(contentPadding)) {
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(state.connectionStatus.isNotBlank())Text(state.connectionStatus,Modifier.fillMaxWidth().padding(12.dp),color=Brand)
            Box(Modifier.weight(1f)) {
            NavHost(nav, if (user.isAdmin) "me" else "home", Modifier.fillMaxSize(),
                enterTransition={if(initialState.destination.route in roots && targetState.destination.route in roots)EnterTransition.None else fadeIn(tween(180))},
                exitTransition={if(initialState.destination.route in roots && targetState.destination.route in roots)ExitTransition.None else fadeOut(tween(180))},
                popEnterTransition={if(initialState.destination.route in roots && targetState.destination.route in roots)EnterTransition.None else fadeIn(tween(180))},
                popExitTransition={if(initialState.destination.route in roots && targetState.destination.route in roots)ExitTransition.None else fadeOut(tween(180))}) {
                composable("home") {}
                composable("dialogs") {}
                composable("confirm-date/{id}") {e->state.myDemands.find {it.id==e.arguments?.getString("id")?.toIntOrNull()}?.let {ConfirmDemandDatePage(it,state,vm,back)} ?: MissingPage(back)}
                composable("results") { Column { PageBar("候选行程", back); DiscoveryResults(state, vm, false, origin, { origin = it }, destination, { destination = it }, date, { date = it }, open, people) } }
                composable("drivers") { DriversScreen(state, vm, back, open) }
                composable("driver/{id}") { e -> DriverScheduleScreen(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, vm, back) }
                composable("publish") { if(user.isDriver)PublishScreen(state, vm, back) else LaunchedEffect(Unit) { nav.popBackStack("home",false) } }
                composable("matches/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { MatchPage(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("plan/{id}") { e -> PlanDetails(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, back, open) }
                composable("past") { if(user.isDriver) DriverPastJourneys(state, back, open) else PastJourneys(state, back, open) }
                composable("history-trip/{id}") { e -> DriverHistoryTripPage(state, e.arguments?.getString("id")?.toIntOrNull() ?: 0, back, open) }
                composable("reuse-trip/{id}/{reverse}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { old -> PublishScreen(state, vm, back, reuseTrip = old, reuseReverse = e.arguments?.getString("reverse") == "true") } ?: MissingPage(back) }
                composable("reuse/{id}/{reverse}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { old -> val reverse=e.arguments?.getString("reverse")=="true"; JourneyComposer(state,vm,open,back,seed=JourneyDraft(pickup=(if(reverse)old.dropoff else old.pickup).ifBlank {if(reverse)old.destination else old.origin},dropoff=(if(reverse)old.pickup else old.dropoff).ifBlank {if(reverse)old.origin else old.destination},people=old.people),source=if(reverse)"由 ${old.date} 出行填写回程" else "沿用 ${old.date} 的地点") } ?: MissingPage(back) }
                composable("reuse-demand/{id}/{reverse}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { old -> DemandInformationPage(old,state,vm,back,open,adding=true,reverse=e.arguments?.getString("reverse")=="true") } ?: MissingPage(back) }
                composable("reuse-past-demand/{id}/{reverse}") {e -> state.pastDemands.find {it.id==e.arguments?.getString("id")?.toIntOrNull()}?.let {old -> val reverse=e.arguments?.getString("reverse")=="true";JourneyComposer(state,vm,open,back,seed=JourneyDraft(pickup=(if(reverse)old.dropoff else old.pickup).ifBlank {if(reverse)old.destination else old.origin},dropoff=(if(reverse)old.pickup else old.dropoff).ifBlank {if(reverse)old.origin else old.destination},people=old.people,rideMode=old.ride_mode))} ?: MissingPage(back)}
                composable("edit-trip/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { PublishScreen(state, vm, back, editTrip = it) } ?: MissingPage(back) }
                composable("edit-demand/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { d -> DemandInformationPage(d,state,vm,back,open) } ?: MissingPage(back) }
                composable("edit-demand-route/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { d -> JourneyComposer(state,vm,open,back,seed=JourneyDraft(pickup=d.pickup,dropoff=d.dropoff,date=d.date,time=d.time_window,people=d.people,note=d.note,flexible=d.date_flexible,end=d.date_end,rideMode=d.ride_mode),edit=d,routeOnly=true) } ?: MissingPage(back) }
                composable("plans") {}
                composable("my-demands") {JourneyIndex(state,vm,open,initialTab=1,back=back)}
                composable("demand-series/{key}") {e -> DemandSeriesPage(e.arguments?.getString("key").orEmpty(),state,vm,back,open)}
                composable("notices") {LaunchedEffect(Unit){open("dialogs")}}
                composable("me") {}
                // Old saved navigation stacks may still contain this route.
                composable("account") {LaunchedEffect(Unit) {nav.navigate("me") {popUpTo("account") {inclusive=true};launchSingleTop=true}}}
                composable("order-contact-settings") { OrderContactSettingsPage(state,vm,back) }
                composable("community") { Column { PageBar("社区留言", back); MeScreen(state, vm, 0, true) } }
                composable("admission") {
                    if(user.isPassenger) DriverAdmissionPage(user,state.busy,back,onError={vm.message(it)}) { note, photos ->
                        vm.applyDriver(note, photos)
                    } else Column { PageBar("车辆与准入", back); MeScreen(state, vm, 1, true, onVouch = { open("vouch/${it.id}") }) }
                }
                composable("familiar-drivers") { FamiliarDriversPage(state, back, { open("profile/$it") }, { open("vouch/$it") }) }
                composable("vouch/{id}") { e -> val id = e.arguments?.getString("id")?.toIntOrNull(); state.drivers.find { it.id == id }?.let { VouchPage(it, state, vm, back) } ?: MissingPage(back) }
                composable("messages") { SystemMessagesPage(state, vm, back) }
                composable("members") { AdminMembersPage(state, back, open) }
                composable("member/{id}") { e ->
                    val member = state.adminUsers.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }
                    if (member != null) AdminMemberDetail(member, state, vm, back) else MissingPage(back)
                }
                composable("application/{id}") { e ->
                    val member = state.adminUsers.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }
                    if (member != null) AdminApplicationPage(member, state, vm, back) else MissingPage(back)
                }
                composable("profile/{id}") { e -> ProfilePage(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, vm, back, open) }
                composable("trip/{id}") { e -> state.trips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { TripDetails(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("apply/{id}") { e -> state.trips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { TripDialog(it, state, vm, initialPeople = people, initialPickup = origin, initialDropoff = destination, close = back) } ?: MissingPage(back) }
                composable("chat/{id}") {e-> ChatPage(e.arguments?.getString("id")?.toIntOrNull() ?: 0,state,vm,back,open)}
                composable("interest/{id}") { e -> state.interests.find {it.id==e.arguments?.getString("id")?.toIntOrNull()}?.let {DriverIntentDetails(it,state,vm,back,open)} ?: MissingPage(back) }
                composable("offer/{id}") { e -> state.agreements.find {it.id==e.arguments?.getString("id")?.toIntOrNull()}?.let {DriverIntentDetails(agreementIntent(it,state),state,vm,back,open,agreement=it)} ?: MissingPage(back) }
                composable("place/{value}") { e -> PlaceViewPage(e.arguments?.getString("value").orEmpty(),vm,back) }
                composable("quote/{id}") { e -> state.demands.find {it.id==e.arguments?.getString("id")?.toIntOrNull()}?.let {DriverIntentComposer(it,state,vm,back,open)} ?: MissingPage(back) }
                composable("ride/{id}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { AgreementDetails(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("roster/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { DriverRoster(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("trip-order/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { DriverRoster(it, state, vm, back, open,orderMode=true) } ?: MissingPage(back) }
                composable("offline/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { OfflineDialog(it, state, vm, back) } ?: MissingPage(back) }
                composable("transfer/{id}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { TransferDialog(it, state, vm, back) } ?: MissingPage(back) }
                composable("handover/{id}") { e -> state.transfers.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { HandoverPage(it, state, vm, back) } ?: MissingPage(back) }
                composable("familiar-request/{id}") { e -> state.vouchRequests.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { FamiliarRequestPage(it,state,vm,back) } ?: MissingPage(back) }
                composable("calendar") { PlanCalendar(state, vm, back, open) }
                composable("history/{id}") { e -> HistoryPage(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, vm, back) }
                composable("demand/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { DemandDetails(it, state, vm, back, open) } ?: MissingPage(back) }
            }
            // Keep visited tabs composed. Unplaced tabs draw nothing and receive no input;
            // scroll, sheet and map state survive without a blank/recreated screen on return.
            roots.filter {it in visited || it==active}.forEach {route ->
                key(route) {
                    val visible=active==route
                    Box(Modifier.fillMaxSize().then(if(visible)Modifier else Modifier.clearAndSetSemantics {}).layout {measurable,constraints ->
                        val placeable=measurable.measure(constraints)
                        layout(placeable.width,placeable.height) {if(visible)placeable.placeRelative(0,0)}
                    }) {
                        when(route) {
                            "home" -> if(user.isDriver)DiscoveryResults(state,vm,true,origin,{origin=it},destination,{destination=it},date,{date=it},open)
                                else JourneyComposer(state,vm,open,mapHolder=homeMap,pageActive=visible,onTaskVisibilityChanged={composerTaskOpen=it})
                            "plans" -> JourneyIndex(state,vm,open,initialTab=-1)
                            "dialogs" -> ConversationListPage(state,vm,open,visible)
                            "me" -> AccountHome(state,vm,open)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable private fun MissingPage(back: () -> Unit) { Column { PageBar("记录已更新", back); EmptyState("记录暂不可见，请返回后刷新") } }

@Composable private fun DiscoveryResults(state: RideState, vm: RideViewModel, driver: Boolean, origin: String, setOrigin: (String) -> Unit, destination: String, setDestination: (String) -> Unit, date: String, setDate: (String) -> Unit, open: (String) -> Unit, minPeople: Int = 1) {
    val showCars = !driver
    var filters by rememberSaveable { mutableStateOf(false) }
    var filterDate by rememberSaveable { mutableStateOf(!driver) }
    var propertyName by rememberSaveable {mutableStateOf(DemandFilterProperty.ORIGIN.name)}
    var filterValue by rememberSaveable {mutableStateOf("")}
    val property=DemandFilterProperty.valueOf(propertyName)
    // Precise passenger pickup points cannot be substring-matched to public coarse routes.
    val trips = state.trips.filter { it.remaining >= minPeople && (!filterDate || it.date == date) && (!driver || (it.origin.contains(origin) && it.destination.contains(destination))) }
    val demands = if(driver)filterDriverDemands(findingPassengerDemands(state),property,filterValue)else state.demands
    Column(Modifier.fillMaxSize()) {
        if(driver)Box(Modifier.padding(horizontal=RideSpace.page,vertical=RideSpace.small)) {DriverDemandFilters(property,filterValue,{propertyName=it.name;filterValue=""},{filterValue=it})}
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (showCars) "候选行程 · ${trips.size}" else "可见需求 · ${demands.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新列表") }
            if(driver)TextButton(onClick={propertyName=DemandFilterProperty.ORIGIN.name;filterValue=""}) {Text("清除筛选")}
            else TextButton(onClick = { filters = !filters }) { Text("筛选") }
        }
        if (!driver) Text("${if (filterDate) date else "全部日期"} · $minPeople 人同行", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = TextSecondary)
        if (!driver) Text("按日期和余座展示，具体路线请与车主核对", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = TextSecondary)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            if (filters && !driver) item {
                DateField(date, { setDate(it); filterDate = true })
                TextButton(onClick = { filterDate = false }) { Text("清除筛选") }
            }
            if (showCars) {
                if (trips.isEmpty()) item { EmptyState("暂无合适行程") }
                items(trips, key = { it.id }) { t ->
                    Column(Modifier.fillMaxWidth().clickable { open("trip/${t.id}") }.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.time_window, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            Tag(if (t.status == "paused") "暂停申请" else "余 ${t.remaining} 座", if (t.status == "paused") TextSecondary else Success)
                        }
                        Text("${t.origin} → ${t.destination}", style = MaterialTheme.typography.bodyLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CommunityAvatar(t.driver_name, size = 28.dp)
                            TextButton(onClick = { open("profile/${t.driver_id}") }, enabled = !state.busy) { Text(t.driver_name) }
                            Spacer(Modifier.weight(1f)); Text(t.date, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }; HorizontalDivider(color = Border)
                }
            } else {
                if (demands.isEmpty()) item { EmptyState("暂无可见需求") }
                items(demands, key = { it.id }) { d ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row { Text(if(d.date_flexible)"${d.date} 至 ${d.date_end}" else d.date, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text("${d.people} 人 · ${rideModeLabel(d.ride_mode)}") }
                        RouteLine(d.origin,d.destination)
                        Text("${d.passenger_name} · ${d.time_window}", color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton(onClick = { open("quote/${d.id}") }, modifier=Modifier.semantics {contentDescription="为${d.origin}到${d.destination}报价"}, enabled = !state.busy && state.user?.canDrive == true) { Text("报价并发送意向") }
                        }
                    }; HorizontalDivider(color = Border)
                }
            }
        }
    }
}

@Composable private fun TripDetails(trip: Trip, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    var requested by remember(trip.id) { mutableStateOf(false) }
    LaunchedEffect(trip.id, state.busy) { if (!state.busy && !requested) { requested = true; vm.routeSummary(trip.id) } }
    Column(Modifier.fillMaxSize()) {
        PageBar("这趟顺风车", back, action = { IconButton(onClick = { vm.routeSummary(trip.id) }, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新路线") } })
        LightHeading(trip.date, trip.time_window)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("行程 #${trip.id}", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
            RouteLine(trip.origin, trip.destination)
            Tag("余 ${trip.remaining} 座", Success)
            MenuRow(trip.driver_name, "查看车主资料与熟人认证") { open("profile/${trip.driver_id}") }
            if (trip.note.isNotBlank()) Text(trip.note)
            Text("公开路线概况", style = MaterialTheme.typography.titleMedium)
            if (state.routeTripId != trip.id && !state.busy) Text("路线暂未载入，可点右上角刷新", color = TextSecondary)
            state.routeSummary.filter { state.routeTripId == trip.id }.forEach { Text("${it.origin} ${it.destination} · ${it.people} 人") }
            if (state.routeTripId == trip.id && state.routeSummary.isEmpty()) Text("暂无已约乘客", color = TextSecondary)
            Text("余座更新 ${displayTime(trip.updated_at)}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        if (state.user?.isPassenger == true) ActionButton(onClick = { open("apply/${trip.id}") }, enabled = !state.busy && trip.status == "open", modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(if (trip.status == "paused") "暂停新申请" else "申请同行") }
    }
}

@Composable internal fun AccountHome(state: RideState, vm: RideViewModel, open: (String) -> Unit, logout:()->Unit=vm::logout, switchSpace:()->Unit=vm::switchSpace) {
    val user = state.user ?: return
    var confirmLogout by rememberSaveable(user.id) {mutableStateOf(false)}
    if(confirmLogout)ConfirmDialog("退出登录","确定退出当前账号？",{confirmLogout=false},logout)
    if (user.isAdmin) {
        Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Canvas, SkyMist, MintSoft, ButterSoft.copy(alpha=.45f)))).padding(20.dp), verticalAlignment=Alignment.CenterVertically) {
                CommunityAvatar("管理员", size=48.dp)
                Text("管理员", Modifier.weight(1f).padding(start=14.dp), style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
                IconButton(onClick=vm::refresh,enabled=!state.busy) {Icon(Icons.Outlined.Refresh,"刷新身份与审核状态")}
            }
            Spacer(Modifier.height(8.dp))
            Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(RideShape.sheet),color=CardSurface,modifier=Modifier.padding(horizontal=16.dp)) {
                Column(Modifier.padding(vertical=8.dp)) {
                    AccountMenu("成员管理",Icons.Outlined.ManageAccounts) {open("members")}
                    AccountMenu("社区留言",Icons.Outlined.Forum) {open("community")}
                    val messageCount = state.notices.count { it.isAdminMessage() && !it.read }
                    AccountMenu("系统消息",Icons.Outlined.Notifications,if(messageCount>0)"$messageCount 条待查看" else "") {open("messages")}
                    AccountMenu("在订单中提供联系方式",Icons.Outlined.Call) {open("order-contact-settings")}
                    AccountMenu("退出登录",Icons.Outlined.Logout,enabled=!state.busy) {confirmLogout=true}
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        return
    }
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Canvas, SkyMist, MintSoft, ButterSoft.copy(alpha=.45f)))).padding(20.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("我的",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                IconButton(onClick=vm::refresh,enabled=!state.busy) {Icon(Icons.Outlined.Refresh,"刷新身份与审核状态")}
            }
            Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=24.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                CommunityAvatar(user.name,size=64.dp)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(user.name,Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,
                            maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        OutlinedButton(onClick=switchSpace,enabled=!state.busy,
                            shape=androidx.compose.foundation.shape.RoundedCornerShape(RideShape.field),
                            contentPadding=PaddingValues(horizontal=8.dp,vertical=10.dp),
                            modifier=Modifier.widthIn(max=124.dp).testTag("switch-role-space")) {
                            Text(if(user.isDriver)"切换成用户"else"切换成车主",style=MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text(if(user.isDriver)"车主 · ${statusText(user.driver_status)}"else"乘客",color=TextSecondary)
                    if(user.isDriver) Text("认识 ${state.acquaintances.count { it.status == "accepted" }} 位车主", color=TextSecondary, style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            AccountShortcut("查看我的公开主页","看看对外展示的资料",Icons.Outlined.PersonOutline,SkyMist,Modifier.weight(1f)) {open("profile/${user.id}")}
            AccountShortcut("历史行程",if(user.isDriver)"已完成与已取消" else "再来一单 · 一键返程",Icons.Outlined.History,LavenderSoft,Modifier.weight(1f)) {open("past")}
        }
        if(user.isPassenger && user.driver_status!="approved") {
            DriverJoinEntry(user) {open("admission")}
            Spacer(Modifier.height(16.dp))
        }
        Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(RideShape.sheet),color=CardSurface,modifier=Modifier.padding(horizontal=16.dp)) {
            Column(Modifier.padding(vertical=8.dp)) {
                AccountMenu("社区留言",Icons.Outlined.Forum) {open("community")}
                if(user.isDriver) AccountMenu("车辆与准入",Icons.Outlined.DirectionsCar) {open("admission")}
                if(user.isDriver) AccountMenu("熟人车主列表",Icons.Outlined.People) {open("familiar-drivers")}
                val messageCount = state.notices.count { it.isAdminMessage() && !it.read }
                AccountMenu("系统消息",Icons.Outlined.Notifications,if(messageCount>0)"$messageCount 条待查看" else "") {open("messages")}
                AccountMenu("在订单中提供联系方式",Icons.Outlined.Call) {open("order-contact-settings")}
                AccountMenu("退出登录",Icons.Outlined.Logout,enabled=!state.busy) {confirmLogout=true}
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable private fun AccountShortcut(title:String,detail:String,icon:androidx.compose.ui.graphics.vector.ImageVector,color:androidx.compose.ui.graphics.Color,modifier:Modifier,click:()->Unit) {
    Surface(onClick=click,shape=androidx.compose.foundation.shape.RoundedCornerShape(RideShape.field),color=color,modifier=modifier) {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(icon,null,Modifier.size(28.dp),tint=Brand)
            Text(title,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.SemiBold)
            Text(detail,style=MaterialTheme.typography.bodySmall,color=TextSecondary)
        }
    }
}

@Composable private fun AccountMenu(title:String,icon:androidx.compose.ui.graphics.vector.ImageVector,detail:String="",enabled:Boolean=true,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled=enabled,onClick=click).padding(horizontal=20.dp,vertical=18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Icon(icon,null,tint=TextSecondary);Text(title,Modifier.weight(1f));if(detail.isNotBlank())Text(detail,style=MaterialTheme.typography.bodySmall,color=TextSecondary);Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=TextSecondary)
    }
}

@Composable private fun ProfilePage(id: Int, state: RideState, vm: RideViewModel, back: () -> Unit, open: (String) -> Unit) {
    var requested by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, state.busy) { if (!state.busy && !requested) { requested = true; vm.profile(id) } }
    val profile = state.profile?.takeIf { it.id == id }
    if (profile != null) DriverProfile(profile, state.trips, back) {
        if(state.user?.canDrive==true && id!=state.user.id && profile.canDrive) {
            when(state.acquaintances.firstOrNull {it.user_id==id}?.status) {
                "accepted" -> Tag("已通过熟人认证",Success)
                "sent" -> Tag("熟人认证申请已发送")
                "incoming" -> TextButton(onClick={state.vouchRequests.firstOrNull {it.source_id==id}?.let {open("familiar-request/${it.id}")}}) {Text("处理熟人认证申请")}
                else -> TextButton(onClick={open("vouch/$id")}) {Text("申请熟人认证")}
            }
        }
    }
    else Column(Modifier.fillMaxSize()) {
        PageBar("公开主页", back)
        if (state.busy) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else { EmptyState("主页暂未载入"); TextButton(onClick = { vm.profile(id) }) { Text("重新读取") } }
    }
}
