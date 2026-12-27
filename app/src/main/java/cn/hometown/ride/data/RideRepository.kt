package cn.hometown.ride.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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

private val Context.settings by preferencesDataStore("ride_settings")

interface RideApi {
    @GET suspend fun get(@Url path: String, @QueryMap query: Map<String, String> = emptyMap()): JsonElement
    @POST suspend fun post(@Url path: String, @Body body: JsonObject): JsonElement
    @PUT suspend fun put(@Url path: String, @Body body: JsonObject): JsonElement
    @DELETE suspend fun delete(@Url path: String): JsonElement
}

class RideRepository(private val context: Context) {
    val gson = Gson()
    private var api: RideApi? = null
    var token: String = ""
        private set
    var baseUrl: String = "http://10.0.2.2:8000/"
        private set

    suspend fun initialize() {
        val prefs = context.settings.data.first()
        token = prefs[stringPreferencesKey("token")] ?: ""
        baseUrl = prefs[stringPreferencesKey("server")] ?: baseUrl
        rebuild()
    }

    private fun rebuild() {
        val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                if (token.isNotBlank()) request.header("Authorization", "Bearer $token")
                chain.proceed(request.build())
            }.build()
        api = Retrofit.Builder().baseUrl(baseUrl).client(client).addConverterFactory(GsonConverterFactory.create(gson)).build().create(RideApi::class.java)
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

    suspend fun authenticate(phone: String, password: String, name: String?) : User {
        val result = post(if (name == null) "auth/login" else "auth/register", mapOf("phone" to phone, "password" to password, "name" to (name ?: "")))
        val auth = decode<Auth>(result)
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

    suspend fun get(path: String, query: Map<String, String> = emptyMap()) = requireNotNull(api).get(path, query)
    suspend fun post(path: String, body: Any = emptyMap<String, String>()) = requireNotNull(api).post(path, gson.toJsonTree(body).asJsonObject)
    suspend fun put(path: String, body: Any) = requireNotNull(api).put(path, gson.toJsonTree(body).asJsonObject)
    suspend fun delete(path: String) = requireNotNull(api).delete(path)
    inline fun <reified T> decode(value: JsonElement): T = gson.fromJson(value, object : TypeToken<T>() {}.type)
}
