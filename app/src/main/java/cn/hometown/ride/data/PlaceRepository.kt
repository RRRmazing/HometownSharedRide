package cn.hometown.ride.data

import android.content.Context
import cn.hometown.ride.BuildConfig
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.core.PoiItem
import com.amap.api.services.core.ServiceSettings
import com.amap.api.services.geocoder.GeocodeSearch
import com.amap.api.services.geocoder.RegeocodeQuery
import com.amap.api.services.help.Inputtips
import com.amap.api.services.help.InputtipsQuery
import com.amap.api.services.poisearch.PoiSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Android map/search credentials stay with the SDK; screens use the ViewModel only. */
class PlaceRepository(private val context: Context) {
    private var devicePlace: Place? = null
    private var devicePlaceAt = 0L

    fun recentDevicePlace(): Place? = devicePlace?.takeIf {
        android.os.SystemClock.elapsedRealtime() - devicePlaceAt in 0L..120000L
    }
    private fun prepare() {
        check(BuildConfig.AMAP_ANDROID_KEY.isNotBlank()) { "地点服务尚未配置，请手动填写地点" }
        ServiceSettings.updatePrivacyShow(context, true, true)
        ServiceSettings.updatePrivacyAgree(context, true)
        ServiceSettings.getInstance().apply {
            setApiKey(BuildConfig.AMAP_ANDROID_KEY)
            setProtocol(ServiceSettings.HTTPS)
            setConnectionTimeOut(8000)
            setSoTimeOut(8000)
        }
    }

    private fun PoiItem.asPlace(near: Place? = null): Place? {
        val p = latLonPoint ?: return null
        if (title.isNullOrBlank()) return null
        val address = listOf(provinceName, cityName, adName, snippet).filterNot { it.isNullOrBlank() }.distinct().joinToString("")
        return Place(title, address, p.latitude, p.longitude, cityName, poiId,
            near?.let { distance(it.latitude, it.longitude, p.latitude, p.longitude) },
            subPois.orEmpty().mapNotNull { child -> child.latLonPoint?.let { point ->
                Place(child.title.orEmpty(), child.snippet.orEmpty().ifBlank { address }, point.latitude, point.longitude,
                    cityName, child.poiId, near?.let { distance(it.latitude, it.longitude, point.latitude, point.longitude) })
            } }.filter { it.title.isNotBlank() })
    }

    suspend fun search(keyword: String, city: String, near: Place?): List<Place> = coroutineScope {
        prepare()
        // Suggestions and full POI retrieval are complementary; neither filters by venue category.
        val pois = async(Dispatchers.IO) {
            runCatching {
                val query = PoiSearch.Query(keyword.trim(), "", city).apply {
                    pageSize = 25; pageNum = 1; cityLimit = city.isNotBlank(); requireSubPois(true); extensions = "all"
                }
                val search = PoiSearch(context, query)
                search.searchPOI()?.pois.orEmpty().mapNotNull { it.asPlace(near) }
            }
        }
        val tips = async(Dispatchers.IO) {
            runCatching {
                val query = InputtipsQuery(keyword.trim(), city).apply { cityLimit = city.isNotBlank() }
                Inputtips(context, query).requestInputtips().orEmpty().mapNotNull { tip -> tip.point?.let { p ->
                    Place(tip.name.orEmpty(), listOf(tip.district, tip.address).filterNot { it.isNullOrBlank() }.distinct().joinToString(""),
                        p.latitude, p.longitude, city.ifBlank { null }, tip.poiID,
                        near?.let { distance(it.latitude, it.longitude, p.latitude, p.longitude) })
                } }.filter { it.title.isNotBlank() }
            }
        }
        val primary = pois.await(); val suggestions = tips.await()
        if (primary.isFailure && suggestions.isFailure) throw IllegalStateException("地点搜索暂不可用，请重试或手动填写", primary.exceptionOrNull())
        (primary.getOrDefault(emptyList()) + suggestions.getOrDefault(emptyList()))
            .distinctBy { it.id?.takeIf(String::isNotBlank) ?: "${it.title}:${it.latitude}:${it.longitude}" }.take(35)
    }

