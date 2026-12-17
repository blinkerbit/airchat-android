package com.aird.auth

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.aird.ServerStore
import com.aird.model.SignInStep
import com.aird.session.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Where the browser sign-in has got to, for the sign-in screen. */
sealed interface SignInState {
    data object Idle : SignInState
    data object Opening : SignInState
    data object Waiting : SignInState
    data object Finishing : SignInState
    data class Failed(val message: String) : SignInState
}

/** The server's sign-in addresses, read from its OpenID configuration. */
data class Endpoints(val authorize: String, val token: String, val revoke: String) {
    fun toJson(): String = JSONObject()
        .put("authorize", authorize)
        .put("token", token)
        .put("revoke", revoke)
        .toString()

    companion object {
        fun fromJson(raw: String?): Endpoints? {
            if (raw.isNullOrBlank()) return null
            return try {
                val json = JSONObject(raw)
                val authorize = json.optString("authorize")
                val token = json.optString("token")
                if (authorize.isBlank() || token.isBlank()) null else Endpoints(authorize, token, json.optString("revoke"))
            } catch (_: Exception) {
                null
            }
        }
    }
}

private data class Tokens(
    val server: String,
    val access: String,
    val refresh: String,
    val expiresAt: Long,
    val endpoints: Endpoints,
)

private sealed interface Discovery {
    data class Found(val endpoints: Endpoints) : Discovery
    data object Missing : Discovery
    data object Unreachable : Discovery
}

/**
 * Browser sign-in: Custom Tabs and the OAuth code flow with PKCE, against the server's Authentik.
 *
 * Passkeys and saved passwords work in the browser, which they do not in a WebView.
 * Every request then carries the access token; the Authentik proxy in front of Aird
 * accepts it, and Aird's /login turns it into Aird's own session cookies.
 */
object AuthFlow {
    private const val PREFS = "aird_signin"
    private const val KEY_SERVER = "server"
    private const val KEY_ACCESS = "access"
    private const val KEY_REFRESH = "refresh"
    private const val KEY_EXPIRES = "expires_at"
    private const val KEY_ENDPOINTS = "endpoints"
    private const val KEY_FORCE_LOGIN = "force_login"
    private const val KEY_PENDING_SERVER = "pending_server"
    private const val KEY_PENDING_STATE = "pending_state"
    private const val KEY_PENDING_VERIFIER = "pending_verifier"
    private const val KEY_PENDING_ENDPOINTS = "pending_endpoints"
    private const val KEY_PENDING_AT = "pending_at"
    private const val PENDING_MAX_AGE_MS = 15 * 60_000L
    private const val REFRESH_EARLY_MS = 60_000L
    private const val AUTH_FAILED = "Failed to authenticate."

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cached: Tokens? = null

    @Volatile
    private var loaded = false

    private val _state = MutableStateFlow<SignInState>(SignInState.Idle)
    val state: StateFlow<SignInState> = _state
    private val _step = MutableStateFlow<SignInStep?>(null)
    val step: StateFlow<SignInStep?> = _step
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private val _enrolling = MutableStateFlow(false)
    val enrolling: StateFlow<Boolean> = _enrolling
    private val _notice = MutableStateFlow("")
    val notice: StateFlow<String> = _notice
    private var autoPosted = false
    /** Password from the combined submit, used only if Authentik still returns a password stage. */
    private var pendingPassword: String? = null
    private var passwordAutoPosted = false

