package com.aird.session

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.SignalAllAcceptedCredentialIdsRequest
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.aird.ServerStore
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

suspend fun registerDevicePasskey(context: Context): String {
    val server = Uri.parse(ServerStore.get(context))
    val host = server.host.orEmpty()
    val ip = host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) || host.contains(':')
    if (!server.scheme.equals("https", true) || host.isEmpty() || ip) {
        error("Passkeys on this phone need the server on https with a hostname.")
    }
    ensureAndroidPasskeyReady(context)
    val options = AirdHttp.send(context, "/api/webauthn/register/options", "POST", JSONObject())
    if (!options.ok) {
        val message = options.json().optString("error").ifBlank { "Could not start passkey registration." }
        error(message)
    }
    val activity = context.findActivity()
    val manager = CredentialManager.create(activity)
    val requestJson = passkeyRequestJson(options.body)
    val created = try {
        manager.createCredential(activity, CreatePublicKeyCredentialRequest(requestJson))
    } catch (error: CreateCredentialCancellationException) {
        throw error
    }
    val credential = JSONObject((created as CreatePublicKeyCredentialResponse).registrationResponseJson)
    val transports = credential.optJSONObject("response")?.optJSONArray("transports") ?: JSONArray()
    val verify = AirdHttp.send(
        context,
        "/api/webauthn/register/verify",
        "POST",
        JSONObject()
            .put("credential", credential)
            .put("nickname", "Android")
            .put("transports", transports)
            .put("prfCapable", false),
    )
    if (!verify.ok) {
        error(verify.json().optString("error").ifBlank { "Passkey registration failed." })
    }
    return verify.json().optString("id").ifBlank { credential.optString("id") }
}

suspend fun passkeysAvailable(context: Context): Boolean {
    return try {
        val response = AirdHttp.get(context, "/api/webauthn/status")
        response.ok && response.json().optBoolean("enabled")
    } catch (_: Exception) {
        false
    }
}

/** Signs in with the passkey stored on this phone. Does not ask Authentik for a code. */
suspend fun signInWithPasskey(context: Context, username: String): String {
    val user = username.trim()
    if (user.isEmpty()) error("Enter your username, then use the passkey.")
    val server = Uri.parse(ServerStore.get(context))
    val host = server.host.orEmpty()
    val ip = host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) || host.contains(':')
    if (!server.scheme.equals("https", true) || host.isEmpty() || ip) {
        error("Passkeys on this phone need the server on https with a hostname.")
    }
    val options = AirdHttp.send(
        context,
        "/api/webauthn/auth/options",
        "POST",
        JSONObject().put("username", user),
    )
    if (!options.ok) {
        error(options.json().optString("error").ifBlank { "No passkey for this username." })
    }
    val activity = context.findActivity()
    val result = CredentialManager.create(activity).getCredential(
        activity,
        GetCredentialRequest(listOf(GetPublicKeyCredentialOption(passkeyGetRequestJson(options.body)))),
    )
    val credential = result.credential
    if (credential !is PublicKeyCredential) error("Passkey sign-in failed.")
    val verify = AirdHttp.send(
        context,
        "/api/webauthn/auth/verify",
        "POST",
        JSONObject().put("credential", JSONObject(credential.authenticationResponseJson)),
    )
    if (!verify.ok) {
        error(verify.json().optString("error").ifBlank { "Passkey sign-in failed." })
    }
    return user
}

suspend fun ensureAndroidPasskeyReady(context: Context) {
    val fingerprints = signingFingerprints(context)
    if (fingerprints.isEmpty()) error("Could not read this app's signing certificate.")
    for (fingerprint in fingerprints) {
        val facet = AirdHttp.send(
            context,
            "/api/webauthn/android-facet",
            "POST",
            JSONObject().put("fingerprint", fingerprint),
        )
        if (!facet.ok) {
            val linked = try { assetLinkFingerprints(context) } catch (_: Exception) { emptySet() }
            val norm = normalizeFingerprint(fingerprint)
            if (norm !in linked) {
                error(
                    facet.json().optString("error").ifBlank {
                        "Could not link this app to the server for passkeys."
                    },
                )
            }
        }
    }
    requireAssetLinks(context, fingerprints)
}

