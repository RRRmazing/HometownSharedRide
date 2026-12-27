package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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

@Composable fun LoginScreen(state: RideState, vm: RideViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    var register by rememberSaveable { mutableStateOf(false) }
    var server by rememberSaveable(state.server) { mutableStateOf(state.server) }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var showServer by rememberSaveable { mutableStateOf(false) }
    var showDemo by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(cn.hometown.ride.R.drawable.app_icon_art), null, Modifier.size(64.dp))
        Text("家乡顺风车", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text("河源老乡圈", color = TextSecondary)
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
            Text("USB 验收：127.0.0.1:18001", color = TextSecondary)
        }
        TextButton(onClick = { showDemo = !showDemo }) { Text("课程演示账号") }
        if (showDemo) Text("先在电脑启动演示后端。乘客 13800000001，车主 13800000002 / 003，管理员 13800000009。密码均为 Hometown123!", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable fun NoticesScreen(state: RideState, vm: RideViewModel) {
    var tab by rememberSaveable { mutableStateOf("all") }
    val categories = listOf("all" to "全部", "request" to "约车请求", "change" to "行程变动", "account" to "账号", "other" to "其他")
    val visible = state.notices.filter { tab == "all" || it.category == tab }
    val unreadInTab = visible.count { !it.read }
    Column(Modifier.fillMaxSize()) {
        PageBar("消息", action = {
            IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新消息") }
            TextButton(onClick = {
                val label = categories.firstOrNull { it.first == tab }?.second ?: "全部"
                val body = if (tab == "all") emptyMap<String, String>() else mapOf("category" to tab)
                vm.post("notices/read", body, if (tab == "all") "已将全部消息标为已读" else "已将「$label」标为已读")
            }, enabled = !state.busy && unreadInTab > 0) { Text("全部已读") }
        })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { (value, label) ->
                val unread = state.notices.count { !it.read && (value == "all" || it.category == value) }
                FilterChip(selected = tab == value, onClick = { tab = value }, label = { Text(if (unread > 0) "$label $unread" else label) }, modifier = Modifier.testTag("notice-$value"))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = RideSpace.page, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (visible.isEmpty()) EmptyState("暂无该分类消息。约定有进展时，会在这里通知你。")
            visible.forEach { n -> Panel {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.NotificationsNone, null, tint = Brand, modifier = Modifier.size(20.dp))
                    Text("出行动态", style = MaterialTheme.typography.labelLarge)
                    if (!n.read) Tag("未读")
                }
                Text(n.text)
                Text(displayTime(n.created_at), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            } }
        }
    }
}
