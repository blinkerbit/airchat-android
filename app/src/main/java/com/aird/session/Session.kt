package com.aird.session

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import com.aird.AirdConnectionService
import com.aird.ServerStore
import com.aird.auth.AuthFlow
import com.aird.chat.data.ChatE2E
import com.aird.chat.data.ChatNotifier
import com.aird.chat.data.ChatRepository
import com.aird.chat.data.UnreadBadge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

object Session {
    private val _signedIn = MutableStateFlow(false)
    val signedIn: StateFlow<Boolean> = _signedIn

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username

    private const val PREFS = "aird_session"

    /** What the server said about this phone's session. */
    private enum class Check {
        SignedIn,

        /** Aird refused the session (401 or 403). */
        Refused,

        /** Aird answered, but without a user. */
        NoUser,

        /** No answer, or a server error: keep what we have. */
        Unreachable,
    }

    /**
     * Signs in from the last confirmed session so the app opens instantly and works offline.
     * [probe] confirms it with the server and signs out if the cookie is no longer valid.
     */
    fun restore(context: Context): Boolean {
        if (_signedIn.value) return true
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val user = prefs.getString("user", null).orEmpty()
        val server = prefs.getString("server", null).orEmpty()
        if (user.isEmpty() || server != ServerStore.get(context)) return false
        val cookie = try {
            CookieManager.getInstance().getCookie(server)
        } catch (_: Exception) {
            null
        }
        if (cookie.isNullOrBlank()) return false
        _username.value = user
        _signedIn.value = true
        return true
    }

    suspend fun probe(context: Context): Boolean {
        AuthFlow.remember(context)
        var result = check(context)
        if ((result == Check.Refused || result == Check.NoUser) && AuthFlow.hasTokens(context)) {
            // Signed in to Authentik, but Aird's own session is missing or has ended.
            // Aird's /login turns the token into Aird's session cookies.
            result = try {
                AirdHttp.get(context, "/login?next=%2Fchat")
                check(context)
            } catch (_: Exception) {
                Check.Unreachable
            }
            // Aird still will not open this account: drop the browser sign-in too,
            // so the next sign-in can pick another account.
            if ((result == Check.Refused || result == Check.NoUser) && AuthFlow.hasTokens(context)) {
                AuthFlow.signOut(context)
            }
        }
        when (result) {
            Check.SignedIn -> return true
            Check.Unreachable -> Unit
            Check.Refused -> end(context)
            Check.NoUser -> if (_signedIn.value) end(context) else _signedIn.value = false
        }
        return false
    }

    private suspend fun check(context: Context): Check {
        val response = try {
            AirdHttp.get(context, "/api/chat/conversations")
        } catch (_: Exception) {
            return Check.Unreachable
        }
        if (!response.ok) {
            return if (response.code == 401 || response.code == 403) Check.Refused else Check.Unreachable
        }
        val list = response.json().optJSONArray("conversations")
        var name = ""
        if (list != null && list.length() > 0) {
            name = list.optJSONObject(0)?.optString("_me").orEmpty()
        }
        if (name.isEmpty()) name = usernameFromChatPage(context) ?: return Check.Unreachable
        if (name.isEmpty()) return Check.NoUser
        if (_username.value.isNotEmpty() && !_username.value.equals(name, ignoreCase = false)) {
            ChatRepository.clear()
        }
        _username.value = name
        _signedIn.value = true
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("user", name)
            .putString("server", ServerStore.get(context))
            .apply()
        return Check.SignedIn
    }

    /** Sign out on purpose: also revokes the browser sign-in, and the next sign-in asks for the account. */
    fun signOut(context: Context) {
        AuthFlow.signOut(context)
        end(context)
    }

    /** The server stopped accepting this phone's sign-in. Called from network threads. */
    fun expire(context: Context) {
        _signedIn.value = false
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post { end(app) }
    }

    /** Forgets this phone's Aird session and what belongs to it. */
    private fun end(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        UnreadBadge.apply(context, 0)
        ChatNotifier.forget(context)
        com.aird.AppLock.onSignedOut()
        ChatRepository.clear()
        ChatE2E.clear()
        PasskeyDevice.resetSession()
        AirdSocket.stop()
        AirdConnectionService.stop(context)
        _signedIn.value = false
        _username.value = ""
    }

    /** Null when the server could not be reached; empty when it answered without a user. */
    private suspend fun usernameFromChatPage(context: Context): String? {
        val response = try {
            AirdHttp.get(context, "/chat")
        } catch (_: Exception) {
            return null
        }
        if (response.code == 0 || response.code >= 500) return null
        val match = Regex("""window\.__AIRD_CHAT_USER__\s*=\s*("(?:\\.|[^"])*")""").find(response.body) ?: return ""
        return try {
            JSONObject("{\"u\":${match.groupValues[1]}}").getString("u")
        } catch (_: Exception) {
            ""
        }
    }

    fun server(context: Context): String = ServerStore.get(context)
}