    /** No cookies and no token interceptor: only for talking to Authentik itself. */
    private val plain: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun remember(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    /** True when this phone holds a sign-in for the current server. */
    fun hasTokens(context: Context): Boolean {
        remember(context)
        val current = tokens(context) ?: return false
        return sameHost(current.server, ServerStore.get(context))
    }

    /**
     * Starts Authentik's flow in the app. Returns false when the server has no app sign-in.
     */
    suspend fun begin(activity: Context, server: String): Boolean {
        remember(activity)
        autoPosted = false
        pendingPassword = null
        passwordAutoPosted = false
        _enrolling.value = false
        _notice.value = ""
        _busy.value = true
        _state.value = SignInState.Opening
        val endpoints = when (val found = discover(server)) {
            is Discovery.Found -> found.endpoints
            Discovery.Missing -> {
                _busy.value = false
                _state.value = SignInState.Idle
                _step.value = null
                return false
            }
            Discovery.Unreachable -> {
                _busy.value = false
                fail("Could not reach $server. Check the address and your connection.")
                return true
            }
        }
        val verifier = Pkce.newVerifier()
        val state = Pkce.newState()
        val prefs = prefs(activity)
        prefs.edit()
            .putString(KEY_PENDING_SERVER, server)
            .putString(KEY_PENDING_STATE, state)
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_ENDPOINTS, endpoints.toJson())
            .putLong(KEY_PENDING_AT, System.currentTimeMillis())
            .apply()
        val url = AuthUrls.authorize(
            endpoints.authorize,
            state,
            Pkce.challenge(verifier),
            forceLogin = prefs.getBoolean(KEY_FORCE_LOGIN, false),
        )
        FlowSession.prepare(activity, fresh = true)
        val challenge = withContext(Dispatchers.IO) { FlowSession.open(url) }
        _busy.value = false
        _state.value = SignInState.Waiting
        show(activity, challenge)
        return true
    }

    suspend fun beginEnrollment(context: Context) {
        remember(context)
        autoPosted = false
        pendingPassword = null
        passwordAutoPosted = false
        _enrolling.value = true
        _notice.value = ""
        _busy.value = true
        FlowSession.prepare(context, fresh = false)
        val server = ServerStore.get(context).trimEnd('/')
        val url = "$server/api/v3/flows/executor/default-authenticator-webauthn-setup/"
        val challenge = withContext(Dispatchers.IO) { FlowSession.open(url, stopNonAppRedirect = true) }
        _busy.value = false
        show(context, challenge)
    }

    fun cancelEnrollment() {
        pendingPassword = null
        passwordAutoPosted = false
        _enrolling.value = false
        _step.value = null
        _notice.value = ""
        _busy.value = false
    }

    /** One identification request carrying the username and password together. */
    suspend fun submitCredentials(context: Context, uid: String, password: String) {
        val name = uid.trim()
        if (name.isEmpty()) {
            _notice.value = "Enter a username."
            return
        }
        if (password.isEmpty()) {
            _notice.value = "Enter a password."
            return
        }
        pendingPassword = password
        passwordAutoPosted = false
        submit(context, JSONObject().put("uid_field", name).put("password", password))
    }

    suspend fun submitPassword(context: Context, password: String) {
        submit(context, JSONObject().put("password", password))
    }

    suspend fun submitCode(context: Context, code: String) {
        submit(context, JSONObject().put("code", code.trim()))
    }

    fun useCodeInstead() {
        val current = _step.value as? SignInStep.Passkey ?: return
        if (current.allowCode) _step.value = SignInStep.Code
    }

    suspend fun submitPasskey(activity: Activity) {
        val current = _step.value as? SignInStep.Passkey ?: return
        _busy.value = true
        _notice.value = ""
        val json = try {
            withContext(Dispatchers.Main) {
                val manager = CredentialManager.create(activity)
                if (current.create) {
                    val response = manager.createCredential(activity, CreatePublicKeyCredentialRequest(current.requestJson))
                    (response as CreatePublicKeyCredentialResponse).registrationResponseJson
                } else {
                    val result = manager.getCredential(
                        activity,
                        GetCredentialRequest(listOf(GetPublicKeyCredentialOption(current.requestJson))),
                    )
                    (result.credential as PublicKeyCredential).authenticationResponseJson
                }
            }
        } catch (_: GetCredentialCancellationException) {
            _busy.value = false
            _notice.value = "Passkey was cancelled."
            return
        } catch (_: CreateCredentialCancellationException) {
            _busy.value = false
            _notice.value = "Passkey was cancelled."
            return
        } catch (_: Exception) {
            _busy.value = false
            _notice.value = "This device could not use a passkey."
            return
        }
        if (json.isBlank()) {
            _busy.value = false
            _notice.value = "Passkey was cancelled."
            return
        }
        val parsed = try {
            JSONObject(json)
        } catch (_: Exception) {
            _busy.value = false
            _notice.value = "Passkey was not accepted."
            return
        }
        val body = if (current.create) JSONObject().put("response", parsed) else JSONObject().put("webauthn", parsed)
        submit(activity, body)
    }

