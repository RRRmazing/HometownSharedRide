package cn.hometown.ride.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*

@Composable fun AdminMembersPage(state: RideState, back: () -> Unit, open: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val drivers = remember(state.adminUsers) { memberManagementDrivers(state.adminUsers) }
    val keyword = query.trim()
    val visible = drivers.filter { memberMatchesQuery(it, keyword) }
    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar("成员管理", back)
        OutlinedTextField(query, { query = it }, label = { Text("搜索车主昵称") }, singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = 8.dp).testTag("搜索车主昵称"),
            shape = MaterialTheme.shapes.small,
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardSurface, focusedContainerColor = CardSurface, unfocusedBorderColor = Border))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (visible.isEmpty()) item { EmptyState(if (keyword.isBlank()) "暂无车主" else "没有找到匹配的车主") }
            items(visible, key = { it.id }) { member ->
                MenuRow(member.name, member.phone + if (member.blocked) " · 已停用" else "") { open("member/${member.id}") }
            }
        }
    }
}

@Composable fun AdminMemberDetail(member: User, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var confirmation by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageBar("车主信息", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CommunityAvatar(member.name, size = 44.dp)
                Column {
                    Text(member.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(member.phone, color = TextSecondary)
                }
            }
            StatusTag(member.driver_status)
            if (member.blocked) Tag("已停用", Danger)
            ApplicationMaterials(member, vm)
            if (member.id != state.user?.id) {
                SecondaryButton(onClick = {
                    val action = if (member.blocked) "unblock" else "block"
                    confirmation = "${if (member.blocked) "恢复" else "停用"} ${member.name} 的账号？" to {
                        vm.post("admin/users/${member.id}/$action", success = "账号状态已更新")
                    }
                }, enabled = !state.busy) { Text(if (member.blocked) "恢复账号" else "停用账号") }
            }
        }
    }
    confirmation?.let { (text, action) -> ConfirmDialog("确认操作", text, { confirmation = null }, action) }
}

@Composable fun AdminApplicationsPage(state: RideState, vm: RideViewModel, open: (String) -> Unit) {
    val pending = remember(state.adminUsers) { pendingDriverApplications(state.adminUsers) }
    Column(Modifier.fillMaxSize()) {
        PageBar("申请", action = { IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新申请") } })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
            if (pending.isEmpty()) item { EmptyState("暂无待审核的车主申请") }
            items(pending, key = { it.id }) { member ->
                Surface(shape = MaterialTheme.shapes.medium, color = CardSurface,
                    modifier = Modifier.fillMaxWidth().clickable { open("application/${member.id}") }) {
                    Column(Modifier.padding(RideSpace.card), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(member.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Tag("待审核", Attention)
                        }
                        Text(member.vehicle_evidence.ifBlank { member.vehicle }.ifBlank { "已提交申请" }, color = TextSecondary, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable fun AdminApplicationPage(member: User, state: RideState, vm: RideViewModel, back: () -> Unit) {
    var rejectDialog by remember { mutableStateOf(false) }
    var confirmApprove by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageBar("车主申请", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(RideSpace.page), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CommunityAvatar(member.name, size = 44.dp)
                Column {
                    Text(member.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(member.phone, color = TextSecondary)
                }
            }
            Tag("待审核", Attention)
            ApplicationMaterials(member, vm)
        }
        Surface(color = CardSurface) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
                SecondaryButton(onClick = { rejectDialog = true }, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("驳回", color = Danger) }
                ActionButton(onClick = { confirmApprove = true }, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("通过") }
            }
        }
    }
    if (rejectDialog) {
        RejectReasonDialog(member.name, state.busy, { rejectDialog = false }) { reason ->
            rejectDialog = false
            vm.post("admin/users/${member.id}/reject", mapOf("reason" to reason), "已驳回车主申请", onSuccess = back)
        }
    }
    if (confirmApprove) {
        ConfirmDialog("确认通过", "确认你已核查车辆资料，通过 ${member.name} 的车主准入？", { confirmApprove = false }) {
            vm.post("admin/users/${member.id}/approve", success = "已通过车主准入", onSuccess = back)
        }
    }
}

@Composable private fun ApplicationMaterials(member: User, vm: RideViewModel) {
    Text("申请备注", style = MaterialTheme.typography.titleMedium)
    Text(member.vehicle_evidence.ifBlank { member.vehicle.ifBlank { "暂无申请备注" } })
    if (member.photos.isNotEmpty()) {
        Text("证明材料", style = MaterialTheme.typography.titleMedium)
        val images = remember(member.id, member.photos) { mutableStateMapOf<Int, android.graphics.Bitmap>() }
        val attempted = remember(member.id, member.photos) { mutableStateMapOf<Int, Boolean>() }
        LaunchedEffect(member.id, member.photos) {
            member.photos.forEach { photo ->
                if (attempted.put(photo.id, true) == null) {
                    vm.adminPhoto(member.id, photo.id)?.let { bytes ->
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { images[photo.id] = it }
                    }
                }
            }
        }
        val ordered = member.photos.sortedBy { applicationPhotoKinds.indexOf(it.kind).let { index -> if (index < 0) Int.MAX_VALUE else index } }
        ordered.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { photo ->
                    val label = applicationPhotoLabel(photo.kind)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        val bitmap = images[photo.id]
                        if (bitmap != null) {
                            Image(bitmap.asImageBitmap(), contentDescription = "$label 照片",
                                modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop)
                        } else {
                            Box(Modifier.fillMaxWidth().height(120.dp).background(BrandSoft, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Text(if (attempted[photo.id] == true) "照片暂未载入" else "加载中", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable private fun RejectReasonDialog(memberName: String, busy: Boolean, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("驳回车主申请") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("驳回后，${memberName} 会收到系统消息，其中包含下面的原因。")
                OutlinedTextField(reason, { reason = it.take(200) }, label = { Text("驳回原因") }, minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("驳回原因"), shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardSurface, focusedContainerColor = CardSurface, unfocusedBorderColor = Border))
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(reason.trim()) }, enabled = !busy && reason.isNotBlank()) { Text("确认驳回", color = Danger) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("返回") } }
    )
}
