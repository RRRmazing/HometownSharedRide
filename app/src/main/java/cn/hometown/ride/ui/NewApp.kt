package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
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
        LaunchedEffect(state.message) { state.message?.let { val undo = state.undoNoticeId
                val result = messages.showSnackbar(it, actionLabel = if (undo != null) "撤销" else null)
                vm.clearMessage()
                if (result == SnackbarResult.ActionPerformed && undo != null) vm.restoreNotice(undo) } }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (state.user != null) vm.refresh() }
        if (state.user == null) {
            Scaffold(snackbarHost = { SnackbarHost(messages) }, containerColor = Canvas) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    if (state.initialized) LoginScreen(state, vm) else CircularProgressIndicator(Modifier.align(Alignment.Center))
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        } else key(state.user?.id, state.user?.role, state.user?.driver_status) { RideNavigation(state, vm, messages) }
    }
}

@Composable private fun RideNavigation(state: RideState, vm: RideViewModel, messages: SnackbarHostState) {
    val user = state.user ?: return
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val active = entry?.destination?.route ?: if (user.isAdmin) "me" else "home"
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(rideToday().plusDays(1).toString()) }
    var people by rememberSaveable { mutableIntStateOf(1) }
    val roots = if (user.isAdmin) listOf("me", "notices") else listOf("home", "plans", "notices", "me")
    val labels = if (user.isAdmin) listOf("管理", "消息") else listOf(if (user.isDriver) "找乘客" else "找车", "行程", "消息", "我的")
    val icons = if (user.isAdmin) listOf(Icons.Outlined.ManageAccounts, Icons.Outlined.NotificationsNone)
                else listOf(Icons.Outlined.Route, Icons.Outlined.CalendarMonth, Icons.Outlined.NotificationsNone, Icons.Outlined.PersonOutline)
    val back: () -> Unit = { nav.popBackStack(); Unit }
    val open: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    Scaffold(containerColor = Canvas, snackbarHost = { SnackbarHost(messages, Modifier.padding(bottom = if (active in roots) 0.dp else 80.dp)) }, bottomBar = {
        if (active in roots) NavigationBar(containerColor = CardSurface) {
            roots.forEachIndexed { i, route -> NavigationBarItem(
                modifier = Modifier.testTag("nav-$route").semantics { contentDescription = "导航：${labels[i]}" }, selected = active == route,
                onClick = { nav.navigate(route) { popUpTo(nav.graph.startDestinationId) { saveState = true }; restoreState = true; launchSingleTop = true } },
                icon = { if (route == "notices" && state.notices.any { !it.read }) BadgedBox(badge = { Badge() }) { Icon(icons[i], null) } else Icon(icons[i], null) },
                label = { Text(labels[i], maxLines = 2) }) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            NavHost(nav, if (user.isAdmin) "me" else "home", Modifier.weight(1f)) {
                composable("home") {
                    if (user.isDriver) DiscoveryResults(state, vm, true, origin, { origin = it }, destination, { destination = it }, date, { date = it }, open)
                    else SearchHome(state, vm, origin, { origin = it }, destination, { destination = it }, date, { date = it }, people, { people = it }, open)
                }
                composable("results") { Column { PageBar("候选行程", back); DiscoveryResults(state, vm, false, origin, { origin = it }, destination, { destination = it }, date, { date = it }, open, people) } }
                composable("drivers") { DriversScreen(state, vm, back, open) }
                composable("driver/{id}") { e -> DriverScheduleScreen(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, vm, back) }
                composable("publish") { PublishScreen(state, vm, back, initialPickup = origin, initialDropoff = destination, initialDate = date, initialPeople = people, onPublished = { id -> nav.navigate("matches/$id") { popUpTo("publish") { inclusive = true } } }) }
                composable("matches/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { MatchPage(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("plan/{id}") { e -> PlanDetails(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, back, open) }
                composable("past") { PastJourneys(state, back, open) }
                composable("reuse/{id}/{reverse}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { old -> PublishScreen(state, vm, back, reuse = old, returning = e.arguments?.getString("reverse") == "true", onPublished = { id -> nav.navigate("matches/$id") { popUpTo(e.destination.id) { inclusive = true } } }) } ?: MissingPage(back) }
                composable("reuse-demand/{id}/{reverse}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { old -> PublishScreen(state, vm, back, reuse = Agreement().copy(origin=old.origin,destination=old.destination,pickup=old.pickup,dropoff=old.dropoff,people=old.people,time_window=old.time_window), returning=e.arguments?.getString("reverse")=="true", onPublished={ id -> nav.navigate("matches/$id") { popUpTo(e.destination.id) { inclusive=true } } }) } ?: MissingPage(back) }
                composable("edit-trip/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { PublishScreen(state, vm, back, editTrip = it) } ?: MissingPage(back) }
                composable("edit-demand/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { PublishScreen(state, vm, back, editDemand = it) } ?: MissingPage(back) }
                composable("plans") { JourneyIndex(state, vm, open) }
                composable("notices") { NoticesScreen(state, vm) }
                composable("me") { AccountHome(state, vm, open) }
                composable("account") { Column { PageBar("账号", back); MeScreen(state, vm, 2, true) } }
                composable("community") { Column { PageBar("社区留言", back); MeScreen(state, vm, 0, true) } }
                composable("admission") { Column { PageBar(if (user.isDriver) "车辆与准入" else "申请成为车主", back); MeScreen(state, vm, 1, true, onVouch = { open("vouch/${it.id}") }) } }
                composable("vouch/{id}") { e -> state.candidates.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { VouchPage(it, state, vm, back) } ?: MissingPage(back) }
                composable("members") { Column { PageBar("成员管理", back); LazyColumn { items(state.adminUsers, key = { it.id }) { member -> MenuRow(member.name, "${member.phone} · ${statusText(member.driver_status)}") { open("member/${member.id}") } } } } }
                composable("member/{id}") { e ->
                    val member = state.adminUsers.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }
                    Column { PageBar(member?.name ?: "成员资料", back); if (member != null) MeScreen(state.copy(adminUsers = listOf(member)), vm, 1, true) }
                }
                composable("profile/{id}") { e -> ProfilePage(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, vm, back) }
                composable("trip/{id}") { e -> state.trips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { TripDetails(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("apply/{id}") { e -> state.trips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { TripDialog(it, state, vm, initialPeople = people, initialPickup = origin, initialDropoff = destination, close = back) } ?: MissingPage(back) }
                composable("offer/{id}") { e -> state.demands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { DemandOfferDialog(it, state, vm, back) } ?: MissingPage(back) }
                composable("ride/{id}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { AgreementDetails(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("roster/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { DriverRoster(it, state, vm, back, open) } ?: MissingPage(back) }
                composable("offline/{id}") { e -> state.myTrips.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { OfflineDialog(it, state, vm, back) } ?: MissingPage(back) }
                composable("arrange/{id}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { ArrangementDialog(it, state, vm, back) } ?: MissingPage(back) }
                composable("transfer/{id}") { e -> state.agreements.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { TransferDialog(it, state, vm, back) } ?: MissingPage(back) }
                composable("handover/{id}") { e -> state.transfers.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { HandoverPage(it, state, vm, back) } ?: MissingPage(back) }
                composable("calendar") { PlanCalendar(state, vm, back, open) }
                composable("history/{id}") { e -> HistoryPage(e.arguments?.getString("id")?.toIntOrNull() ?: 0, state, vm, back) }
                composable("demand/{id}") { e -> state.myDemands.find { it.id == e.arguments?.getString("id")?.toIntOrNull() }?.let { DemandDetails(it, state, vm, back, open) } ?: MissingPage(back) }
            }
        }
    }
}

@Composable private fun MissingPage(back: () -> Unit) { Column { PageBar("记录已更新", back); EmptyState("记录暂不可见，请返回后刷新") } }

@Composable private fun SearchHome(state: RideState, vm: RideViewModel, origin: String, setOrigin: (String) -> Unit, destination: String, setDestination: (String) -> Unit, date: String, setDate: (String) -> Unit, people: Int, setPeople: (Int) -> Unit, open: (String) -> Unit) {
    var placeTarget by remember { mutableStateOf("") }
    var mapTarget by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SkyMist, CardSurface, MintSoft)))) {
        PageBar("家乡顺风车", action = {
            Text("家乡出行", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新列表") }
        })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("这次，去哪里？", style = MaterialTheme.typography.displaySmall)
            HomeRouteInput("上车地点", origin, setOrigin, Brand)
            WrapRow {
                TextButton(onClick = { placeTarget = "pickup" }) { Text("搜索上车地点") }
                if (BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) TextButton(onClick = { mapTarget = "pickup" }) { Text("地图选上车点") }
            }
            TextButton(onClick = { val old = origin; setOrigin(destination); setDestination(old) }, modifier = Modifier.align(Alignment.End)) { Icon(Icons.Outlined.SwapVert, null); Text("交换起终点") }
            HomeRouteInput("下车地点", destination, setDestination, Success)
            WrapRow {
                TextButton(onClick = { placeTarget = "dropoff" }) { Text("搜索下车地点") }
                if (BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) TextButton(onClick = { mapTarget = "dropoff" }) { Text("地图选下车点") }
            }
            HomeDateInput(date, setDate)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("同行人数", Modifier.weight(1f))
                IconButton(onClick = { setPeople(people - 1) }, enabled = people > 1) { Icon(Icons.Outlined.Remove, "减少人数") }
                Text("$people 人", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { setPeople(people + 1) }, enabled = people < 7) { Icon(Icons.Outlined.Add, "增加人数") }
            }
            ActionButton(onClick = { open("results") }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("查看候选行程") }
            TextButton(onClick = { open("drivers") }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("按车主找车") }
            TextButton(onClick = { open("publish") }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("发布乘车需求") }
            HorizontalDivider(color = Border)
            MenuRow("定期往返", "${state.myDemands.map { it.group_id }.distinct().size} 份出行计划") { open("calendar") }
            state.agreements.firstOrNull { it.status == "confirmed" }?.let { a -> MenuRow("下一程 · ${a.date}", "${a.driver_name} · ${a.pickup_time.ifBlank { "接人时间待补" }}") { open("ride/${a.id}") } }
        }
    }
    if (placeTarget.isNotEmpty()) PlaceSearchDialog(state, vm, { value ->
        if (placeTarget == "pickup") setOrigin(value) else setDestination(value)
        placeTarget = ""
    }) { placeTarget = "" }
    if (mapTarget.isNotEmpty()) MapPicker(state, vm, if (mapTarget == "pickup") origin else destination, { value ->
        if (mapTarget == "pickup") setOrigin(value) else setDestination(value)
        mapTarget = ""
    }) { mapTarget = "" }
}

@Composable private fun DiscoveryResults(state: RideState, vm: RideViewModel, driver: Boolean, origin: String, setOrigin: (String) -> Unit, destination: String, setDestination: (String) -> Unit, date: String, setDate: (String) -> Unit, open: (String) -> Unit, minPeople: Int = 1) {
    var showCars by rememberSaveable { mutableStateOf(!driver) }
    var filters by rememberSaveable { mutableStateOf(false) }
    var filterDate by rememberSaveable { mutableStateOf(!driver) }
    // Precise passenger pickup points cannot be substring-matched to public coarse routes.
    val trips = state.trips.filter { it.remaining >= minPeople && (!filterDate || it.date == date) && (!driver || (it.origin.contains(origin) && it.destination.contains(destination))) }
    val demands = state.demands.filter { (!filterDate || it.date == date) && (!driver || (it.origin.contains(origin) && it.destination.contains(destination))) }
    Column(Modifier.fillMaxSize()) {
        if (driver) PageBar("找乘客", action = { IconButton(onClick = { open("publish") }) { Icon(Icons.Outlined.Add, "发布车主行程") } })
        if (driver) Choices(listOf("找乘客", "车主行程"), if (showCars) 1 else 0) { showCars = it == 1 }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (showCars) "候选行程 · ${trips.size}" else "可见需求 · ${demands.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新列表") }
            TextButton(onClick = { filters = !filters }) { Text("筛选") }
        }
        if (!driver) Text("${if (filterDate) date else "全部日期"} · $minPeople 人同行", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = TextSecondary)
        if (!driver) Text("按日期和余座展示，具体路线请与车主核对", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = TextSecondary)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            if (filters) item {
                if (driver) { Field("出发路线关键词（选填）", origin, setOrigin); Field("到达路线关键词（选填）", destination, setDestination) }
                DateField(date, { setDate(it); filterDate = true })
                TextButton(onClick = { if (driver) { setOrigin(""); setDestination("") }; filterDate = false }) { Text("清除筛选") }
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
                        Row { Text(d.date, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text("${d.people} 人") }
                        Text("${d.origin} → ${d.destination}", style = MaterialTheme.typography.bodyLarge)
                        Text("${d.passenger_name} · ${d.time_window}", color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton(onClick = { open("offer/${d.id}") }, enabled = !state.busy && state.user?.canDrive == true) { Text("选择行程承接") }
                            TextButton(onClick = { vm.post("demands/${d.id}/interest", success = "已表达意向，不占座") }, enabled = !state.busy && state.user?.canDrive == true && state.interests.none { it.driver_id == state.user.id && it.occurrence_id == d.id }) { Text("有意向") }
                        }
                    }; HorizontalDivider(color = Border)
                }
            }
        }
        TextButton(onClick = { open("publish") }, modifier = Modifier.fillMaxWidth()) { Text(if (driver) "发布车主行程" else "发布乘车需求") }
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
            MenuRow(trip.driver_name, "查看车主与认识依据") { open("profile/${trip.driver_id}") }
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

@Composable private fun AccountHome(state: RideState, vm: RideViewModel, open: (String) -> Unit) {
    val user = state.user ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageBar(if (user.isAdmin) "管理" else "我的", action = { IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新身份与审核状态") } })
        Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(SkyMist, MintSoft))).padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CommunityAvatar(user.name, size = 52.dp)
            Column { Text(user.name, style = MaterialTheme.typography.headlineSmall); Text(if (user.isAdmin) "管理员" else if (user.isDriver) "车主 · ${statusText(user.driver_status)}" else "乘客", color = TextSecondary) }
        }
        MenuRow("查看我的公开主页") { open("profile/${user.id}") }
        if (user.isPassenger) MenuRow("历史行程", "再来一单 · 一键返程") { open("past") }
        MenuRow("社区留言") { open("community") }
        if (user.isAdmin) MenuRow("成员管理", "${state.adminUsers.count { it.driver_status == "pending" }} 位待审核") { open("members") }
        else MenuRow(if (user.isDriver) "车辆与准入" else "申请成为车主") { open("admission") }
        MenuRow("账号", user.phone) { open("account") }
    }
}