    private suspend fun submit(context: Context, body: JSONObject) {
        remember(context)
        _busy.value = true
        _notice.value = ""
        val challenge = withContext(Dispatchers.IO) {
            FlowSession.submit(body, stopNonAppRedirect = _enrolling.value)
        }
        if (challenge is Challenge.Stage &&
            challenge.component == "ak-stage-password" &&
            !passwordAutoPosted &&
            !pendingPassword.isNullOrEmpty() &&
            errorText(challenge.body).isNullOrBlank()
        ) {
            val saved = pendingPassword.orEmpty()
            pendingPassword = null
            passwordAutoPosted = true
            submit(context, JSONObject().put("password", saved))
            return
        }
        _busy.value = false
        when (challenge) {
            is Challenge.Rejected -> _notice.value = credentialNotice(challenge.message)
            else -> show(context, challenge)
        }
    }

    private fun show(context: Context, challenge: Challenge) {
        when (challenge) {
            is Challenge.Failed -> {
                if (_enrolling.value) _notice.value = challenge.message
                fail(challenge.message)
            }
            is Challenge.Rejected -> _notice.value = credentialNotice(challenge.message)
            is Challenge.Done -> {
                pendingPassword = null
                passwordAutoPosted = false
                FlowSession.persist(context)
                _enrolling.value = false
                _step.value = null
                _notice.value = "Passkey saved."
                _busy.value = false
            }
            is Challenge.AppRedirect -> {
                pendingPassword = null
                passwordAutoPosted = false
                _step.value = SignInStep.Redirect(Uri.parse(challenge.uri).getQueryParameter("code").orEmpty())
                onRedirect(context, Uri.parse(challenge.uri))
            }
            is Challenge.Stage -> {
                if (challenge.component == "ak-stage-user-login" && !autoPosted) {
                    autoPosted = true
                    pendingPassword = null
                    passwordAutoPosted = false
                    scope.launch { submit(context, JSONObject()) }
                    return
                }
                autoPosted = false
                val fieldError = errorText(challenge.body)
                val credentials = challenge.component == "ak-stage-identification" || challenge.component == "ak-stage-password"
                if (!fieldError.isNullOrBlank()) {
                    _notice.value = if (credentials) AUTH_FAILED else fieldError
                } else if (challenge.component == "ak-stage-password" && passwordAutoPosted) {
                    _notice.value = AUTH_FAILED
                }
                val suppressPasswordForm = passwordAutoPosted
                _step.value = when (challenge.component) {
                    "ak-stage-identification" -> SignInStep.Identify
                    "ak-stage-password" -> if (suppressPasswordForm) SignInStep.Identify else SignInStep.Password
                    "ak-stage-authenticator-validate" -> {
                        val request = passkeyRequest(challenge.body)
                        when {
                            request != null -> SignInStep.Passkey(request, create = false, allowCode = hasAuthenticatorCode(challenge.body))
                            hasAuthenticatorCode(challenge.body) -> SignInStep.Code
                            else -> SignInStep.Failed("This sign-in step is not available in the app.")
                        }
                    }
                    "ak-stage-authenticator-webauthn" -> {
                        val request = passkeyRequest(challenge.body)
                        if (request == null) SignInStep.Failed("Passkey setup did not start.")
                        else SignInStep.Passkey(request, create = true)
                    }
                    else -> SignInStep.Failed("This sign-in step is not available in the app.")
                }
                pendingPassword = null
                if (challenge.component != "ak-stage-password") passwordAutoPosted = false
                if (_step.value is SignInStep.Failed) {
                    _state.value = SignInState.Failed((_step.value as SignInStep.Failed).message)
                }
            }
        }
    }

