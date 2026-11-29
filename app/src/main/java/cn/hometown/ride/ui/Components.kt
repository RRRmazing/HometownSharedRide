package cn.hometown.ride.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.*
import java.time.LocalDate

val Pine = Color(0xFF176A55)
val Ink = Color(0xFF203B34)
val Muted = Color(0xFF70827B)
val Cream = Color(0xFFF6F7F1)

@Composable fun SectionTitle(title: String, subtitle: String = "") {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
        if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Color.White, tonalElevation = 0.dp) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable fun Tag(text: String, color: Color = Pine) {
    Text(text, color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.background(color.copy(alpha = .09f), RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 5.dp))
}

@Composable fun RouteLine(origin: String, destination: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(origin, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink, style = MaterialTheme.typography.titleMedium)
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Pine, modifier = Modifier.size(20.dp))
        Text(destination, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, numeric: Boolean = false, lines: Int = 1) {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth().testTag(label), label = { Text(label) }, shape = RoundedCornerShape(14.dp), singleLine = lines == 1, minLines = lines, keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text))
}

@Composable fun DateField(value: String, onChange: (String) -> Unit, label: String = "出行日期") {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        val date = runCatching { LocalDate.parse(value) }.getOrDefault(rideToday().plusDays(1))
        DatePickerDialog(context, { _, y, m, d -> onChange(LocalDate.of(y, m + 1, d).toString()) }, date.year, date.monthValue - 1, date.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000; show() }
    }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(16.dp)) {
        Icon(Icons.Outlined.CalendarMonth, null); Spacer(Modifier.width(10.dp)); Text("$label   $value"); Spacer(Modifier.weight(1f))
    }
}

@Composable fun Choices(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, text ->
            FilterChip(selected == index, { onSelect(index) }, label = { Text(text) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable fun EmptyState(text: String) {
    Panel { Text(text, color = Muted, modifier = Modifier.padding(vertical = 22.dp)) }
}

@Composable fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) }, confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text("确认") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("返回") } })
}

@Composable fun DriverProfile(user: User, trips: List<Trip>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, title = { Text(user.name) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tag(statusText(user.driver_status))
            Text(user.vehicle.ifBlank { "尚无车辆信息" })
            if (user.contact_phone.isNotBlank()) OutlinedButton(onClick = { dial(context, user.contact_phone) }) { Text("电话联系 · ${user.contact_phone}") }
            Text("未来行程", fontWeight = FontWeight.Bold)
            val schedule = trips.filter { it.driver_id == user.id }
            if (schedule.isEmpty()) Text("暂无公开行程", color = Muted)
            schedule.take(8).forEach { Text("${it.date} · ${it.time_window}\n${it.origin} → ${it.destination} · 余 ${it.remaining} 座", style = MaterialTheme.typography.bodySmall) }
            Text("熟人认识依据", fontWeight = FontWeight.Bold)
            if (user.vouches.isEmpty()) Text("暂无公开认识记录", color = Muted)
            user.vouches.forEach { Text("${it.name}：${it.note}") }
            Text("认识依据表示熟人关系，车辆准入由圈管理员审核。", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } })
}

fun dial(context: android.content.Context, phone: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
}
