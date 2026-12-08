package com.aird.auth

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.aird.MainActivity

/**
 * Receives com.aird:/oauth2redirect from the browser, hands the answer to [AuthFlow],
 * and brings the app back to the front (closing the sign-in tab).
 */
class OAuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let { AuthFlow.onRedirect(applicationContext, it) }
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
        )
        finish()
    }
}
