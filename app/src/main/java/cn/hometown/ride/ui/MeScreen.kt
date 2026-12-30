package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
                    Tag("${statusText(member.driver_status)} · 认识依据 ${member.vouch_count}")
                    if (member.vehicle.isNotBlank()) Text(member.vehicle)
                    if (member.vehicle_evidence.isNotBlank()) Text("车辆核查说明：${member.vehicle_evidence}")
                    if (member.id != user.id) {
                        if (member.driver_status == "pending") WrapRow {
                            ActionButton(onClick = { confirmation = "确认你已核查车辆资料与认识依据，通过 ${member.name} 的车主准入？" to { vm.post("admin/users/${member.id}/approve", success = "已通过车主准入") } }, enabled = !state.busy) { Text("通过准入") }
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
                        Text(if (user.canDrive) "你已可以发布行程、承接需求和为认识的车主提供依据。" else "当前准入不可用，请联系管理员；账号仍为车主身份。")
                    }
                }
                if (user.canDrive) {
                    Text("熟人认证", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    val relations = state.acquaintances.associateBy { it.user_id }
                    val known = state.drivers.filter { it.id != user.id }
                    if (known.isEmpty()) EmptyState("暂无其他已通过准入的车主。")
                    known.forEach { other -> Panel {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) { Text(other.name, fontWeight = FontWeight.Bold); Text(other.vehicle, color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
                            when (relations[other.id]?.status) {
                                "accepted" -> Tag("已认识", Success)
                                "sent" -> Tag("已申请，等待同意", Attention)
                                "incoming" -> Tag("待你处理", Attention)
                                else -> TextButton(onClick = { onVouch(other) }, enabled = !state.busy) { Text("申请认识") }
                            }
                        }
                        relations[other.id]?.note?.takeIf { it.isNotBlank() }?.let { Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
                    } }
                    Text("待加入的车主", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (state.candidates.isEmpty()) EmptyState("暂无待审核车主。")
                    state.candidates.forEach { candidate -> Panel {
                        Text(candidate.name, fontWeight = FontWeight.Bold)
                        Text(candidate.vehicle)
                        TextButton(onClick = { onVouch(candidate) }) { Text("我认识这位车主") }
                    } }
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
    val acquaintance = target.canDrive
    TaskPage(onDismissRequest = close, title = { Text(if (acquaintance) "申请熟人认证" else "认识依据") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(target.name, style = MaterialTheme.typography.headlineSmall)
            Text(target.vehicle, color = TextSecondary)
            Field(if (acquaintance) "认识说明" else "认识依据", note, { note = it }, lines = 4)
            Text(if (acquaintance) "发送后对方会在系统消息中同意或拒绝，同意后双方主页会显示认识关系。" else "说明如何认识对方，例如同村或曾一起出行。", color = TextSecondary)
        }
    }, confirmButton = { ActionButton(onClick = { vm.post("drivers/${target.id}/vouch", mapOf("text" to note), if (acquaintance) "熟人认证申请已发送，等待对方同意" else "认识依据已记录", close) }, enabled = !state.busy && note.isNotBlank()) { Text(if (acquaintance) "发送申请" else "提交认识依据") } }, dismissButton = { TextButton(onClick = close) { Text("返回") } })
}
