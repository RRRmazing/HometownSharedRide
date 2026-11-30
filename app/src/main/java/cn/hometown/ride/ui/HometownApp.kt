package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.navigation.compose.*
import cn.hometown.ride.data.displayTime

@Composable fun HometownApp(vm: RideViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    RideTheme {
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.clearMessage() } }
        val nav = key(state.user?.id, state.user?.role, state.user?.driver_status) { rememberNavController() }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (state.user != null) vm.refresh() }
        val admin = state.user?.isAdmin == true
        val driver = state.user?.isDriver == true
        val entry by nav.currentBackStackEntryAsState()
        val active = entry?.destination?.route ?: "explore"
        val routes = if (admin) listOf("me", "notices") else listOf("explore", "publish", "plans", "notices", "me")
        val labels = if (admin) listOf("管理", "消息") else listOf(if (driver) "找乘客" else "出行", "发布", if (driver) "车主管理" else "安排", "消息", "我的")
        val icons = if (admin) listOf(Icons.Outlined.PersonOutline, Icons.Outlined.NotificationsNone) else listOf(Icons.Outlined.Explore, Icons.Outlined.AddCircleOutline, Icons.AutoMirrored.Outlined.EventNote, Icons.Outlined.NotificationsNone, Icons.Outlined.PersonOutline)
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
            if (state.user != null) NavigationBar(containerColor = CardSurface, modifier = Modifier.heightIn(min = if (LocalDensity.current.fontScale > 1.15f) 96.dp else 80.dp)) {
                routes.forEachIndexed { i, route -> NavigationBarItem(selected = active == route, onClick = {
                    nav.navigate(route) { popUpTo(nav.graph.startDestinationId) { saveState = true }; launchSingleTop = true; restoreState = true }
                }, icon = { if (route == "notices" && state.notices.any { !it.read }) BadgedBox(badge = { Badge() }) { Icon(icons[i], labels[i]) } else Icon(icons[i], labels[i]) }, label = { Text(labels[i], maxLines = 2, style = MaterialTheme.typography.labelSmall) }) }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).background(Canvas)) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!state.initialized) Box(Modifier.padding(40.dp)) { CircularProgressIndicator() }
                else if (state.user == null) LoginScreen(state, vm)
                else key(state.user?.id, state.user?.role, state.user?.driver_status) { NavHost(nav, if (admin) "me" else "explore") {
                    composable("explore") { ExploreScreen(state, vm) }
                    composable("publish") { PublishScreen(state, vm) }
                    composable("plans") { PlansScreen(state, vm) }
                    composable("notices") { NoticesScreen(state, vm) }
                    composable("me") { MeScreen(state, vm) }
                } }
            }
        }
        state.profile?.let { DriverProfile(it, state.trips, vm::closeProfile) }
    }
}

@Composable private fun LoginScreen(state: RideState, vm: RideViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    var register by rememberSaveable { mutableStateOf(false) }
    var server by rememberSaveable(state.server) { mutableStateOf(state.server) }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var showServer by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(12.dp))
        CommunityAvatar("乡", size = 52.dp)
        Text("同路的人，\n一起回家。", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text("家乡顺风车 · 河源老乡圈", color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        Panel {
            Text(if (register) "加入家乡圈" else "欢迎回来", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (register) Field("怎么称呼你", name, { name = it })
            Field("手机号", phone, { phone = it.take(11) }, numeric = true)
            OutlinedTextField(password, { password = it }, label = { Text("密码（至少 8 位）") }, visualTransformation = PasswordVisualTransformation(), shape = MaterialTheme.shapes.small, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("password"))
            ActionButton(onClick = { keyboard?.hide(); vm.login(server, phone, password, if (register) name else null) }, enabled = !state.busy && phone.length == 11 && password.length >= 8 && (!register || name.isNotBlank()), modifier = Modifier.fillMaxWidth().height(50.dp)) { Text(if (register) "注册并进入" else "登录") }
            TextButton(onClick = { register = !register }) { Text(if (register) "已有账号？去登录" else "第一次来？注册账号") }
        }
        TextButton(onClick = { showServer = !showServer }) { Icon(Icons.Outlined.Settings, null); Text("连接设置") }
        if (showServer) {
            Field("后端服务地址", server, { server = it })
            Text("模拟器默认 10.0.2.2:8000；真机填写运行后端电脑的局域网地址。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Text("课程演示账号", fontWeight = FontWeight.SemiBold)
        Text("先在电脑启动演示后端。乘客 13800000001，车主 13800000002 / 003，管理员 13800000009。密码均为 Hometown123!", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable fun NoticesScreen(state: RideState, vm: RideViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("出行消息", "申请、接人安排和变更，都在这里留一份记录")
        Row { TextButton(onClick = vm::refresh, enabled = !state.busy) { Text("刷新") }; TextButton(onClick = { vm.post("notices/read", success = "已全部标为已读") }, enabled = !state.busy) { Text("全部已读") } }
        if (state.notices.isEmpty()) EmptyState("暂无新消息。约定有进展时，会在这里通知你。")
        state.notices.forEach { n -> Panel {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.NotificationsNone, null, tint = Brand, modifier = Modifier.size(20.dp))
                Text("出行动态", style = MaterialTheme.typography.labelLarge)
                if (!n.read) Tag("未读")
            }
            Text(n.text)
            Text(displayTime(n.created_at), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        } }
        Text("消息在打开或刷新 App 时同步。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}
