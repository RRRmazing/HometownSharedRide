package cn.hometown.ride.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

private val Context.settings by preferencesDataStore("ride_settings")

interface RideApi {
    @GET suspend fun get(@Url path: String, @QueryMap query: Map<String, String> = emptyMap()): JsonElement
    @POST suspend fun post(@Url path: String, @Body body: JsonObject): JsonElement
    @PUT suspend fun put(@Url path: String, @Body body: JsonObject): JsonElement
    @DELETE suspend fun delete(@Url path: String): JsonElement
}

class RideRepository(private val context: Context) {
    val gson = Gson()
    private var mediaClient:OkHttpClient?=null
    private var api: RideApi? = null
    private var writeApi: RideApi? = null
    private var lastReady: Long = 0
    private var installationCredential: String = ""
    var token: String = ""
        private set
    var baseUrl: String = "https://hometown-shared-ride-api.onrender.com/"
        private set

    suspend fun initialize() {
        if(cn.hometown.ride.BuildConfig.ISOLATED_DEMO) {
            context.settings.edit { values ->
                val key=stringPreferencesKey("demo_installation_credential")
                if(values[key]==null) {
                    values[key]=(java.util.UUID.randomUUID().toString()+java.util.UUID.randomUUID().toString()).replace("-", "")
                    // A development session belongs to public data, never to the new demo copy.
                    values.remove(stringPreferencesKey("token"))
                }
            }
        }
        val prefs = context.settings.data.first()
        installationCredential=if(cn.hometown.ride.BuildConfig.ISOLATED_DEMO)prefs[stringPreferencesKey("demo_installation_credential")].orEmpty() else ""
        token = prefs[stringPreferencesKey("token")] ?: ""
        baseUrl = prefs[stringPreferencesKey("server")] ?: baseUrl
        rebuild()
    }

