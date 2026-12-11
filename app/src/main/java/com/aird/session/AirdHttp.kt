package com.aird.session

import android.webkit.CookieManager
import com.aird.ServerStore
import com.aird.auth.AuthFlow
import com.aird.auth.AuthUrls
import com.aird.security.HostPolicy
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.InputStream
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class AirdResponse(val code: Int, val body: String) {
    val ok: Boolean get() = code in 200..299
    fun json(): JSONObject = if (body.trim().startsWith("{")) JSONObject(body) else JSONObject()
}

class AirdHttpException(val code: Int, message: String) : Exception(message)

object AirdHttp {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val lock = Any()
    @Volatile private var http: OkHttpClient = baseBuilder().build()
    @Volatile private var uploads: OkHttpClient = uploadBuilder(http)

    val client: OkHttpClient get() = http

    /** Call once from [com.aird.AirdApp] so GETs share a 50 MB disk cache. */
    fun configure(context: Context) {
        synchronized(lock) {
            val cacheDir = java.io.File(context.applicationContext.cacheDir, "http")
            http = baseBuilder()
                .cache(okhttp3.Cache(cacheDir, 50L * 1024 * 1024))
                .build()
            uploads = uploadBuilder(http)
        }
    }

    private fun baseBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
        .cookieJar(AndroidCookieJar())
        .addInterceptor(BearerInterceptor())
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)

    private fun uploadBuilder(base: OkHttpClient): OkHttpClient = base.newBuilder()
        .writeTimeout(30, TimeUnit.MINUTES)
        .readTimeout(10, TimeUnit.MINUTES)
        .cache(null)
        .build()

    private val uploadClient: OkHttpClient get() = uploads

    suspend fun get(context: Context, path: String): AirdResponse = request(context, path, "GET", null)

    suspend fun send(context: Context, path: String, method: String, body: JSONObject): AirdResponse =
        request(context, path, method, body)

    suspend fun postForm(context: Context, path: String, fields: Map<String, String>): AirdResponse =
        withContext(Dispatchers.IO) {
            val url = open(context, path) ?: return@withContext blocked()
            CookieFlush.soon()
            val token = xsrf(ServerStore.get(context))
            val form = FormBody.Builder()
            if (token.isNotEmpty()) form.add("_xsrf", token)
            fields.forEach { (key, value) -> form.add(key, value) }
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("Origin", ServerStore.get(context))
            if (token.isNotEmpty()) builder.header("X-XSRFToken", token)
            builder.post(form.build())
            client.newCall(builder.build()).execute().use { response ->
                AirdResponse(response.code, response.body.string())
            }
        }

    suspend fun postStream(
        context: Context,
        path: String,
        length: Long,
        headers: Map<String, String>,
        open: () -> InputStream,
        onProgress: (Long) -> Unit,
        cancelled: () -> Boolean,
    ): AirdResponse = withContext(Dispatchers.IO) {
        sendBody(
            context,
            path,
            "POST",
            StreamBody(length, open, onProgress, cancelled),
            headers,
            cancelled,
        )
    }

    suspend fun putBytes(
        context: Context,
        path: String,
        bytes: ByteArray,
        headers: Map<String, String>,
        cancelled: () -> Boolean,
    ): AirdResponse = withContext(Dispatchers.IO) {
        sendBody(
            context,
            path,
            "PUT",
            bytes.toRequestBody("application/octet-stream".toMediaType()),
            headers,
            cancelled,
        )
    }

    private fun sendBody(
        context: Context,
        path: String,
        method: String,
        body: RequestBody,
        headers: Map<String, String>,
        cancelled: () -> Boolean,
    ): AirdResponse {
        if (cancelled()) return AirdResponse(0, "cancelled")
        val url = open(context, path) ?: return blocked()
        CookieFlush.soon()
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Origin", ServerStore.get(context))
        headers.forEach { (key, value) -> builder.header(key, value) }
        val token = xsrf(ServerStore.get(context))
        if (token.isNotEmpty()) builder.header("X-XSRFToken", token)
        builder.method(method, body)
        return uploadClient.newCall(builder.build()).execute().use { response ->
            AirdResponse(response.code, response.body.string())
        }
    }

    suspend fun postRaw(context: Context, path: String, file: File, headers: Map<String, String>): AirdResponse =
        withContext(Dispatchers.IO) {
            val url = open(context, path) ?: return@withContext blocked()
            CookieFlush.soon()
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "*/*")
                .header("Origin", ServerStore.get(context))
            headers.forEach { (key, value) -> builder.header(key, value) }
            val token = xsrf(ServerStore.get(context))
            if (token.isNotEmpty()) builder.header("X-XSRFToken", token)
            builder.post(file.asRequestBody("application/octet-stream".toMediaType()))
            uploadClient.newCall(builder.build()).execute().use { response ->
                AirdResponse(response.code, response.body.string())
            }
        }

    suspend fun upload(context: Context, path: String, body: RequestBody): AirdResponse =
        withContext(Dispatchers.IO) {
            val url = open(context, path) ?: return@withContext blocked()
            CookieFlush.soon()
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Origin", ServerStore.get(context))
                .post(body)
            val token = xsrf(ServerStore.get(context))
            if (token.isNotEmpty()) builder.header("X-XSRFToken", token)
            uploadClient.newCall(builder.build()).execute().use { response ->
                AirdResponse(response.code, response.body.string())
            }
        }

    suspend fun saveTo(
        context: Context,
        path: String,
        dest: File,
        jarOnly: Boolean = false,
        onProgress: (bytes: Long, total: Long) -> Unit = { _, _ -> },
    ): String = withContext(Dispatchers.IO) {
        val url = open(context, path) ?: error("Blocked URL")
        CookieFlush.soon()
        dest.parentFile?.mkdirs()
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "*/*")
            .header("Cache-Control", "no-cache")
            .header("Origin", ServerStore.get(context))
        if (!jarOnly) attachWebViewCookies(builder, context, url)
        try {
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) error("Could not open the file (${response.code})")
                val body = response.body
                val length = body.contentLength()
                val total = if (length >= 0) length else -1L
                var sent = 0L
                onProgress(sent, total)
                body.byteStream().use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            sent += n
                            onProgress(sent, total)
                        }
                    }
                }
                if (!dest.exists() || dest.length() == 0L) error("Empty file")
                response.header("Content-Type").orEmpty().substringBefore(';').trim()
            }
        } catch (err: Exception) {
            dest.delete()
            throw err
        }
    }

    internal fun attachWebViewCookies(builder: Request.Builder, context: Context, url: String) {
        val server = ServerStore.get(context)
        if (!HostPolicy.sameHost(server, url)) return
        val manager = CookieManager.getInstance()
        val cookie = manager.getCookie(url)?.takeIf { it.isNotBlank() }
            ?: manager.getCookie(server)?.takeIf { it.isNotBlank() }
        if (cookie != null) builder.header("Cookie", cookie)
    }

    private fun open(context: Context, path: String): String? {
        val server = ServerStore.get(context)
        if (!HostPolicy.isSafeRemoteUrl(server)) return null
        val url = absolute(context, path)
        if (!HostPolicy.isSafeRemoteUrl(url)) return null
        return url
    }

    private fun blocked() = AirdResponse(0, "blocked")

    private suspend fun request(context: Context, path: String, method: String, body: JSONObject?): AirdResponse =
        withContext(Dispatchers.IO) {
            val url = open(context, path) ?: return@withContext blocked()
            CookieFlush.soon()
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("Origin", ServerStore.get(context))
            val token = xsrf(ServerStore.get(context))
            if (token.isNotEmpty() && method != "GET") builder.header("X-XSRFToken", token)
            if (body == null) builder.method(method, if (method == "GET") null else "{}".toRequestBody(jsonType))
            else builder.method(method, body.toString().toRequestBody(jsonType))
            client.newCall(builder.build()).execute().use { response ->
                AirdResponse(response.code, response.body.string())
            }
        }

    fun absolute(context: Context, path: String): String {
        AuthFlow.remember(context)
        if (path.startsWith("http://", true) || path.startsWith("https://", true) || path.contains("://")) return path
        return ServerStore.get(context) + path
    }

    fun xsrf(server: String): String {
        val raw = CookieManager.getInstance().getCookie(server) ?: return ""
        val match = Regex("(?:^|; )_xsrf=([^;]*)").find(raw) ?: return ""
        return URLDecoder.decode(match.groupValues[1], "UTF-8").trim().trim('"')
    }
}