    /** One message for a bad username/password pair. Never says whether the account exists. */
    private fun credentialNotice(message: String): String {
        if (_step.value == SignInStep.Identify || _step.value == SignInStep.Password || passwordAutoPosted) {
            return AUTH_FAILED
        }
        val bare = message.trim().trimEnd('.')
        val leaks = bare.equals("Failed to authenticate", ignoreCase = true) ||
            bare.equals("Invalid password", ignoreCase = true) ||
            message.contains("no account", ignoreCase = true) ||
            message.contains("account matches", ignoreCase = true) ||
            message.contains("does not exist", ignoreCase = true) ||
            message.contains("doesn't exist", ignoreCase = true) ||
            message.contains("unknown user", ignoreCase = true) ||
            message.contains("user not found", ignoreCase = true)
        return if (leaks) AUTH_FAILED else message
    }

    private fun fail(message: String) {
        pendingPassword = null
        passwordAutoPosted = false
        _state.value = SignInState.Failed(message)
        _step.value = SignInStep.Failed(message)
        _busy.value = false
    }

    /** The app is in front again. If the browser was closed before signing in, say so. */
    fun returnedToApp() = Unit

    fun clearMessage() {
        if (_state.value is SignInState.Failed) _state.value = SignInState.Idle
        _notice.value = ""
    }

    /** The browser's answer, handed over by [OAuthRedirectActivity]. */
    fun onRedirect(context: Context, uri: Uri) {
        remember(context)
        if (uri.toString().startsWith(AuthUrls.SIGNED_OUT_URI)) return
        val prefs = prefs(context)
        val expected = prefs.getString(KEY_PENDING_STATE, null).orEmpty()
        // Only the answer to the sign-in this app started counts. Any other
        // com.aird: link (a web page can open one) is ignored and changes nothing.
        if (expected.isEmpty() || uri.getQueryParameter("state") != expected) return
        val verifier = prefs.getString(KEY_PENDING_VERIFIER, null).orEmpty()
        val server = prefs.getString(KEY_PENDING_SERVER, null).orEmpty()
        val endpoints = Endpoints.fromJson(prefs.getString(KEY_PENDING_ENDPOINTS, null))
        val age = System.currentTimeMillis() - prefs.getLong(KEY_PENDING_AT, 0L)
        clearPending(context)
        if (verifier.isEmpty() || server.isEmpty() || endpoints == null || age !in 0..PENDING_MAX_AGE_MS) {
            _state.value = SignInState.Failed("That sign-in took too long. Tap Try again.")
            return
        }
        val error = uri.getQueryParameter("error").orEmpty()
        if (error.isNotEmpty()) {
            _state.value = SignInState.Failed(
                if (error == "access_denied") "This account cannot use Aird. Ask your Aird admin."
                else "Sign-in did not finish. Tap Try again.",
            )
            return
        }
        val code = uri.getQueryParameter("code").orEmpty()
        if (code.isEmpty()) {
            _state.value = SignInState.Failed("Sign-in did not finish. Tap Try again.")
            return
        }
        _state.value = SignInState.Finishing
        val app = context.applicationContext
        scope.launch { finish(app, server, endpoints, code, verifier) }
    }

    private suspend fun finish(context: Context, server: String, endpoints: Endpoints, code: String, verifier: String) {
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", AuthUrls.REDIRECT_URI)
            .add("client_id", AuthUrls.CLIENT_ID)
            .add("code_verifier", verifier)
            .build()
        val json = postForm(endpoints.token, body)
        val access = json?.optString("access_token").orEmpty()
        if (json == null || access.isEmpty()) {
            _state.value = SignInState.Failed("Could not finish signing in. Check your connection and tap Try again.")
            return
        }
        saveTokens(context, Tokens(server, access, json.optString("refresh_token"), expiry(json), endpoints))
        prefs(context).edit().putBoolean(KEY_FORCE_LOGIN, false).apply()
        FlowSession.persist(context)
        ServerStore.set(context, server)
        if (Session.probe(context)) {
            _state.value = SignInState.Idle
            _step.value = null
            _enrolling.value = false
            _busy.value = false
            return
        }
        // Authentik let this account in, but Aird did not open a session for it.
        clearTokens(context)
        prefs(context).edit().putBoolean(KEY_FORCE_LOGIN, true).apply()
        _state.value = SignInState.Failed("You signed in, but Aird did not open your account. Ask your Aird admin to check your access.")
    }