fun WebView.enableAppPasskeys() {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) return
    try {
        WebSettingsCompat.setWebAuthenticationSupport(
            settings,
            WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP,
        )
    } catch (_: UnsupportedOperationException) {
    }
}

fun passkeyFailure(error: Throwable): String {
    if (error is GetCredentialCancellationException) return ""
    if (error is CreateCredentialCancellationException) {
        return "Passkey registration was cancelled."
    }
    if (error is NoCredentialException) {
        return "No passkey for this username is on this phone. Continue in the browser, then register one."
    }
    val raw = error.message?.trim().orEmpty()
    val lower = raw.lowercase()
    return when {
        "no credentials" in lower || "no credential" in lower ->
            "No passkey for this username is on this phone. Continue in the browser, then register one."
        "screen lock" in lower -> "Set a screen lock on this phone, then register the passkey."
        "eligible account" in lower -> "Sign in to a Google account on this phone, then register the passkey."
        "rp id" in lower || "cannot be validated" in lower || "assetlink" in lower || "digital asset" in lower ->
            "This server is not linked to this app yet. Try again in a minute, or ask your admin to enable passkeys."
        "excluded credential" in lower ->
            "This phone already has a passkey for this account. Open Settings → Passkeys and remove it, then register again."
        "asset links" in lower || "certificate is not linked" in lower -> raw
        raw.contains("cannot register", true) || raw.contains("cannot create", true) || raw.isEmpty() ->
            "This device cannot register a passkey. Set a screen lock, and set the password provider to Google."
        else -> raw
    }
}

data class AccountPasskey(
    val id: Int,
    val credentialId: String,
    val nickname: String,
    val createdAt: String,
)

data class AccountPasskeys(
    val rpId: String,
    val userId: String,
    val credentials: List<AccountPasskey>,
)

suspend fun loadAccountPasskeys(context: Context): AccountPasskeys {
    val response = AirdHttp.get(context, "/api/webauthn/credentials")
    if (!response.ok) error(response.json().optString("error").ifBlank { "Could not load passkeys." })
    val json = response.json()
    val list = json.optJSONArray("credentials") ?: JSONArray()
    val credentials = buildList {
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            add(
                AccountPasskey(
                    id = item.optInt("id"),
                    credentialId = item.optString("credentialId"),
                    nickname = item.optString("nickname").ifBlank { "Passkey" },
                    createdAt = item.optString("createdAt").take(10),
                ),
            )
        }
    }
    return AccountPasskeys(
        rpId = json.optString("rpId"),
        userId = json.optString("userId"),
        credentials = credentials,
    )
}

suspend fun deleteAccountPasskey(context: Context, passkey: AccountPasskeys, id: Int) {
    val response = AirdHttp.send(context, "/api/webauthn/credentials/$id", "DELETE", JSONObject())
    if (!response.ok) error(response.json().optString("error").ifBlank { "Could not remove passkey." })
    val remaining = passkey.credentials.filter { it.id != id }.map { it.credentialId }
    signalAcceptedPasskeys(context, passkey.rpId, passkey.userId, remaining)
}

private suspend fun signalAcceptedPasskeys(
    context: Context,
    rpId: String,
    userId: String,
    credentialIds: List<String>,
) {
    if (rpId.isBlank() || userId.isBlank()) return
    val requestJson = JSONObject()
        .put("rpId", rpId)
        .put("userId", userId)
        .put("allAcceptedCredentialIds", JSONArray(credentialIds))
        .toString()
    try {
        CredentialManager.create(context).signalCredentialState(
            SignalAllAcceptedCredentialIdsRequest(requestJson),
        )
    } catch (_: Exception) {
    }
}

private suspend fun requireAssetLinks(context: Context, fingerprints: List<String>) {
    val linked = assetLinkFingerprints(context)
    val wanted = fingerprints.map { normalizeFingerprint(it) }.toSet()
    if (wanted.none { it in linked }) {
        error(
            "This app's certificate is not listed on the server yet. " +
                "Wait a moment and tap Register passkey again.",
        )
    }
}