/**
 * Adds this phone's Authentik token, so the proxy in front of Aird lets the request through.
 * Requests without a token (no browser sign-in for that server) pass unchanged.
 */
private class BearerInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val token = if (original.header("Authorization") == null) AuthFlow.tokenFor(original.url) else null
        if (token == null) return chain.proceed(original)
        val response = chain.proceed(original.withBearer(token))
        if (!AuthUrls.isSignInPath(response.request.url.encodedPath)) return response
        // The proxy sent us to the sign-in page: renew the token once, then give up.
        val fresh = AuthFlow.refreshAfterRejection(token)
        if (fresh == null) {
            AuthFlow.expire()
            return response
        }
        if (original.body?.isOneShot() == true) return response
        response.close()
        val retry = chain.proceed(original.withBearer(fresh))
        if (AuthUrls.isSignInPath(retry.request.url.encodedPath)) AuthFlow.expire()
        return retry
    }
}

private fun Request.withBearer(token: String): Request =
    newBuilder().header("Authorization", "Bearer $token").build()

private class StreamBody(
    private val length: Long,
    private val open: () -> InputStream,
    private val onProgress: (Long) -> Unit,
    private val cancelled: () -> Boolean,
) : RequestBody() {
    override fun contentType() = "application/octet-stream".toMediaType()
    override fun contentLength() = length
    override fun writeTo(sink: BufferedSink) {
        open().use { input ->
            val buf = ByteArray(64 * 1024)
            var sent = 0L
            while (true) {
                if (cancelled()) throw java.io.IOException("cancelled")
                val n = input.read(buf)
                if (n < 0) break
                sink.write(buf, 0, n)
                sent += n
                onProgress(sent)
            }
        }
    }
}

private class AndroidCookieJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val manager = CookieManager.getInstance()
        val httpScheme = if (url.scheme == "wss" || url.scheme == "https") "https" else "http"
        val httpUrl = url.newBuilder().scheme(httpScheme).build().toString()
        cookies.forEach { manager.setCookie(httpUrl, it.toString()) }
        manager.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val manager = CookieManager.getInstance()
        val httpScheme = if (url.scheme == "wss" || url.scheme == "https") "https" else "http"
        val httpUrl = url.newBuilder().scheme(httpScheme).build()
        val hostUrl = "$httpScheme://${url.host}"
        val header = manager.getCookie(httpUrl.toString())
            ?: manager.getCookie(hostUrl)
            ?: manager.getCookie(url.toString())
            ?: return emptyList()
        return header.split(';').mapNotNull { part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty() || trimmed.contains('=').not()) return@mapNotNull null
            val name = trimmed.substringBefore('=').trim()
            if (name.equals("Path", true) || name.equals("Expires", true) || name.equals("Max-Age", true)) {
                return@mapNotNull null
            }
            Cookie.parse(httpUrl, trimmed)
        }
    }
}
