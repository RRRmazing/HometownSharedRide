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

/** System messages: pending acquaintance requests with accept/reject and notices. */
@Composable fun SystemMessagesPage(state: RideState, vm: RideViewModel, back: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageBar("系统消息", back, action = {
            IconButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "刷新消息") }
        })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(RideSpace.page), verticalArrangement = Arrangement.spacedBy(RideSpace.gap)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("消息通知", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { vm.post("notices/read", emptyMap<String, String>(), "已将全部消息标为已读") }, enabled = !state.busy && state.notices.any { !it.read }) { Text("全部已读") }
                }
            }
            if (state.notices.isEmpty()) item { EmptyState("暂无系统消息") }
            items(state.notices, key = { "n-${it.id}" }) { n -> NoticeCard(n, state.busy) { vm.deleteNotice(n.id) } }
        }
    }
}