    suspend fun resolve(latitude: Double, longitude: Double): ResolvedPlace = withContext(Dispatchers.IO) {
        prepare()
        val query = RegeocodeQuery(LatLonPoint(latitude, longitude), 500f, GeocodeSearch.AMAP).apply { extensions = "all" }
        val address = GeocodeSearch(context).getFromLocation(query) ?: error("无法识别此处地址，请重试或手动命名")
        val full = address.formatAddress.orEmpty()
        val street = address.streetNumber?.let { it.street.orEmpty() + it.number.orEmpty() }.orEmpty()
        // A nearby business is a suggestion, not the exact name of an arbitrary pin.
        val nearest=address.pois.orEmpty().mapNotNull { it.asPlace(Place("","",latitude,longitude)) }.minByOrNull {it.distanceMeters ?: Double.MAX_VALUE}
        val title = if(nearest!=null && (nearest.distanceMeters ?: Double.MAX_VALUE)<=40) "${nearest.title}附近"
            else street.ifBlank { address.building.orEmpty() }.ifBlank { full }
        check(title.isNotBlank()) { "此处暂无地址，请手动命名后确认" }
        val point = Place(title, full, latitude, longitude, address.city)
        ResolvedPlace(point, address.pois.orEmpty().mapNotNull { it.asPlace(point) }.sortedBy { it.distanceMeters ?: Double.MAX_VALUE })
    }

    suspend fun locate(fresh:Boolean=false): Place = withContext(Dispatchers.Main) {
        prepare()
        AMapLocationClient.updatePrivacyShow(context, true, true)
        AMapLocationClient.updatePrivacyAgree(context, true)
        val client = AMapLocationClient(context)
        try {
            withTimeout(18000) {
                suspendCancellableCoroutine { continuation ->
                    client.setLocationOption(AMapLocationClientOption().apply {
                        isOnceLocation = true; isOnceLocationLatest = fresh; isNeedAddress = true
                        isLocationCacheEnable = !fresh; httpTimeOut = 12000
                    })
                    client.setLocationListener { result ->
                        if (continuation.isActive) {
                            if (result != null && result.errorCode == 0 && result.latitude.isFinite() && result.longitude.isFinite() && result.latitude in -90.0..90.0 && result.longitude in -180.0..180.0 && (!fresh || kotlin.math.abs(System.currentTimeMillis()-result.time)<30000)) {
                                val title = (result.street.orEmpty() + result.streetNum.orEmpty()).ifBlank { result.address.orEmpty() }.ifBlank { result.poiName.orEmpty().let { if(it.isBlank()) "当前位置" else "${it}附近" } }
                                val place=Place(title, result.address.orEmpty(), result.latitude, result.longitude, result.city)
                                devicePlace=place
                                devicePlaceAt=android.os.SystemClock.elapsedRealtime()-(System.currentTimeMillis()-result.time).coerceAtLeast(0L)
                                continuation.resume(place)
                            } else {
                                android.util.Log.w("RideLocation","Device location failed: code=${result?.errorCode}")
                                continuation.resumeWithException(IllegalStateException("定位未成功，请点击定位重试或手动选点"))
                            }
                        }
                    }
                    continuation.invokeOnCancellation { client.stopLocation() }
                    client.startLocation()
                }
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("定位暂未完成，请点击定位重试或选择上车点",e)
        } catch (e: CancellationException) { throw e }
        finally { client.stopLocation(); client.onDestroy() }
    }

    private fun distance(a: Double, b: Double, c: Double, d: Double): Double {
        val result = FloatArray(1)
        android.location.Location.distanceBetween(a, b, c, d, result)
        return result[0].toDouble()
    }
}
