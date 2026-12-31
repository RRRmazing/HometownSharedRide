package cn.hometown.ride.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*

@Composable fun MeScreen(state: RideState, vm: RideViewModel, selectedPage: Int = 0, hideHeader: Boolean = false, onVouch: (User) -> Unit = {}, openContact: () -> Unit = {}) {
    val user = state.user ?: return
    var vehicle by rememberSaveable { mutableStateOf("") }
    var evidence by rememberSaveable { mutableStateOf("") }
    var post by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable(selectedPage) { mutableIntStateOf(selectedPage) }
    var confirmation by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
        if (!hideHeader) {
        SectionTitle("你好，${user.name}", "家乡是起点，也是彼此认识的地方")
        TextButton(onClick = vm::refresh, enabled = !state.busy) { Text("刷新身份与审核状态") }
        Panel {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CommunityAvatar(user.name, size = 44.dp)
                Column { Text(user.name, style = MaterialTheme.typography.titleMedium); Text(user.phone, color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
            }
            Tag(if (user.isAdmin) "管理员" else if (user.isDriver) "已通过准入的车主" else "乘客")
            if (user.vehicle.isNotBlank()) Text(user.vehicle)
            TextButton(onClick = { vm.profile(user.id) }, enabled = !state.busy) { Text("查看我的公开主页") }
        }
        Choices(if (user.isAdmin) listOf("社区留言", "成员管理", "账号") else if (user.isDriver) listOf("社区留言", "车辆与准入", "账号") else listOf("社区留言", "申请成为车主", "账号"), page) { page = it }
        }
        when (page) {
            0 -> {
                Text("家乡留言墙", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Panel {

                    Field("想说的话", post, { post = it.take(1000) }, lines = 3)
                    ActionButton(onClick = { vm.post("posts", mapOf("text" to post), "留言已发布", { post = "" }) }, enabled = post.isNotBlank() && !state.busy) { Text("发布留言") }
                }
                if (state.posts.isEmpty()) EmptyState("还没有留言，来分享第一条出行经验吧。")
                state.posts.forEach { p -> Panel {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { CommunityAvatar(p.name, size = 28.dp); Text(p.name, style = MaterialTheme.typography.labelLarge) }
                    Text(p.text)
                    Text(displayTime(p.created_at), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    if (user.isAdmin) TextButton(onClick = { confirmation = "隐藏这条留言？" to { vm.post("admin/posts/${p.id}/hide", success = "留言已隐藏") } }, enabled = !state.busy) { Text("隐藏留言") }
                } }
            }
            1 -> if (user.isAdmin) {
                Text("成员与车主审核", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                state.adminUsers.forEach { member -> Panel {
                    Text("${member.name} · #${member.id}", fontWeight = FontWeight.Bold)
                    Text(member.phone)
                    StatusTag(member.driver_status)
                    if (member.vehicle.isNotBlank()) Text(member.vehicle)
                    if (member.vehicle_evidence.isNotBlank()) Text("车辆核查说明：${member.vehicle_evidence}")
                    if (member.id != user.id) {
                        if (member.driver_status == "pending") WrapRow {
                            ActionButton(onClick = { confirmation = "确认你已核查车辆资料，通过 ${member.name} 的车主准入？" to { vm.post("admin/users/${member.id}/approve", success = "已通过车主准入") } }, enabled = !state.busy) { Text("通过准入") }
                            TextButton(onClick = { vm.post("admin/users/${member.id}/reject", success = "已退回申请") }, enabled = !state.busy) { Text("退回申请") }
                        }
                        TextButton(onClick = { val action = if (member.blocked) "unblock" else "block"; confirmation = "${if (member.blocked) "恢复" else "停用"} ${member.name} 的账号？" to { vm.post("admin/users/${member.id}/$action", success = "账号状态已更新") } }, enabled = !state.busy) { Text(if (member.blocked) "恢复账号" else "停用账号") }
                    }
                } }
            } else {
                Panel {
                    Text("车主准入", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    StatusTag(user.driver_status)
                    if (user.isPassenger) {
                        Field("车辆说明（车型、颜色、车牌部分信息）", vehicle, { vehicle = it })
                        Field("车辆核查说明（如何向管理员出示人车关系资料）", evidence, { evidence = it }, lines = 3)

                        Text("审核通过后使用车主身份；先处理完活动乘客安排。", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        ActionButton(onClick = { vm.post("drivers/apply", mapOf("vehicle" to vehicle, "evidence" to evidence), "申请已提交，请联系管理员核查") }, enabled = !state.busy && vehicle.length >= 2 && evidence.length >= 5) { Text("提交准入申请") }
                    } else {
                        Text(user.vehicle.ifBlank { "暂无车辆资料" })
                        Text(user.vehicle_evidence.ifBlank { "暂无车辆核查说明" })
                        Text(if (user.canDrive) "你已可以发布出行计划和承接需求。" else "当前准入不可用，请联系管理员；账号仍为车主身份。")
                    }
                }

            }
            else -> {
                MenuRow("在订单中提供联系方式") { openContact() }
                Panel {
                    Text("当前服务", fontWeight = FontWeight.Bold)
                    Text(state.server, color = TextSecondary)
                    Text("切换服务地址请退出后在登录页的连接设置中修改。", style = MaterialTheme.typography.bodySmall)
                    Text("家乡顺风车 ${cn.hometown.ride.BuildConfig.VERSION_NAME}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { confirmation = "退出当前账号？" to vm::logout }, enabled = !state.busy) { Text("退出登录", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    confirmation?.let { (text, action) -> ConfirmDialog("确认操作", text, { confirmation = null }, action) }
}

@Composable fun VouchPage(target: User, state: RideState, vm: RideViewModel, close: () -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    val limitedNote = limitedCharacters(note, 80)
    TaskPage(onDismissRequest = close, title = { Text("邀请熟悉车主") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(target.name, style = MaterialTheme.typography.headlineSmall)
            Text(target.vehicle, color = TextSecondary)
            Field("备注（最多80字）", limitedNote, { note = limitedCharacters(it, 80) }, lines = 4)
            Text("${limitedNote.codePointCount(0, limitedNote.length)}/80", color = TextSecondary)
            Text("邀请会出现在对方的对话列表，同意后双方主页会显示认识关系。", color = TextSecondary)
        }
    }, confirmButton = { ActionButton(onClick = { vm.post("drivers/${target.id}/vouch", mapOf("text" to limitedNote), "熟人认证申请已发送，等待对方同意", close) }, enabled = !state.busy && limitedNote.isNotBlank()) { Text("发送邀请") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}


@Composable fun FamiliarDriversPage(state: RideState, back: () -> Unit, openProfile: (Int) -> Unit, openVouch: (Int) -> Unit) {
    val known = state.acquaintances.filter { it.status == "accepted" }.distinctBy { it.user_id }
    var query by rememberSaveable { mutableStateOf("") }
    val keyword = query.trim()
    val results = if (keyword.isBlank()) emptyList() else state.drivers.filter { it.id != state.user?.id && it.name.contains(keyword, ignoreCase = true) }
    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar("熟人车主列表", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
            OutlinedTextField(query, { query = it }, label = { Text("从全体车主中搜索熟人进行认证") }, singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                modifier = Modifier.fillMaxWidth().testTag("从全体车主中搜索熟人进行认证"), shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardSurface, focusedContainerColor = CardSurface, unfocusedBorderColor = Border))
            if (keyword.isNotBlank()) {
                Surface(shape = MaterialTheme.shapes.medium, color = CardSurface, modifier = Modifier.fillMaxWidth()) {
                    if (results.isEmpty()) Text("没有找到匹配的车主", Modifier.padding(RideSpace.card), color = TextSecondary)
                    else LazyColumn(Modifier.fillMaxWidth().heightIn(max = RideSpace.searchResultsHeight), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                        items(results, key = { it.id }) { other ->
                            val related = state.acquaintances.firstOrNull { it.user_id == other.id }
                            val eligible = related == null
                            Row(Modifier.fillMaxWidth().clickable(enabled = eligible) { openVouch(other.id) }.padding(vertical = 10.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(other.name, style = MaterialTheme.typography.titleMedium)
                                    if (other.vehicle.isNotBlank()) Text(other.vehicle, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                }
                                if (!eligible) Text(when (related?.status) {
                                    "accepted" -> "已是熟人"
                                    "sent" -> "已发送邀请"
                                    else -> "待你处理申请"
                                }, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                else Icon(Icons.Outlined.ChevronRight, null, tint = TextSecondary)
                            }
                        }
                    }
                }
            }
            Text("已认证的熟人车主", style = MaterialTheme.typography.titleMedium)
            if (known.isEmpty()) EmptyState("暂无已认证的熟悉车主")
            known.forEach { other ->
                MenuRow("【${other.name}】", other.vehicle) { openProfile(other.user_id) }
            }
        }
    }
}