    private fun rebuild() {
        lastReady = 0
        val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                if (token.isNotBlank()) request.header("Authorization", "Bearer $token")
                if(installationCredential.isNotBlank())request.header("X-Demo-Installation",installationCredential)
                chain.proceed(request.build())
            }.build()
        mediaClient=client
        api = Retrofit.Builder().baseUrl(baseUrl).client(client).addConverterFactory(GsonConverterFactory.create(gson)).build().create(RideApi::class.java)
        val writer=mutationClient(client)
        writeApi=Retrofit.Builder().baseUrl(baseUrl).client(writer).addConverterFactory(GsonConverterFactory.create(gson)).build().create(RideApi::class.java)
    }

    suspend fun server(url: String) {
        val normalized = url.trim().replace('：', ':').replace('／', '/').replace(Regex("^https?://", RegexOption.IGNORE_CASE)) { it.value.lowercase() }.trimEnd('/') + "/"
        val parsed = java.net.URI(normalized)
        require(parsed.scheme in listOf("http", "https") && !parsed.host.isNullOrBlank() && parsed.userInfo == null && parsed.query == null && parsed.fragment == null) { "请输入有效的 HTTP 或 HTTPS 服务地址" }
        if (normalized != baseUrl) {
            token = ""
            baseUrl = normalized
            context.settings.edit { it[stringPreferencesKey("server")] = baseUrl; it.remove(stringPreferencesKey("token")) }
            rebuild()
        }
    }

    suspend fun authenticate(phone: String, password: String, name: String?, role: String? = null) : User {
        val body = mutableMapOf<String, Any>("phone" to phone, "password" to password)
        if (name == null) { if (role != null) body["role"] = role } else body["name"] = name
        val result = post(if (name == null) "auth/login" else "auth/register", body)
        val auth = decode<Auth>(result)
        if (name == null && role != null) {
            if (role == "admin" && auth.user.role != "admin") error("该手机号不是管理员账号，请选择乘客/车主标签登录")
            if (role == "passenger_driver" && auth.user.role == "admin") error("该手机号是管理员账号，请选择管理员标签登录")
        }
        token = auth.token
        context.settings.edit { it[stringPreferencesKey("token")] = token }
        return auth.user
    }

    suspend fun logout() {
        try { post("auth/logout") } finally {
            token = ""
            context.settings.edit { it.remove(stringPreferencesKey("token")) }
        }
    }
    fun authHeaders():Map<String,String> = buildMap {
        put("Authorization","Bearer $token")
        if(installationCredential.isNotBlank())put("X-Demo-Installation",installationCredential)
    }

    suspend fun switchSpace(role: String): User {
        val auth = decode<Auth>(post("auth/switch-space", mapOf("role" to role)))
        check(auth.user.role == role) { "角色空间切换失败，请重试" }
        context.settings.edit { it[stringPreferencesKey("token")] = auth.token }
        token = auth.token
        return auth.user
    }

    suspend fun readDraft(userId: Int): String = context.settings.data.first()[stringPreferencesKey("journey_draft_$userId")] ?: ""
    suspend fun readDemandForm(userId:Int,key:String):String = context.settings.data.first()[stringPreferencesKey("demand_form_${userId}_$key")] ?: ""
    suspend fun saveDemandForm(userId:Int,key:String,value:String) {context.settings.edit {it[stringPreferencesKey("demand_form_${userId}_$key")]=value}}
    suspend fun saveDraft(userId: Int, value: String) { context.settings.edit { it[stringPreferencesKey("journey_draft_$userId")] = value } }
    private fun decodePlaces(value: String?): List<Place> = runCatching {
        decode<List<Place>>(gson.fromJson(value ?: "[]", JsonElement::class.java))
    }.getOrDefault(emptyList())
    suspend fun recentPlaces(userId: Int): List<Place> = uniquePlaces(decodePlaces(
        context.settings.data.first()[stringPreferencesKey("recent_places_$userId")]))
    suspend fun rememberPlace(userId: Int, place: Place) {
        val key = stringPreferencesKey("recent_places_$userId")
        context.settings.edit { prefs -> prefs[key] = gson.toJson(uniquePlaces(listOf(place) + decodePlaces(prefs[key])).take(12)) }
    }
    suspend fun clearRecentPlaces(userId: Int) { context.settings.edit { it.remove(stringPreferencesKey("recent_places_$userId")) } }
    private fun decodeFavorites(value: String?): List<FavoritePlace> = runCatching {
        decode<List<FavoritePlace>>(gson.fromJson(value ?: "[]", JsonElement::class.java))
    }.getOrDefault(emptyList())
    suspend fun favoritePlaces(userId: Int): List<FavoritePlace> = decodeFavorites(
        context.settings.data.first()[stringPreferencesKey("favorite_places_$userId")])
    suspend fun saveFavoritePlace(userId: Int, place: Place, remark: String) {
        val label = favoriteRemark(remark).trim()
        require(label.isNotBlank())
        val key = stringPreferencesKey("favorite_places_$userId")
        context.settings.edit { prefs -> prefs[key] = gson.toJson(listOf(FavoritePlace(label, place)) +
            decodeFavorites(prefs[key]).filterNot { samePlace(it.place, place) }) }
    }
    suspend fun deleteFavoritePlace(userId: Int, place: Place) {
        val key = stringPreferencesKey("favorite_places_$userId")
        context.settings.edit { prefs -> prefs[key] = gson.toJson(decodeFavorites(prefs[key]).filterNot { samePlace(it.place, place) }) }
    }
    suspend fun mapPrivacyAccepted() = context.settings.data.first()[booleanPreferencesKey("amap_privacy_accepted")] ?: false
    suspend fun acceptMapPrivacy() {context.settings.edit {it[booleanPreferencesKey("amap_privacy_accepted")]=true}}

    suspend fun awaitServer(waiting: (String) -> Unit) {
        if(lastReady != 0L && android.os.SystemClock.elapsedRealtime()-lastReady < 300000)return
        waiting("正在连接服务，免费云端休眠后需稍等…")
        withTimeout(110000) {
            while(true) {
                try {
                    val result=requireNotNull(api).get("health")
                    check(result.asJsonObject.get("status").asString=="ok")
                    lastReady=android.os.SystemClock.elapsedRealtime()
                    waiting("")
                    return@withTimeout
                } catch(e:kotlinx.coroutines.CancellationException) {throw e}
                catch(e:Exception) {
                    if(e is retrofit2.HttpException && e.code() !in listOf(502,503,504))throw e
                    waiting("正在唤醒云端服务，请稍候…")
                    delay(2000)
                }
            }
        }
    }

    suspend fun media(path:String):ByteArray = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        requireNotNull(mediaClient).newCall(okhttp3.Request.Builder().url(baseUrl+path).build()).execute().use {
            check(it.isSuccessful) {"图片加载失败，请重试"};val bytes=it.body!!.bytes();check(bytes.size<=1000000);bytes
        }
    }
    suspend fun get(path: String, query: Map<String, String> = emptyMap()) = requireNotNull(api).get(path, query)
    suspend fun post(path: String, body: Any = emptyMap<String, String>()) = requireNotNull(writeApi).post(path, gson.toJsonTree(body).asJsonObject)
    suspend fun put(path: String, body: Any) = requireNotNull(writeApi).put(path, gson.toJsonTree(body).asJsonObject)
    suspend fun delete(path: String) = requireNotNull(writeApi).delete(path)
    inline fun <reified T> decode(value: JsonElement): T = gson.fromJson(value, object : TypeToken<T>() {}.type)
}