    /** A usable access token for [url], renewed when it is about to run out; null if this phone has none for that server. */
    internal fun tokenFor(url: HttpUrl): String? {
        val context = appContext ?: return null
        val current = tokens(context) ?: return null
        if (!sameHost(current.server, url)) return null
        if (System.currentTimeMillis() < current.expiresAt - REFRESH_EARLY_MS) return current.access
        refreshBlocking(context, current)?.let { return it.access }
        return current.access.takeIf { System.currentTimeMillis() < current.expiresAt }
    }

    /** The proxy turned [rejected] down. Returns a new token, or null when signing in again is needed. */
    internal fun refreshAfterRejection(rejected: String): String? {
        val context = appContext ?: return null
        val current = tokens(context) ?: return null
        if (current.access != rejected) return current.access
        return refreshBlocking(context, current)?.access
    }

    /** The proxy keeps refusing this phone's sign-in: drop it and show the sign-in screen. */
    internal fun expire() {
        val context = appContext ?: return
        clearTokens(context)
        Session.expire(context)
    }

    /** Forget this phone's sign-in and ask Authentik to revoke it. The next sign-in asks for the account again. */
    fun signOut(context: Context) {
        remember(context)
        val current = tokens(context)
        clearTokens(context)
        clearPending(context)
        pendingPassword = null
        passwordAutoPosted = false
        FlowSession.clear(context)
        prefs(context).edit().putBoolean(KEY_FORCE_LOGIN, true).apply()
        _state.value = SignInState.Idle
        _step.value = null
        _enrolling.value = false
        _notice.value = ""
        val revoke = current?.endpoints?.revoke.orEmpty()
        if (current == null || revoke.isEmpty()) return
        scope.launch {
            for ((token, hint) in listOf(current.refresh to "refresh_token", current.access to "access_token")) {
                if (token.isEmpty()) continue
                val body = FormBody.Builder()
                    .add("token", token)
                    .add("token_type_hint", hint)
                    .add("client_id", AuthUrls.CLIENT_ID)
                    .build()
                postForm(revoke, body)
            }
        }
    }

