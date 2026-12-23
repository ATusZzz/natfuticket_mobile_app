package vn.natfuticket.gate.core

import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiFailure(val status: Int, message: String) : Exception(message)

private class SessionCookies : CookieJar {
    private val store = mutableMapOf<Triple<String, String, String>, Cookie>()
    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { c -> store[Triple(c.name, c.domain, c.path)] = c }
    }
    @Synchronized override fun loadForRequest(url: HttpUrl) =
        store.values.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }
    @Synchronized fun clear() = store.clear()
}

// A new instance belongs to one login only. Cookies never go to disk.
class Api(base: String = "https://api.natfuticket.phucng.dev", transport: OkHttpClient = OkHttpClient()) {
    private val origin = base.toHttpUrl()
    private val jar = SessionCookies()
    private val client = transport.newBuilder().cookieJar(jar)
        .followRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(35, TimeUnit.SECONDS).build()
    val gson = Gson()
    var expired: () -> Unit = {}

    private fun execute(req: Request): String {
        try {
            client.newCall(req).execute().use { reply ->
                val cookies = Cookie.parseAll(reply.request.url, reply.headers)
                if (cookies.isNotEmpty()) jar.saveFromResponse(reply.request.url, cookies)
                val body = reply.body?.string().orEmpty()
                if (!reply.isSuccessful || (reply.code == 202 && req.url.encodedPath == "/api/auth/login")) {
                    val error = runCatching { JsonParser.parseString(body).asJsonObject.get("message")?.asString }.getOrNull()
                    if (reply.code == 401 && req.url.encodedPath != "/api/auth/login") expired()
                    throw ApiFailure(reply.code, when (reply.code) {
                        202 -> "Tài khoản chưa xác thực. Vui lòng xác thực trên web."
                        401 -> error ?: "Phiên đăng nhập đã hết hạn."
                        else -> error ?: "Không thể xử lý yêu cầu (HTTP ${reply.code})."
                    })
                }
                return body
            }
        } catch (e: IOException) {
            throw ApiFailure(0, "Không kết nối được máy chủ. Vui lòng kiểm tra mạng.")
        }
    }

    private fun request(path: String): Request.Builder {
        require(path.startsWith("/api/"))
        return Request.Builder().url(origin.resolve(path)!!).header("Accept", "application/json")
    }

    suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        execute(request(path).build())
    }

    suspend fun post(path: String, payload: Any = emptyMap<String, String>()): String =
        withContext(Dispatchers.IO) {
            execute(request("/api/auth/csrf").build())
            val token = jar.loadForRequest(origin).firstOrNull { it.name == "XSRF-TOKEN" }
                ?: throw ApiFailure(403, "Không nhận được mã xác thực yêu cầu.")
            val body = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
            execute(request(path).header("X-XSRF-TOKEN", token.value).post(body).build())
        }

    suspend fun put(path: String, payload: Any): String =
        withContext(Dispatchers.IO) {
            execute(request("/api/auth/csrf").build())
            val token = jar.loadForRequest(origin).firstOrNull { it.name == "XSRF-TOKEN" }
                ?: throw ApiFailure(403, "Không nhận được mã xác thực yêu cầu.")
            val body = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
            execute(request(path).header("X-XSRF-TOKEN", token.value).put(body).build())
        }

    suspend inline fun <reified T> read(path: String): T =
        gson.fromJson(get(path), T::class.java) ?: throw ApiFailure(0, "Dữ liệu trả về không hợp lệ.")

    fun close() {
        expired = {}
        client.dispatcher.cancelAll()
        jar.clear()
        client.connectionPool.evictAll()
    }
}

fun Throwable.userMessage() = (this as? ApiFailure)?.message ?: "Không đọc được dữ liệu. Vui lòng thử lại."
