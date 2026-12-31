package cn.hometown.ride.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*

/** System messages: administrator messages only. Trip reminders belong to journeys/dialogues. */
@Composable fun SystemMessagesPage(state: RideState, vm: RideViewModel, back: () -> Unit) {
    val messages = state.notices.filter { it.isAdminMessage() }
    Column(Modifier.fillMaxSize()) {
        PageBar("系统消息", back, action = {
            IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新消息") }
        })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("管理员消息", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { vm.post("notices/read", mapOf("category" to "account"), "已将全部管理员消息标为已读") }, enabled = !state.busy && messages.any { !it.read }) { Text("全部已读") }
                }
            }
            if (messages.isEmpty()) item { EmptyState("暂无管理员消息") }
            items(messages, key = { "n-${it.id}" }) { n -> NoticeCard(n, state.busy) { vm.deleteNotice(n.id) } }
        }
    }
}