    private fun refreshBlocking(context: Context, seen: Tokens): Tokens? {
        synchronized(lock) {
            val current = cached ?: return null
            if (current.access != seen.access) return current // another request renewed it already
            if (current.refresh.isEmpty()) return null
            val body = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", current.refresh)
                .add("client_id", AuthUrls.CLIENT_ID)
                .build()
            val request = try {
                Request.Builder().url(current.endpoints.token).header("Accept", "application/json").post(body).build()
            } catch (_: IllegalArgumentException) {
                return null
            }
            try {
                plain.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val json = parse(response)
                        val access = json.optString("access_token")
                        if (access.isNotEmpty()) {
                            val next = current.copy(
                                access = access,
                                // Authentik replaces the refresh token on every use: keep the new one.
                                refresh = json.optString("refresh_token").ifEmpty { current.refresh },
                                expiresAt = expiry(json),
                            )
                            saveTokens(context, next)
                            return next
                        }
                    }
                    if (response.code == 400 || response.code == 401) {
                        // The refresh token ran out or was revoked.
                        clearTokens(context)
                        Session.expire(context)
                    }
                    return null
                }
            } catch (_: IOException) {
                return null
            }
        }
    }

    private suspend fun discover(server: String): Discovery = withContext(Dispatchers.IO) {
        val request = try {
            Request.Builder().url(AuthUrls.discovery(server)).header("Accept", "application/json").build()
        } catch (_: IllegalArgumentException) {
            return@withContext Discovery.Missing
        }
        try {
            plain.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use Discovery.Missing
                val json = parse(response)
                val authorize = json.optString("authorization_endpoint")
                val token = json.optString("token_endpoint")
                if (!AuthUrls.endpointAllowed(server, authorize) || !AuthUrls.endpointAllowed(server, token)) {
                    return@use Discovery.Missing
                }
                val revoke = json.optString("revocation_endpoint")
                Discovery.Found(Endpoints(authorize, token, if (AuthUrls.endpointAllowed(server, revoke)) revoke else ""))
            }
        } catch (_: IOException) {
            Discovery.Unreachable
        }
    }

    /** POST a form to Authentik. The JSON answer, or null on a network error or a refusal. */
    private suspend fun postForm(url: String, body: FormBody): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).header("Accept", "application/json").post(body).build()
            plain.newCall(request).execute().use { response -> if (response.isSuccessful) parse(response) else null }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun tokens(context: Context): Tokens? {
        // Fast path without the lock, so the UI never waits behind a token renewal.
        if (loaded) return cached
        synchronized(lock) {
            if (!loaded) {
                cached = readTokens(context)
                loaded = true
            }
            return cached
        }
    }

    private fun readTokens(context: Context): Tokens? {
        val prefs = prefs(context)
        val server = prefs.getString(KEY_SERVER, null) ?: return null
        val access = TokenVault.open(prefs.getString(KEY_ACCESS, null)) ?: return null
        val endpoints = Endpoints.fromJson(prefs.getString(KEY_ENDPOINTS, null)) ?: return null
        val refresh = TokenVault.open(prefs.getString(KEY_REFRESH, null)).orEmpty()
        return Tokens(server, access, refresh, prefs.getLong(KEY_EXPIRES, 0L), endpoints)
    }

    private fun saveTokens(context: Context, tokens: Tokens) {
        synchronized(lock) {
            cached = tokens
            loaded = true
            // commit(), not apply(): a renewed refresh token must be on disk before the old one is gone.
            prefs(context).edit()
                .putString(KEY_SERVER, tokens.server)
                .putString(KEY_ACCESS, TokenVault.seal(tokens.access))
                .putString(KEY_REFRESH, TokenVault.seal(tokens.refresh))
                .putLong(KEY_EXPIRES, tokens.expiresAt)
                .putString(KEY_ENDPOINTS, tokens.endpoints.toJson())
                .commit()
        }
    }

    private fun clearTokens(context: Context) {
        synchronized(lock) {
            cached = null
            loaded = true
            prefs(context).edit()
                .remove(KEY_SERVER)
                .remove(KEY_ACCESS)
                .remove(KEY_REFRESH)
                .remove(KEY_EXPIRES)
                .remove(KEY_ENDPOINTS)
                .apply()
        }
    }

    private fun clearPending(context: Context) {
        prefs(context).edit()
            .remove(KEY_PENDING_SERVER)
            .remove(KEY_PENDING_STATE)
            .remove(KEY_PENDING_VERIFIER)
            .remove(KEY_PENDING_ENDPOINTS)
            .remove(KEY_PENDING_AT)
            .apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun parse(response: Response): JSONObject = try {
        val text = response.body.string()
        if (text.trim().startsWith("{")) JSONObject(text) else JSONObject()
    } catch (_: Exception) {
        JSONObject()
    }

    private fun expiry(json: JSONObject): Long =
        System.currentTimeMillis() + json.optLong("expires_in", 300L).coerceAtLeast(30L) * 1000L

    private fun sameHost(server: String, other: String): Boolean {
        val url = other.toHttpUrlOrNull() ?: return false
        return sameHost(server, url)
    }

    private fun sameHost(server: String, url: HttpUrl): Boolean {
        val host = server.toHttpUrlOrNull()?.host ?: return false
        return url.host.equals(host, ignoreCase = true)
    }
}
