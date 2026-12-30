package cn.hometown.ride.data

import java.util.Locale

/** Keep the selected label separate from its address, while reading existing saved trips. */
fun Place.savedValue(): String = buildString {
    append(title.trim().take(120))
    if (address.isNotBlank() && address != title) append("\n" + address.trim().take(140))
    append(" (%.6f,%.6f)".format(Locale.US, latitude, longitude))
}

private val coordinateSuffix = Regex("""\s*\((-?\d+(?:\.\d+)?),\s*(-?\d+(?:\.\d+)?)\)\s*$""")
fun displayPlace(value: String): String = value.replace(coordinateSuffix, "").trim()
private val legacyAddressBoundary = Regex("""\s+(?=(?:[\u4e00-\u9fff]{2,8}(?:省|自治区))?[\u4e00-\u9fff]{2,8}市\s*[\u4e00-\u9fff]{1,8}(?:区|县))""")
fun savedPlaceTitle(value: String): String {
    val text=displayPlace(value)
    return text.substringBefore('\n').let { line ->
        if('\n' in text)line else legacyAddressBoundary.find(line)?.let {line.substring(0,it.range.first)} ?: line
    }.trim()
}
fun savedPlaceAddress(value: String): String {
    val text=displayPlace(value)
    return if('\n' in text)text.substringAfter('\n').trim() else legacyAddressBoundary.find(text)?.let {text.substring(it.range.first).trim()}.orEmpty()
}
fun savedPlace(value: String): Place? {
    val match = coordinateSuffix.find(value) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull() ?: return null
    val lng = match.groupValues[2].toDoubleOrNull() ?: return null
    if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return Place(savedPlaceTitle(value), savedPlaceAddress(value), lat, lng)
}

data class ResolvedPlace(val point: Place, val nearby: List<Place>)

/** Same provider POI, or same named point within about 50 metres. */
fun samePlace(a: Place, b: Place): Boolean {
    if (!a.id.isNullOrBlank() && a.id == b.id) return true
    fun normalized(s: String) = s.filterNot(Char::isWhitespace).lowercase(Locale.ROOT)
    if (normalized(a.title) != normalized(b.title)) return false
    val lat = Math.toRadians(a.latitude - b.latitude)
    val lng = Math.toRadians(a.longitude - b.longitude)
    val h = kotlin.math.sin(lat / 2).let { it * it } +
        kotlin.math.cos(Math.toRadians(a.latitude)) * kotlin.math.cos(Math.toRadians(b.latitude)) *
        kotlin.math.sin(lng / 2).let { it * it }
    return 12742000 * kotlin.math.asin(kotlin.math.sqrt(h.coerceIn(0.0, 1.0))) <= 50
}
fun uniquePlaces(values: List<Place>): List<Place> = values.fold(emptyList()) { result, place ->
    if (result.any { samePlace(it, place) }) result else result + place
}
data class FavoritePlace(val remark: String, val place: Place)
fun favoriteRemark(value: String): String = value.codePoints().limit(18).toArray().let { String(it, 0, it.size) }
