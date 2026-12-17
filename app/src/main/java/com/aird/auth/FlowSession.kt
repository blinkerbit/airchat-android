package com.aird.auth

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cookie client for Authentik's flow executor. It never sends the app's bearer token:
 * BearerInterceptor treats /if/flow/ as a rejected sign-in and would expire the session.
 */
internal object FlowSession {
    private const val KEY = "authentik_flow_cookies"
    private val jsonType = "application/json".toMediaType()
    private val jar = MemoryJar()
    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(jar)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    var postUrl: String = ""

    fun prepare(context: Context, fresh: Boolean) {
        if (fresh) {
            jar.clear()
            return
        }
        jar.clear()
        val raw = TokenVault.open(prefs(context).getString(KEY, null)) ?: return
        jar.restore(raw)
    }

    fun persist(context: Context) {
        val raw = jar.export()
        val sealed = if (raw.isBlank()) "" else TokenVault.seal(raw)
        prefs(context).edit().putString(KEY, sealed).apply()
    }

    fun clear(context: Context) {
        jar.clear()
        postUrl = ""
        prefs(context).edit().remove(KEY).apply()
    }

    fun open(url: String, stopNonAppRedirect: Boolean = false): Challenge = drive(url, "GET", null, stopNonAppRedirect)

    fun submit(body: JSONObject, stopNonAppRedirect: Boolean = false): Challenge {
        val url = postUrl.ifBlank { return Challenge.Failed("Sign-in did not finish.") }
        return drive(url, "POST", body, stopNonAppRedirect)
    }

    private fun drive(start: String, method: String, payload: JSONObject?, stopNonAppRedirect: Boolean): Challenge {
        var url = start
        var verb = method
        var body = payload
        var switchedToExecutor = false
        var acceptedCredential = false
        repeat(12) {
            if (url.startsWith("com.aird:")) return Challenge.AppRedirect(url)
            val response = execute(url, verb, body) ?: return Challenge.Failed(
                if (stopNonAppRedirect) "Passkey setup did not finish." else "Could not reach the server. Check your connection.",
            )
            if (response.code in 300..399) {
                val loc = response.location ?: return unfinished(stopNonAppRedirect)
                url = resolve(response.url, loc)
                if (stopNonAppRedirect && !url.startsWith("com.aird:")) {
                    enrollmentBounce(url)?.let { return it }
                }
                verb = "GET"
                body = null
                switchedToExecutor = false
                return@repeat
            }
            val json = response.json
            if (json == null) {
                val next = executorFor(response.url)
                if (next != null && !switchedToExecutor) {
                    switchedToExecutor = true
                    url = next
                    verb = "GET"
                    body = null
                    return@repeat
                }
                return unfinished(stopNonAppRedirect)
            }
            if (json.has("response_errors") && json.optString("component").isEmpty()) {
                return Challenge.Rejected(errorText(json) ?: unfinished(stopNonAppRedirect).message)
            }
            val component = json.optString("component")
            val postedRegistration = verb == "POST" && body?.optJSONObject("response") != null
            if (postedRegistration && response.code in 200..299 && errorText(json) == null &&
                component.isNotEmpty() && component != "ak-stage-authenticator-webauthn"
            ) {
                acceptedCredential = true
            }
            if (stopNonAppRedirect) {
                enrollmentStage(component)?.let { return it }
            }
            if (component == "xak-flow-redirect") {
                val to = json.optString("to")
                if (to.isBlank()) return unfinished(stopNonAppRedirect)
                val next = resolve(response.url, to)
                if (stopNonAppRedirect && !next.startsWith("com.aird:")) {
                    return enrollmentRedirect(next, acceptedCredential)
                }
                url = next
                verb = "GET"
                body = null
                switchedToExecutor = false
                return@repeat
            }
            if (component.isEmpty()) return unfinished(stopNonAppRedirect)
            postUrl = executorFor(response.url) ?: response.url
            return Challenge.Stage(component, json)
        }
        return unfinished(stopNonAppRedirect)
    }

    /** Passkey setup only succeeds after this request created a credential and the flow left the executor. */
    private fun enrollmentRedirect(next: String, acceptedCredential: Boolean): Challenge {
        enrollmentBounce(next)?.let { return it }
        if (!acceptedCredential || isFlowTarget(next)) return Challenge.Failed("Passkey was not saved.")
        return Challenge.Done
    }

