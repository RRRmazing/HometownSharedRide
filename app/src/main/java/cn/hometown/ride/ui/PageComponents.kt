package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable fun PageBar(title: String, back: (() -> Unit)? = null, containerColor: androidx.compose.ui.graphics.Color = Canvas, action: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(containerColor).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
        Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleLarge)
        action()
    }
}

/** Full-page task content; navigation owns the page, with no modal window or card shell. */
@Composable fun TaskPage(onDismissRequest: () -> Unit, title: @Composable () -> Unit, text: @Composable () -> Unit,
                        confirmButton: @Composable () -> Unit = {}, dismissButton: @Composable () -> Unit = {}, showFooter: Boolean = true) {
    BackHandler(onBack = onDismissRequest)
    Surface(Modifier.fillMaxSize(), color = Canvas) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismissRequest) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回上一页") }
                ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
            }
            HorizontalDivider(color = Border)
            Box(Modifier.weight(1f).fillMaxWidth().padding(RideSpace.page)) { text() }
            if(showFooter) {
            HorizontalDivider(color = Border)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                dismissButton()
                Spacer(Modifier.weight(1f))
                confirmButton()
            }
            }
        }
    }
}

@Composable fun MenuRow(title: String, detail: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = if(detail.isBlank())48.dp else 64.dp).padding(vertical = if(detail.isBlank())8.dp else 14.dp, horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = TextSecondary)
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Border)
}

@Composable fun DetailBody(modifier: Modifier = Modifier.fillMaxSize(), content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
}

@Composable fun LightHeading(title: String, value: String) {
    Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(SkyMist, MintSoft))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.displaySmall)
    }
}
