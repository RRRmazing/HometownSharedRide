package cn.hometown.ride.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import cn.hometown.ride.data.*

data class RegionCity(val name: String, val areas: List<String> = emptyList())
data class RegionProvince(val name: String, val cities: List<RegionCity> = emptyList())

fun loadChinaRegions(context: Context): List<RegionProvince> = runCatching {
    val text = context.assets.open("china_regions.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    val type = object : TypeToken<List<RegionProvince>>() {}.type
    Gson().fromJson<List<RegionProvince>>(text, type).orEmpty()
}.getOrDefault(emptyList())

fun formatRegion(province: String, city: String, area: String): String =
    if (province == city || city == "市辖区" || city == "县" || city.contains("直辖")) "$province · $area" else "$province · $city · $area"

private fun prefs(context: Context, userId: Int) = context.getSharedPreferences("ride_regions_$userId", Context.MODE_PRIVATE)

fun recentRegions(context: Context, userId: Int): List<String> =
    prefs(context, userId).getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }

fun frequentRegions(context: Context, userId: Int): List<String> {
    val raw = prefs(context, userId).getString("counts", "").orEmpty().split("\n").filter { it.contains('=') }
    return raw.mapNotNull { line ->
        val idx = line.lastIndexOf('=')
        val name = line.take(idx); val count = line.substring(idx + 1).toIntOrNull() ?: 0
        if (name.isBlank()) null else name to count
    }.sortedByDescending { it.second }.take(8).map { it.first }
}

fun rememberRegion(context: Context, userId: Int, region: String) {
    if (region.isBlank()) return
    val p = prefs(context, userId)
    val recent = listOf(region) + recentRegions(context, userId).filter { it != region }
    val counts = p.getString("counts", "").orEmpty().split("\n").filter { it.contains('=') }.mapNotNull { line ->
        val idx = line.lastIndexOf('='); val name = line.take(idx); val count = line.substring(idx + 1).toIntOrNull() ?: 0
        if (name.isBlank()) null else name to count
    }.toMap().toMutableMap()
    counts[region] = (counts[region] ?: 0) + 1
    p.edit().putString("recent", recent.take(8).joinToString("\n"))
        .putString("counts", counts.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply()
}

/** Province -> city -> district picker with recent and frequently used regions. */
@Composable fun RegionPickerPage(title: String, state: RideState, onSelect: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val userId = state.user?.id ?: 0
    val regions = remember { loadChinaRegions(context) }
    val recent = remember { recentRegions(context, userId) }
    val frequent = remember { frequentRegions(context, userId) }
    var province by remember { mutableStateOf<RegionProvince?>(null) }
    var city by remember { mutableStateOf<RegionCity?>(null) }
    fun pick(value: String) { rememberRegion(context, userId, value); onSelect(value); close() }
    val stepBack: () -> Unit = { when { city != null -> city = null; province != null -> province = null; else -> close() } }
    BackHandler(onBack = stepBack)
    Surface(Modifier.fillMaxSize(), color = Canvas) {
        Column(Modifier.fillMaxSize()) {
            PageBar(when {
                city != null -> "选择区域 · ${province!!.name}" + if (city!!.name == "市辖区" || city!!.name == "县") "" else " · ${city!!.name}"
                province != null -> "选择城市 · ${province!!.name}"
                else -> title
            }, stepBack)
            if (province == null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = RideSpace.page, vertical = RideSpace.small), verticalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                    if (recent.isNotEmpty()) {
                        Text("最近使用", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                            recent.forEach { r -> AssistChip(onClick = { pick(r) }, label = { Text(r) }) }
                        }
                    }
                    if (frequent.isNotEmpty()) {
                        Text("常用区域", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RideSpace.small)) {
                            frequent.forEach { r -> AssistChip(onClick = { pick(r) }, label = { Text(r) }) }
                        }
                    }
                    Text("按省份选择", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                }
            }
            val provinces = regions
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (province == null) {
                    items(provinces, key = { it.name }) { p ->
                        RegionRow(p.name) {
                            province = p; city = null
                            if (p.cities.size == 1 && p.cities[0].name in listOf("市辖区", "县")) city = p.cities[0]
                        }
                    }
                } else if (city == null) {
                    items(province!!.cities, key = { it.name }) { c -> RegionRow(c.name) { city = c } }
                } else {
                    items(city!!.areas, key = { it }) { area -> RegionRow(area) { pick(formatRegion(province!!.name, city!!.name, area)) } }
                }
            }
        }
    }
}

@Composable private fun RegionRow(name: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = RideSpace.page, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Icon(Icons.Outlined.ChevronRight, null, tint = TextSecondary)
    }
    HorizontalDivider(color = Border)
}