private suspend fun assetLinkFingerprints(context: Context): Set<String> {
    val response = AirdHttp.get(context, "/.well-known/assetlinks.json")
    if (!response.ok) {
        error("Passkeys need Digital Asset Links from the server. Contact your admin.")
    }
    val found = mutableSetOf<String>()
    try {
        val arr = JSONArray(response.body.trim().ifBlank { "[]" })
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val target = item.optJSONObject("target") ?: continue
            val list = target.optJSONArray("sha256_cert_fingerprints") ?: continue
            for (j in 0 until list.length()) {
                val norm = normalizeFingerprint(list.optString(j))
                if (norm.isNotEmpty()) found.add(norm)
            }
        }
    } catch (_: Exception) {
        error("Could not read Digital Asset Links from the server.")
    }
    return found
}

private fun normalizeFingerprint(value: String): String {
    val compact = value.uppercase().replace(Regex("[^0-9A-F]"), "")
    if (compact.length != 64) return ""
    return compact.chunked(2).joinToString(":")
}

private fun toBase64Url(raw: String): String {
    val s = raw.trim()
    if (s.isEmpty()) return ""
    return s.replace('+', '-').replace('/', '_').trimEnd('=')
}

internal fun passkeyRequestJson(raw: String): String {
    val options = JSONObject(raw)
    options.remove("prfSalt")
    options.remove("extensions")
    options.put("attestation", "none")

    val challenge = options.optString("challenge", "")
    if (challenge.isNotEmpty()) {
        options.put("challenge", toBase64Url(challenge))
    }

    val user = options.optJSONObject("user")
    if (user != null) {
        val userId = user.optString("id", "")
        if (userId.isNotEmpty()) {
            user.put("id", toBase64Url(userId))
        }
    }

    val rp = options.optJSONObject("rp")
    if (rp != null) {
        val rpId = rp.optString("id", "").trim()
        if (rpId.isNotEmpty()) {
            val cleanRpId = try {
                val parsedHost = Uri.parse(if (rpId.contains("://")) rpId else "https://$rpId").host
                parsedHost?.takeIf { it.isNotBlank() } ?: rpId.substringBefore(':')
            } catch (_: Exception) {
                rpId.substringBefore(':')
            }
            rp.put("id", cleanRpId)
        }
    }

    val params = options.optJSONArray("pubKeyCredParams")
    if (params != null) {
        val valid = JSONArray()
        for (i in 0 until params.length()) {
            val item = params.optJSONObject(i) ?: continue
            if (item.optInt("alg", 0) == -7) {
                valid.put(item)
            }
        }
        if (valid.length() > 0) {
            options.put("pubKeyCredParams", valid)
        }
    }

    val selection = options.optJSONObject("authenticatorSelection") ?: JSONObject()
    selection.remove("authenticatorAttachment")
    selection.remove("requireResidentKey")
    selection.put("residentKey", "preferred")
    selection.put("userVerification", "preferred")
    options.put("authenticatorSelection", selection)

    val exclude = options.optJSONArray("excludeCredentials")
    if (exclude != null) {
        val cleanExclude = JSONArray()
        for (i in 0 until exclude.length()) {
            val item = exclude.optJSONObject(i) ?: continue
            val id = item.optString("id", "")
            if (id.isNotEmpty()) {
                item.put("id", toBase64Url(id))
                cleanExclude.put(item)
            }
        }
        if (cleanExclude.length() > 0) {
            options.put("excludeCredentials", cleanExclude)
        } else {
            options.remove("excludeCredentials")
        }
    }

    return options.toString()
}

internal fun passkeyGetRequestJson(raw: String): String {
    val options = JSONObject(raw)
    val source = options.optJSONObject("publicKey") ?: options
    val challenge = source.optString("challenge")
    if (challenge.isNotEmpty()) source.put("challenge", toBase64Url(challenge))
    val allow = source.optJSONArray("allowCredentials")
    if (allow != null) {
        for (i in 0 until allow.length()) {
            val item = allow.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isNotEmpty()) item.put("id", toBase64Url(id))
        }
    }
    return source.toString()
}

private fun signingFingerprints(context: Context): List<String> {
    val manager = context.packageManager
    val packageName = context.packageName
    val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = manager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        info.signingInfo?.apkContentsSigners?.toList().orEmpty()
    } else {
        @Suppress("DEPRECATION")
        val info = manager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        info.signatures?.toList().orEmpty()
    }
    return certs.map { cert ->
        MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString(":") { byte ->
            "%02X".format(byte)
        }
    }.distinct()
}

private fun Context.findActivity(): android.app.Activity {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    error("Passkey registration needs a screen.")
}