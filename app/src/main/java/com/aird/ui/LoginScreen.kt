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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aird.ServerStore
import com.aird.auth.AuthFlow
import com.aird.auth.SignInState
import com.aird.model.SignInStep
import com.aird.designsystem.components.Avatar
import com.aird.designsystem.theme.LocalAirdColors
import com.aird.designsystem.theme.Spacing
import com.aird.discovery.DiscoveryManager
import kotlinx.coroutines.launch

/** In-app Authentik steps. The server field stays; the current step replaces the button area. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun LoginScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var server by remember { mutableStateOf(ServerStore.get(context)) }
    var error by remember { mutableStateOf("") }
    val state by AuthFlow.state.collectAsStateWithLifecycle()
    val step by AuthFlow.step.collectAsStateWithLifecycle()
    val busy by AuthFlow.busy.collectAsStateWithLifecycle()
    val notice by AuthFlow.notice.collectAsStateWithLifecycle()
    val hosts by DiscoveryManager.hosts.collectAsStateWithLifecycle()
    val working = busy || state == SignInState.Opening || state == SignInState.Finishing

    DisposableEffect(Unit) {
        DiscoveryManager.onResume(context)
        onDispose { DiscoveryManager.onPause() }
    }

    val message = error.ifEmpty {
        notice.ifEmpty { (step as? SignInStep.Failed)?.message ?: (state as? SignInState.Failed)?.message.orEmpty() }
    }

    fun pick(value: String) {
        server = value
        error = ""
        AuthFlow.clearMessage()
    }

    fun signIn() {
        if (working) return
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
            "Sign in with your Aird account. Chat, voice, and video stay in this app.",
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
            enabled = !working,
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
                        enabled = !working,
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
        }

        Spacer(Modifier.height(Spacing.xxl))
        if (step == null || step is SignInStep.Failed || step is SignInStep.Redirect) {
            WideButton(
                label = when {
                    working -> "Signing in…"
                    step is SignInStep.Failed || state is SignInState.Failed -> "Try again"
                    else -> "Continue"
                },
                busy = working,
                onClick = {
                    focus.clearFocus()
                    signIn()
                },
            )
        } else {
            SignInStepForm(step = step, busy = working, onIdentify = { uid, password -> scope.launch { AuthFlow.submitCredentials(context, uid, password) } }, onPassword = { scope.launch { AuthFlow.submitPassword(context, it) } }, onCode = { scope.launch { AuthFlow.submitCode(context, it) } }, onPasskey = { scope.launch { (context as? android.app.Activity)?.let { AuthFlow.submitPasskey(it) } } }, onCodeInstead = { AuthFlow.useCodeInstead() })
        }
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Composable
internal fun SignInStepForm(
    step: SignInStep?,
    busy: Boolean,
    onIdentify: (String, String) -> Unit,
    onPassword: (String) -> Unit,
    onCode: (String) -> Unit,
    onPasskey: () -> Unit,
    onCodeInstead: () -> Unit,
) {
    var value by remember(step) { mutableStateOf("") }
    when (step) {
        SignInStep.Identify -> CredentialsFields(busy, onIdentify)
        SignInStep.Password -> StepField("Password", value, { value = it }, busy, KeyboardType.Password, ImeAction.Done, password = true) { onPassword(value) }
        is SignInStep.Passkey -> Column(Modifier.fillMaxWidth()) {
            Text(
                if (step.create) "Save a passkey on this device." else "Use the passkey for this account.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "The system sheet asks this device to confirm it is you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            Spacer(Modifier.height(Spacing.xl))
            WideButton(if (step.create) "Create passkey" else "Use passkey", busy, onPasskey)
            if (step.allowCode) {
                TextButton(onClick = onCodeInstead, modifier = Modifier.fillMaxWidth()) { Text("Use a code instead") }
            }
        }
        SignInStep.Code -> StepField("Code", value, { value = it.filter { ch -> ch.isDigit() }.take(6) }, busy, KeyboardType.NumberPassword, ImeAction.Done) { onCode(value) }
        else -> Unit
    }
}

@Composable
private fun CredentialsFields(busy: Boolean, onSubmit: (String, String) -> Unit) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val passwordFocus = remember { FocusRequester() }
    Text("Username", style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(Spacing.md))
    OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = !busy,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
    )
    Spacer(Modifier.height(Spacing.xl))
    Text("Password", style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(Spacing.md))
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        modifier = Modifier.fillMaxWidth().focusRequester(passwordFocus),
        singleLine = true,
        enabled = !busy,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focus.clearFocus()
            onSubmit(username, password)
        }),
    )
    Spacer(Modifier.height(Spacing.xl))
    WideButton(if (busy) "Checking…" else "Continue", busy) {
        focus.clearFocus()
        onSubmit(username, password)
    }
}

@Composable
private fun StepField(
    title: String,
    value: String,
    onValue: (String) -> Unit,
    busy: Boolean,
    keyboard: KeyboardType,
    action: ImeAction,
    password: Boolean = false,
    onSubmit: () -> Unit,
) {
    val focus = LocalFocusManager.current
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(Spacing.md))
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = !busy,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = action),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); onSubmit() }, onNext = { focus.clearFocus(); onSubmit() }, onGo = { focus.clearFocus(); onSubmit() }),
    )
    Spacer(Modifier.height(Spacing.xl))
    WideButton(if (busy) "Checking…" else "Continue", busy, onSubmit)
}

@Composable
private fun WideButton(label: String, busy: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            Spacer(Modifier.width(10.dp))
        }
        Text(label)
    }
}
