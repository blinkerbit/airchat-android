package com.aird.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** PKCE (RFC 7636) values for one sign-in attempt. */
object Pkce {
    private val random = SecureRandom()

    /** 32 random bytes, base64url without padding: 43 characters. */
    fun newVerifier(): String = encode(ByteArray(32).also(random::nextBytes))

    /** Ties the browser's answer to the attempt this app started. */
    fun newState(): String = encode(ByteArray(16).also(random::nextBytes))

    /** S256 challenge: base64url(SHA-256(verifier)) without padding. */
    fun challenge(verifier: String): String =
        encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    private fun encode(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
