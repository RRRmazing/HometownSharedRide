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
