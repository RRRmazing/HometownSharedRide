package cn.hometown.ride.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate

@Composable fun ToolbarAction(text:String,enabled:Boolean=true,onClick:()->Unit,icon:(@Composable ()->Unit)?=null) {
    Box(Modifier.heightIn(min=RideSpace.control).testTag("toolbar-action-$text").clickable(enabled=enabled,role=androidx.compose.ui.semantics.Role.Button,onClick=onClick),contentAlignment=Alignment.Center) {
        Surface(modifier=Modifier.testTag("toolbar-frame-$text"),shape=RoundedCornerShape(RideShape.toolbar),color=CardSurface,border=BorderStroke(1.dp,Border),contentColor=if(enabled)Brand else TextSecondary.copy(alpha=.5f)) {
            Row(Modifier.heightIn(min=RideSpace.toolbarVisual).padding(horizontal=10.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                if(icon!=null) {icon();Spacer(Modifier.width(4.dp))}
                Text(text,maxLines=1,style=MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable fun SectionTitle(title: String, subtitle: String = "") {
    Column(Modifier.padding(vertical = RideSpace.small)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        // Contextual guidance belongs at the action that needs it.
    }
}

@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    HorizontalDivider(color = Border)
}

@Composable fun Tag(text: String, color: Color = Brand) {
    Text(text, color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.background(color.copy(alpha = .08f), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
}

@Composable fun StatusTag(status: String) {
    Tag(statusText(status), when (status) {
        "confirmed", "matched", "completed", "approved", "accepted" -> Success
        "pending", "paused" -> Attention
        "cancelled", "rejected" -> Danger
        else -> TextSecondary
    })
}

@Composable fun CommunityAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(modifier.size(size).background(BrandSoft, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).ifEmpty { "乡" }, style = MaterialTheme.typography.titleMedium, color = Brand, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun WrapRow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RideSpace.small), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable fun ActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    Button(onClick, modifier.heightIn(min = RideSpace.control), enabled, shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), content = content)
}

@Composable fun SecondaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = MaterialTheme.shapes.small, contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp), content: @Composable RowScope.() -> Unit) {
    OutlinedButton(onClick, modifier.heightIn(min = RideSpace.control), enabled, shape = shape, border = BorderStroke(1.dp, Border), contentPadding = contentPadding, content = content)
}

@Composable fun RouteLine(origin: String, destination: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).background(Brand, CircleShape))
            Text(placeTitle(origin), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).background(Success, CircleShape))
            Text(placeTitle(destination), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun shortLabel(label: String) = when (label) {
    "车辆说明（车型、颜色、车牌部分信息）" -> "车辆说明"
    "车辆核查说明（如何向管理员出示人车关系资料）" -> "车辆核查说明"
    "时间范围，例如下午 / 14:00—16:00" -> "出发时间范围"
    "每周同一天出行，共几周（1—12）" -> "重复周数（1—12）"
    "具体上车地点（约好后向车主展示）" -> "具体上车地点"
    else -> label
}

@Composable fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, numeric: Boolean = false, lines: Int = 1) {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth().testTag(label), label = { Text(shortLabel(label)) }, shape = MaterialTheme.shapes.small, singleLine = lines == 1, minLines = lines,
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardSurface, focusedContainerColor = CardSurface, unfocusedBorderColor = Border),

        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else if (label == "后端服务地址") KeyboardType.Uri else KeyboardType.Text))
}

@Composable fun RemarkField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(value, { onChange(it.take(1000)) }, modifier.fillMaxWidth().testTag("行程备注"),
        label = { Text("备注（选填）") },
        placeholder = { Text("备注：行李情况、沿途可停靠区域、是否可带宠物等（选填）", color = TextSecondary) },
        shape = MaterialTheme.shapes.small, minLines = 3, maxLines = 6,
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardSurface, focusedContainerColor = CardSurface, unfocusedBorderColor = Border))
}

@Composable fun DateField(value: String, onChange: (String) -> Unit, label: String = "出行日期") {
    val context = LocalContext.current
    SecondaryButton(onClick = {
        val date = runCatching { LocalDate.parse(value) }.getOrDefault(rideToday().plusDays(1))
        DatePickerDialog(context, { _, y, m, d -> onChange(LocalDate.of(y, m + 1, d).toString()) }, date.year, date.monthValue - 1, date.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000; show() }
    }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary); Text(value, color = TextPrimary) }
    }
}

@Composable fun Choices(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { index, text ->
            Surface(onClick = { onSelect(index) }, modifier = Modifier.weight(1f).semantics { this.selected = selected == index },
                shape = MaterialTheme.shapes.small, color = if (selected == index) BrandSoft else CardSurface) {
                Box(Modifier.heightIn(min = RideSpace.control).padding(horizontal = 8.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(text, color = if (selected == index) Brand else TextSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable fun EmptyState(text: String) {
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CommunityAvatar("乡")
            Text(text, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        }
    }
}

@Composable fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) }, confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text("确认") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("返回") } })
}

@Composable fun DriverProfile(user: User, trips: List<Trip>, onDismiss: () -> Unit, acquaintanceAction: (@Composable () -> Unit)? = null) {
    val context = LocalContext.current
    TaskPage(onDismissRequest = onDismiss, title = { Text(user.name) }, showFooter = false, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusTag(user.driver_status)
            Text("车辆情况", fontWeight = FontWeight.Bold)
            Text(user.vehicle.ifBlank { "尚无车辆信息" })
            if (user.contact_phone.isNotBlank()) SecondaryButton(onClick = { dial(context, user.contact_phone) }) { Text("电话联系 · ${user.contact_phone}") }
            HorizontalDivider(color = Border)
            Text("未来行程", fontWeight = FontWeight.Bold)
            val schedule = trips.filter { it.driver_id == user.id }
            if (schedule.isEmpty()) Text("暂无公开行程", color = TextSecondary)
            schedule.take(8).forEach { Text("${it.date} · ${it.time_window}\n${it.origin} → ${it.destination} · 余 ${it.remaining} 座", style = MaterialTheme.typography.bodySmall) }
            HorizontalDivider(color = Border)
            Text("认识的车主（${user.vouches.size} 位）", fontWeight = FontWeight.Bold)
            if (user.vouches.isEmpty()) Text("暂无公开认识记录", color = TextSecondary)
            user.vouches.forEach { Text("【${it.name}】：${it.note}") }
            acquaintanceAction?.invoke()
            Text("熟人认证在已通过准入的车主之间互相确认，车辆准入由管理员审核。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    })
}

fun dial(context: android.content.Context, phone: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
}
