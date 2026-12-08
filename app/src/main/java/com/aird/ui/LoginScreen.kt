package com.aird.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.aird.ServerStore
import com.aird.auth.AuthFlow
import com.aird.auth.SignInState
import com.aird.session.Session
import com.aird.ui.pressScale
import kotlinx.coroutines.launch

private const val LOGIN_FIT = """
(function(){
  var head = document.head || document.documentElement;
  var meta = document.querySelector('meta[name="viewport"]');
  if (!meta) { meta = document.createElement('meta'); meta.name = 'viewport'; head.appendChild(meta); }
  meta.setAttribute('content', 'width=device-width, initial-scale=1, maximum-scale=1, viewport-fit=cover');
  var style = document.getElementById('aird-login-fit');
  if (!style) { style = document.createElement('style'); style.id = 'aird-login-fit'; head.appendChild(style); }
  style.textContent = 'html,body{width:100%!important;min-height:100%!important;height:auto!important;margin:0!important;overflow-x:hidden!important;} .pf-c-login,.pf-c-login__container{max-width:none!important;width:100%!important;min-height:100vh!important;padding:0!important;} .pf-c-login__main{max-width:none!important;width:100%!important;min-height:100vh!important;margin:0!important;border-radius:0!important;box-shadow:none!important;} .pf-c-login__main-header,.pf-c-login__main-body,.pf-c-login__main-footer{padding-left:28px!important;padding-right:28px!important;}';
})();
"""

@Composable
fun LoginScreen(onSignedIn: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var server by remember { mutableStateOf(ServerStore.get(context)) }
    var browsing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val state by AuthFlow.state.collectAsState()

    // Back from the browser: if sign-in was not finished there, say so.
    LifecycleResumeEffect(Unit) {
        AuthFlow.returnedToApp()
        onPauseOrDispose { }
    }

    if (browsing) {
        BrowserLogin(onSignedIn = onSignedIn, onClose = { browsing = false })
        return
    }

    val busy = state == SignInState.Opening || state == SignInState.Finishing
    val message = error.ifEmpty { (state as? SignInState.Failed)?.message.orEmpty() }
    val label = when (state) {
        SignInState.Opening -> "Opening sign-in…"
        SignInState.Finishing -> "Finishing sign-in…"
        SignInState.Waiting -> "Open sign-in again"
        is SignInState.Failed -> "Try again"
        SignInState.Idle -> "Sign in"
    }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("aird chat", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Sign in with your Aird account. Your browser opens for this, so your passkey and " +
                "saved passwords work. Chat, voice, and video stay in this app.",
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = server,
            onValueChange = {
                server = it
                error = ""
                AuthFlow.clearMessage()
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Server") },
            singleLine = true,
            enabled = !busy,
        )
        if (message.isNotEmpty()) {
            Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        } else if (state == SignInState.Waiting) {
            Text(
                "Finish signing in in your browser.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        SignInButton(label = label, busy = busy) {
            val value = server.ifBlank { ServerStore.get(context) }
            if (!ServerStore.isValid(value)) {
                error = "Enter a full http or https address."
                return@SignInButton
            }
            val address = ServerStore.normalize(value)
            ServerStore.set(context, address)
            server = address
            error = ""
            scope.launch {
                // An older Aird without the app sign-in still uses the in-app web sign-in.
                if (!AuthFlow.begin(context, address)) browsing = true
            }
        }
    }
}

@Composable
private fun SignInButton(label: String, busy: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().then(pressScale(press)),
        interactionSource = press,
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(label)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserLogin(onSignedIn: () -> Unit, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(Color.WHITE)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.textZoom = 100
                    setInitialScale(0)
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            view?.evaluateJavascript(LOGIN_FIT, null)
                            scope.launch {
                                if (Session.probe(context)) onSignedIn()
                            }
                        }
                    }
                    loadUrl(ServerStore.get(viewContext))
                }
            },
        )
        val press = remember { MutableInteractionSource() }
        Button(
            onClick = onClose,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).then(pressScale(press)),
            interactionSource = press,
        ) { Text("Close") }
    }
}