    private fun enrollmentBounce(url: String): Challenge.Failed? = when {
        isLoginTarget(url) -> Challenge.Failed("Sign in again to add a passkey.")
        isErrorTarget(url) -> Challenge.Failed("Passkey setup did not finish.")
        else -> null
    }

    private fun enrollmentStage(component: String): Challenge.Failed? = when (component) {
        "ak-stage-identification",
        "ak-stage-password",
        "ak-stage-authenticator-validate",
        "ak-stage-user-login",
        -> Challenge.Failed("Sign in again to add a passkey.")
        "ak-stage-access-denied" -> Challenge.Failed("Passkey setup did not finish.")
        else -> null
    }

    private fun unfinished(enrolling: Boolean): Challenge.Failed =
        Challenge.Failed(if (enrolling) "Passkey setup did not finish." else "Sign-in did not finish.")

    private fun isLoginTarget(url: String): Boolean {
        val path = targetPath(url)
        if (path.startsWith("/application/o/authorize")) return true
        if (!isFlowTarget(url)) return false
        return path.contains("authentication") || path.contains("invalidation") || path.contains("recovery")
    }

    private fun isErrorTarget(url: String): Boolean {
        val http = url.toHttpUrlOrNull()
        val path = targetPath(url)
        val query = http?.query?.lowercase().orEmpty()
        return path.contains("/error") || path.endsWith("/404") || query.contains("error=")
    }

    private fun isFlowTarget(url: String): Boolean {
        val path = targetPath(url)
        return path.contains("/if/flow/") || path.contains("/flows/") || path.contains("/flows/executor/")
    }

    private fun targetPath(url: String): String =
        url.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty().ifBlank { url.lowercase() }

