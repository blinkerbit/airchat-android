package com.aird.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceTest {
    @Test
    fun challengeMatchesTheRfc7636Example() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun verifierIsLongEnoughAndUrlSafe() {
        val verifier = Pkce.newVerifier()
        assertEquals(43, verifier.length)
        assertTrue(verifier.matches(Regex("[A-Za-z0-9_-]+")))
        assertNotEquals(verifier, Pkce.newVerifier())
    }

    @Test
    fun stateIsUrlSafeAndRandom() {
        val state = Pkce.newState()
        assertTrue(state.matches(Regex("[A-Za-z0-9_-]{22}")))
        assertNotEquals(state, Pkce.newState())
    }
}
