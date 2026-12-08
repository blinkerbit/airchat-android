package com.aird.auth

import java.net.URLEncoder

/** Plain string helpers for the sign-in links, kept free of Android types so tests can run on the JVM. */
object AuthUrls {
    const val CLIENT_ID = "aird-android"
    const val REDIRECT_URI = "com.aird:/oauth2redirect"
    const val SIGNED_OUT_URI = "com.aird:/signedout"
    const val SCOPES = "openid profile email offline_access"

    /** Authentik publishes each app's settings under its application slug. */
    fun discovery(server: String): String =
        server.trimEnd('/') + "/application/o/$CLIENT_ID/.well-known/openid-configuration"

    fun authorize(endpoint: String, state: String, challenge: String, forceLogin: Boolean): String {
        val params = linkedMapOf(
            "response_type" to "code",
            "client_id" to CLIENT_ID,
            "redirect_uri" to REDIRECT_URI,
            "scope" to SCOPES,
            "state" to state,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
        )
        // After "Sign out" the browser may still be signed in to Authentik.
        // Ask it to sign in again so a different account can be used.
        if (forceLogin) params["prompt"] = "login"
        val query = params.entries.joinToString("&") { (key, value) -> encode(key) + "=" + encode(value) }
        return endpoint + (if (endpoint.contains('?')) "&" else "?") + query
    }

    /**
     * True when a request ended on Authentik's sign-in pages instead of Aird:
     * the proxy did not accept the token it was sent.
     */
    fun isSignInPath(path: String): Boolean =
        path.startsWith("/application/o/authorize") ||
            path.startsWith("/if/flow/") ||
            path.startsWith("/flows/")

    /** Endpoints must use https unless the server itself is plain http (a home network). */
    fun endpointAllowed(server: String, endpoint: String): Boolean {
        if (endpoint.isBlank()) return false
        if (endpoint.startsWith("https://")) return true
        return server.startsWith("http://") && endpoint.startsWith("http://")
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