    private fun execute(url: String, method: String, body: JSONObject?): HttpResult? {
        val http = url.toHttpUrlOrNull() ?: return null
        val builder = Request.Builder().url(http).header("Accept", "application/json")
        csrf()?.let { builder.header("X-Authentik-CSRF", it) }
        if (method == "POST") {
            builder.post((body ?: JSONObject()).toString().toRequestBody(jsonType))
        }
        return try {
            client.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                HttpResult(
                    code = response.code,
                    url = response.request.url.toString(),
                    location = response.header("Location"),
                    json = text.trim().let { if (it.startsWith("{")) runCatching { JSONObject(it) }.getOrNull() else null },
                )
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun csrf(): String? =
        jar.value("authentik_csrf")
            ?: jar.value("csrftoken")
            ?: jar.value("_xsrf")
            ?: jar.value("XSRF-TOKEN")

    private fun executorFor(raw: String): String? {
        val http = raw.toHttpUrlOrNull() ?: return null
        val segments = http.pathSegments.filter { it.isNotEmpty() }
        val slug = when {
            segments.size >= 3 && segments[0] == "if" && segments[1] == "flow" -> segments[2]
            segments.size >= 5 && segments[0] == "api" && segments[1] == "v3" && segments[2] == "flows" && segments[3] == "executor" -> segments[4]
            else -> return null
        }
        return http.newBuilder().encodedPath("/api/v3/flows/executor/$slug/").build().toString()
    }

    private fun resolve(base: String, location: String): String {
        if (location.startsWith("com.aird:")) return location
        val root = base.toHttpUrlOrNull() ?: return location
        return root.resolve(location)?.toString() ?: location
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("aird_signin", Context.MODE_PRIVATE)

    private data class HttpResult(val code: Int, val url: String, val location: String?, val json: JSONObject?)

    private class MemoryJar : CookieJar {
        private val items = mutableListOf<Stored>()

        fun clear() = items.clear()

        fun value(name: String): String? = items.lastOrNull { it.name == name }?.value

        fun export(): String {
            val array = JSONArray()
            items.forEach { cookie ->
                array.put(
                    JSONObject()
                        .put("name", cookie.name)
                        .put("value", cookie.value)
                        .put("domain", cookie.domain)
                        .put("path", cookie.path)
                        .put("expires", cookie.expiresAt)
                        .put("secure", cookie.secure)
                        .put("httpOnly", cookie.httpOnly)
                        .put("hostOnly", cookie.hostOnly),
                )
            }
            return array.toString()
        }

        fun restore(raw: String) {
            val array = runCatching { JSONArray(raw) }.getOrNull() ?: return
            val manager = try { android.webkit.CookieManager.getInstance() } catch (_: Exception) { null }
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name")
                if (name.isBlank()) continue
                val stored = Stored(
                    name = name,
                    value = item.optString("value"),
                    domain = item.optString("domain"),
                    path = item.optString("path").ifBlank { "/" },
                    expiresAt = item.optLong("expires", Long.MAX_VALUE),
                    secure = item.optBoolean("secure"),
                    httpOnly = item.optBoolean("httpOnly"),
                    hostOnly = item.optBoolean("hostOnly"),
                )
                items.add(stored)
                stored.toCookie()?.let { cookie ->
                    val scheme = if (cookie.secure) "https" else "http"
                    manager?.setCookie("$scheme://${cookie.domain}", cookie.toString())
                }
            }
            manager?.flush()
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val manager = try { android.webkit.CookieManager.getInstance() } catch (_: Exception) { null }
            val httpScheme = if (url.scheme == "wss" || url.scheme == "https") "https" else "http"
            val httpUrl = url.newBuilder().scheme(httpScheme).build().toString()
            cookies.forEach { cookie ->
                items.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                val dead = cookie.persistent && cookie.expiresAt <= System.currentTimeMillis()
                if (!dead) {
                    items.add(
                        Stored(
                            name = cookie.name,
                            value = cookie.value,
                            domain = cookie.domain,
                            path = cookie.path,
                            expiresAt = if (cookie.persistent) cookie.expiresAt else Long.MAX_VALUE,
                            secure = cookie.secure,
                            httpOnly = cookie.httpOnly,
                            hostOnly = cookie.hostOnly,
                        ),
                    )
                    manager?.setCookie(httpUrl, cookie.toString())
                }
            }
            manager?.flush()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            items.mapNotNull { it.toCookie() }.filter { it.matches(url) }
    }

    private data class Stored(
        val name: String,
        val value: String,
        val domain: String,
        val path: String,
        val expiresAt: Long,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
    ) {
        fun toCookie(): Cookie? = try {
            val builder = Cookie.Builder().name(name).value(value).path(path.ifBlank { "/" })
            if (expiresAt != Long.MAX_VALUE) builder.expiresAt(expiresAt)
            if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
            if (secure) builder.secure()
            if (httpOnly) builder.httpOnly()
            builder.build()
        } catch (_: Exception) {
            null
        }
    }
}

internal sealed interface Challenge {
    data class Stage(val component: String, val body: JSONObject) : Challenge
    data class AppRedirect(val uri: String) : Challenge
    data class Rejected(val message: String) : Challenge
    data class Failed(val message: String) : Challenge
    data object Done : Challenge
}

internal fun errorText(json: JSONObject): String? {
    val errors = json.optJSONObject("response_errors") ?: return null
    val keys = errors.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val arr = errors.optJSONArray(key)
        if (arr != null && arr.length() > 0) {
            val obj = arr.optJSONObject(0)
            val text = obj?.optString("string")?.ifBlank { obj.optString("message") }.orEmpty()
            if (text.isNotBlank()) return text
        }
        val str = errors.optString(key)
        if (str.isNotBlank() && !str.startsWith("{")) return str
    }
    return null
}

internal fun passkeyRequest(stage: JSONObject): String? {
    val registration = stage.optJSONObject("registration")
    if (registration != null) return publicKeyJson(registration)
    val devices = stage.optJSONArray("device_challenges") ?: return null
    for (i in 0 until devices.length()) {
        val device = devices.optJSONObject(i) ?: continue
        if (device.optString("device_class") != "webauthn") continue
        val raw = when (val challenge = device.opt("challenge")) {
            is JSONObject -> challenge
            is String -> runCatching { JSONObject(challenge) }.getOrNull()
            else -> null
        } ?: continue
        return publicKeyJson(raw)
    }
    return null
}

internal fun hasAuthenticatorCode(stage: JSONObject): Boolean {
    val devices = stage.optJSONArray("device_challenges") ?: return false
    for (i in 0 until devices.length()) {
        val kind = devices.optJSONObject(i)?.optString("device_class").orEmpty()
        if (kind == "totp" || kind == "static") return true
    }
    return false
}

private fun publicKeyJson(raw: JSONObject): String {
    val key = raw.optJSONObject("publicKey") ?: raw
    return key.toString()
}
