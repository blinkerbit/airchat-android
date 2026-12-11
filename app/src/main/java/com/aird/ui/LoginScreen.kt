package com.aird.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aird.ServerStore
import com.aird.auth.AuthFlow
import com.aird.auth.SignInState
import com.aird.designsystem.components.Avatar
import com.aird.designsystem.theme.LocalAirdColors
import com.aird.designsystem.theme.Spacing
import com.aird.discovery.DiscoveryManager
import kotlinx.coroutines.launch

/**
 * Sign-in opens the server's Authentik in the browser (a Custom Tab), where passkeys and
 * saved passwords work, and comes back through [AuthFlow]. There is no in-app web sign-in.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun LoginScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var server by remember { mutableStateOf(ServerStore.get(context)) }
    var error by remember { mutableStateOf("") }
    val state by AuthFlow.state.collectAsStateWithLifecycle()
    val hosts by DiscoveryManager.hosts.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        DiscoveryManager.onResume(context)
        onDispose { DiscoveryManager.onPause() }
    }

    // Back from the browser: if sign-in was not finished there, say so.
    LifecycleResumeEffect(Unit) {
        AuthFlow.returnedToApp()
        onPauseOrDispose { }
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

    fun pick(value: String) {
        server = value
        error = ""
        AuthFlow.clearMessage()
    }

    fun signIn() {
        if (busy) return
        val value = server.ifBlank { ServerStore.get(context) }
        if (!ServerStore.isValid(value)) {
            error = "Use https, or http on your local network."
            return
        }
        val address = ServerStore.normalize(value)
        ServerStore.set(context, address)
        server = address
        error = ""
        scope.launch {
            if (!AuthFlow.begin(context, address)) {
                error = "$address does not offer sign-in from the app. Check the address, or ask your Aird admin."
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xxxl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(Spacing.xl))
        Box(
            Modifier
                .size(112.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Avatar(name = "Aird", size = 72.dp)
        }
        Spacer(Modifier.height(Spacing.xxl))
        Text(
            "Aird",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "Sign in with your Aird account. Your browser opens for this, so your passkey and " +
                "saved passwords work. Chat, voice, and video stay in this app.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.xxxl))

        OutlinedTextField(
            value = server,
            onValueChange = { pick(it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Server") },
            leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
            keyboardActions = KeyboardActions(onGo = {
                focus.clearFocus()
                signIn()
            }),
        )

        if (hosts.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                "Nearby servers",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                hosts.forEach { host ->
                    val selected = ServerStore.normalize(server).equals(host.url, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { pick(host.url) },
                        enabled = !busy,
                        label = { Text(host.name) },
                    )
                }
            }
        }

        if (message.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                message,
                color = LocalAirdColors.current.danger,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (state == SignInState.Waiting) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                "Finish signing in in your browser.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(Spacing.xxl))
        Button(
            onClick = {
                focus.clearFocus()
                signIn()
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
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
        Spacer(Modifier.height(Spacing.xl))
    }
}