@Composable private fun HomeRouteInput(label: String, value: String, change: (String) -> Unit, dot: androidx.compose.ui.graphics.Color) {
    TextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge,
        leadingIcon = { Box(Modifier.size(8.dp).background(dot, androidx.compose.foundation.shape.CircleShape)) },
        shape = androidx.compose.ui.graphics.RectangleShape,
        colors = TextFieldDefaults.colors(unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = Border,
            focusedIndicatorColor = Brand, unfocusedLabelColor = TextSecondary))
}

@Composable private fun HomeDateInput(value: String, change: (String) -> Unit) {
    val context = LocalContext.current
    TextButton(onClick = {
        val date = java.time.LocalDate.parse(value)
        android.app.DatePickerDialog(context, { _, year, month, day -> change(java.time.LocalDate.of(year, month + 1, day).toString()) }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000; show()
        }
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
        Icon(Icons.Outlined.CalendarMonth, null)
        Text("出行日期", Modifier.weight(1f).padding(start = 12.dp), color = TextPrimary)
        Text(value, style = MaterialTheme.typography.titleMedium)
        Icon(Icons.Outlined.ChevronRight, null)
    }
    HorizontalDivider(color = Border)
}

@Composable private fun ProfilePage(id: Int, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var requested by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, state.busy) { if (!state.busy && !requested) { requested = true; vm.profile(id) } }
    val profile = state.profile?.takeIf { it.id == id }
    if (profile != null) DriverProfile(profile, state.trips, back)
    else Column(Modifier.fillMaxSize()) {
        PageBar("公开主页", back)
        if (state.busy) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else { EmptyState("主页暂未载入"); TextButton(onClick = { vm.profile(id) }) { Text("重新读取") } }
    }
}
