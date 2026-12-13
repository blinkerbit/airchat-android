package com.aird.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.credentials.exceptions.CreateCredentialCancellationException
import com.aird.ServerStore
import com.aird.security.HostPolicy
import com.aird.session.PasskeyDevice
import com.aird.session.enableAppPasskeys
import com.aird.session.passkeyFailure
import com.aird.session.registerDevicePasskey
import kotlinx.coroutines.delay

private const val OFFER_SECONDS = 20

@Composable
fun PasskeyOffer(username: String, onContinue: () -> Unit) {
    var ceremony by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var remaining by remember { mutableIntStateOf(OFFER_SECONDS) }
    LaunchedEffect(ceremony) {
        if (ceremony) return@LaunchedEffect
        while (remaining > 0) {
            delay(1000)
            remaining -= 1
        }
        PasskeyDevice.skipped = true
        onContinue()
    }
    if (ceremony) {
        PasskeyCeremony(
            username = username,
            onRegistered = onContinue,
            onCancel = {
                ceremony = false
                remaining = OFFER_SECONDS
            },
            onFailed = { message ->
                error = message
                ceremony = false
                remaining = OFFER_SECONDS
            },
        )
        return
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text("Register a passkey", style = MaterialTheme.typography.headlineMedium)
        Text(
            "This device has no passkey for $username. Register one for a faster, more secure sign-in.",
            modifier = Modifier.padding(top = 12.dp),
        )
        if (error.isNotEmpty()) {
            Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = { ceremony = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Register passkey")
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = {
                PasskeyDevice.skipped = true
                onContinue()
            }) { Text("Skip") }
            Text(
                "Continuing in ${remaining}s",
                modifier = Modifier.align(Alignment.CenterVertically),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PasskeyRegisterDialog(username: String, onDismiss: () -> Unit) {
    var error by remember { mutableStateOf("") }
    Surface(Modifier.fillMaxSize()) {
        if (error.isNotEmpty()) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text("Passkey was not registered", style = MaterialTheme.typography.headlineSmall)
                Text(error, modifier = Modifier.padding(top = 12.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 16.dp)) { Text("Close") }
            }
        } else {
            PasskeyCeremony(
                username = username,
                onRegistered = onDismiss,
                onCancel = onDismiss,
                onFailed = { error = it },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasskeyCeremony(
    username: String,
    onRegistered: () -> Unit,
    onCancel: () -> Unit,
    onFailed: (String) -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf<PasskeyDevice.Mode?>(null) }
    var resolveError by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        mode = try {
            PasskeyDevice.resolve(context)
        } catch (_: Exception) {
            null
        }
        if (mode == null) resolveError = true
    }
    if (resolveError) {
        LaunchedEffect(Unit) { onFailed("Passkeys are not available for this server.") }
        return
    }
    val current = mode
    if (current == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Register passkey") },
                    navigationIcon = { TextButton(onClick = onCancel) { Text("Cancel") } },
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Text("Checking passkey…", modifier = Modifier.padding(top = 16.dp))
            }
        }
        return
    }
    when (current) {
        PasskeyDevice.Mode.Aird -> AirdPasskeyCeremony(
            username = username,
            onRegistered = onRegistered,
            onCancel = onCancel,
            onFailed = onFailed,
        )
        is PasskeyDevice.Mode.Authentik -> AuthentikPasskeyCeremony(
            url = current.url,
            username = username,
            onRegistered = onRegistered,
            onCancel = onCancel,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AirdPasskeyCeremony(
    username: String,
    onRegistered: () -> Unit,
    onCancel: () -> Unit,
    onFailed: (String) -> Unit,
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Linking this app to the server…") }
    var running by remember { mutableStateOf(true) }
    LaunchedEffect(username) {
        if (!running) return@LaunchedEffect
        try {
            status = "Linking this app to the server…"
            val id = registerDevicePasskey(context)
            if (id.isNotBlank()) PasskeyDevice.markCredential(context, username, id)
            running = false
            onRegistered()
        } catch (_: CreateCredentialCancellationException) {
            running = false
            onCancel()
        } catch (error: Exception) {
            running = false
            onFailed(passkeyFailure(error))
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Register passkey") },
                navigationIcon = {
                    TextButton(onClick = onCancel, enabled = running) { Text("Cancel") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (running) CircularProgressIndicator()
            Text(status, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AuthentikPasskeyCeremony(
    url: String,
    username: String,
    onRegistered: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val sawFlow = remember { mutableStateOf(false) }
    val finished = remember { mutableStateOf(false) }
    fun finish() {
        if (finished.value) return
        finished.value = true
        PasskeyDevice.markAuthentik(context, username)
        onRegistered()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Register passkey") },
                navigationIcon = { TextButton(onClick = onCancel) { Text("Cancel") } },
                actions = {
                    TextButton(onClick = { finish() }, enabled = sawFlow.value) { Text("Done") }
                },
            )
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier.padding(padding).fillMaxSize(),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    enableAppPasskeys()
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url?.toString().orEmpty()
                            return !HostPolicy.isSafeRemoteUrl(target)
                        }

                        override fun onPageFinished(view: WebView?, loaded: String?) {
                            if (loaded.isNullOrBlank()) return
                            val path = android.net.Uri.parse(loaded).path.orEmpty().lowercase()
                            val inFlow = path.contains("webauthn") || path.contains("/if/flow/")
                            if (inFlow) sawFlow.value = true
                            else if (sawFlow.value) finish()
                        }
                    }
                    CookieManager.getInstance().flush()
                    if (HostPolicy.isSafeRemoteUrl(url)) loadUrl(url)
                }
            },
        )
    }
}