package com.aird.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthUrlsTest {
    @Test
    fun discoveryUsesTheAppSlug() {
        assertEquals(
            "https://myaird.com/application/o/aird-android/.well-known/openid-configuration",
            AuthUrls.discovery("https://myaird.com/"),
        )
    }

    @Test
    fun authorizeCarriesPkceAndTheAppRedirect() {
        val url = AuthUrls.authorize("https://myaird.com/application/o/authorize/", "st", "ch", forceLogin = false)
        assertTrue(url.startsWith("https://myaird.com/application/o/authorize/?response_type=code&"))
        assertTrue(url.contains("&client_id=aird-android&"))
        assertTrue(url.contains("&redirect_uri=com.aird%3A%2Foauth2redirect&"))
        assertTrue(url.contains("&scope=openid%20profile%20email%20offline_access&"))
        assertTrue(url.contains("&state=st&"))
        assertTrue(url.endsWith("&code_challenge=ch&code_challenge_method=S256"))
        assertFalse(url.contains("prompt="))
    }

    @Test
    fun afterSignOutTheNextSignInAsksForTheAccount() {
        val url = AuthUrls.authorize("https://myaird.com/application/o/authorize/", "s", "c", forceLogin = true)
        assertTrue(url.endsWith("&prompt=login"))
    }

    @Test
    fun existingQueryIsKept() {
        val url = AuthUrls.authorize("https://example.org/authorize?tenant=a", "s", "c", forceLogin = false)
        assertTrue(url.startsWith("https://example.org/authorize?tenant=a&response_type=code&"))
    }

    @Test
    fun signInPagesAreRecognised() {
        assertTrue(AuthUrls.isSignInPath("/application/o/authorize/"))
        assertTrue(AuthUrls.isSignInPath("/if/flow/default-authentication-flow/"))
        assertTrue(AuthUrls.isSignInPath("/flows/-/default/authentication/"))
        assertFalse(AuthUrls.isSignInPath("/api/chat/conversations"))
        assertFalse(AuthUrls.isSignInPath("/chat"))
        assertFalse(AuthUrls.isSignInPath("/login"))
    }

    @Test
    fun endpointsMustUseHttpsUnlessTheServerIsPlainHttp() {
        assertTrue(AuthUrls.endpointAllowed("https://myaird.com", "https://myaird.com/application/o/token/"))
        assertFalse(AuthUrls.endpointAllowed("https://myaird.com", "http://myaird.com/application/o/token/"))
        assertTrue(AuthUrls.endpointAllowed("http://192.168.1.5:8000", "http://192.168.1.5:8000/application/o/token/"))
        assertFalse(AuthUrls.endpointAllowed("https://myaird.com", ""))
    }
}
