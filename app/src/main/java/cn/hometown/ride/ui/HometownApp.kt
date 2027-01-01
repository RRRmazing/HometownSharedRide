package cn.hometown.ride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.navigation.compose.*
import cn.hometown.ride.data.displayTime

@Composable fun LoginScreen(state: RideState, vm: RideViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    var register by rememberSaveable { mutableStateOf(false) }
    var role by rememberSaveable { mutableStateOf("passenger_driver") }
    var showForgot by remember { mutableStateOf(false) }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var showDemo by rememberSaveable { mutableStateOf(false) }
    val roles = loginRoles()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(cn.hometown.ride.R.drawable.app_icon_art), null, Modifier.size(64.dp))
        Text("家乡顺风车", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        TabRow(selectedTabIndex = roles.indexOfFirst { it.first == role }.coerceAtLeast(0), modifier = Modifier.fillMaxWidth().testTag("login-roles").semantics { contentDescription = "登录身份" }, containerColor = Color.Transparent, contentColor = Brand) {
            roles.forEach { (value, label) ->
                Tab(selected = role == value, onClick = { role = value; if (value != "passenger_driver") register = false }, text = { Text(label, maxLines = 1) }, selectedContentColor = Brand, unselectedContentColor = TextSecondary, modifier = Modifier.heightIn(min = RideSpace.control).testTag("login-role-$value"))
            }
        }
        Panel {
            if (register) Field("怎么称呼你", name, { name = it })
            Field("手机号", phone, { phone = it.take(11) }, numeric = true)
            OutlinedTextField(password, { password = it }, label = { Text("密码（至少 8 位）") }, visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (passwordVisible) "隐藏密码" else "显示密码")
                    }
                }, shape = MaterialTheme.shapes.small, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("password"))
            ActionButton(onClick = { keyboard?.hide(); vm.login(state.server, phone, password, if (register) name else null, if (register) "passenger_driver" else role) }, enabled = !state.busy && phone.length == 11 && password.length >= 8 && (!register || name.isNotBlank()), modifier = Modifier.fillMaxWidth().height(50.dp)) { Text(if (register) "注册并进入" else "登录") }
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                val compact = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                if (register) TextButton(onClick = { register = false; role = "passenger_driver" }, contentPadding = compact) { Text("已有账号？去登录") }
                else TextButton(onClick = { role = "passenger_driver"; register = true }, enabled = !state.busy, contentPadding = compact) { Text("注册账号") }
                TextButton(onClick = { showForgot = true }, contentPadding = compact) { Text("忘记密码？") }
            }
        }
        TextButton(onClick = { showDemo = !showDemo }) { Text("演示账号") }
        if(showDemo)Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            val demos = if (role == "admin") listOf(Triple("管理员", "13800000009", "admin"))
                else listOf(Triple("乘客", "13800000001", "passenger_driver"), Triple("车主", "13800000003", "passenger_driver"))
            demos.forEach {(label, number, value)->
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label,style=MaterialTheme.typography.titleSmall)
                        Text(number,style=MaterialTheme.typography.bodyMedium)
                        Text("密码：hometown123",style=MaterialTheme.typography.bodySmall,color=TextSecondary)
                    }
                    TextButton(onClick={phone=number;password="hometown123";register=false;role=value},enabled=!state.busy) {Text("使用")}
                }
                HorizontalDivider(color=Border)
            }
        }
    }
    if (showForgot) AlertDialog(onDismissRequest = { showForgot = false }, text = { Text("功能尚在开发") }, confirmButton = { TextButton(onClick = { showForgot = false }) { Text("知道了") } })
}

@Composable fun NoticesScreen(state: RideState, vm: RideViewModel) {
    var tab by rememberSaveable { mutableStateOf("all") }
    val categories = listOf("all" to "全部", "request" to "约车进展", "change" to "行程变动", "account" to "系统通知", "other" to "其他")
    val visible = state.notices.filter { tab == "all" || it.category == tab }
    val unreadInTab = visible.count { !it.read }
    Column(Modifier.fillMaxSize()) {
        PageBar("消息", containerColor = Canvas, action = {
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
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=RideSpace.page,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if (visible.isEmpty()) item {EmptyState("暂无该分类消息。约定有进展时，会在这里通知你。")}
            items(visible,key={it.id}) { n -> NoticeCard(n, state.busy) { vm.deleteNotice(n.id) } }
        }
    }
}
