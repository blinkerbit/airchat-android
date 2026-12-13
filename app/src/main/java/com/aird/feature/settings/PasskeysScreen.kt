package com.aird.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aird.designsystem.components.AirdLargeTopBar
import com.aird.designsystem.components.BackButton
import com.aird.designsystem.components.SectionHeader
import com.aird.designsystem.components.SegmentedGroup
import com.aird.designsystem.components.SettingRow
import com.aird.designsystem.theme.Spacing
import com.aird.session.AccountPasskey
import com.aird.session.AccountPasskeys
import com.aird.session.deleteAccountPasskey
import com.aird.session.loadAccountPasskeys
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasskeysScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var loaded by remember { mutableStateOf<AccountPasskeys?>(null) }
    var error by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<AccountPasskey?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            loaded = loadAccountPasskeys(context)
            error = ""
        } catch (err: Exception) {
            error = err.message ?: "Could not load passkeys."
        }
    }

    if (pending != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) pending = null },
            title = { Text("Remove passkey") },
            text = {
                Text("This passkey can no longer sign in to this account. Use this if the phone or computer is lost.")
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        val account = loaded ?: return@TextButton
                        val target = pending ?: return@TextButton
                        busy = true
                        scope.launch {
                            try {
                                deleteAccountPasskey(context, account, target.id)
                                loaded = loadAccountPasskeys(context)
                                error = ""
                                pending = null
                            } catch (err: Exception) {
                                error = err.message ?: "Could not remove passkey."
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { pending = null }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            AirdLargeTopBar(
                title = "Passkeys",
                scrollBehavior = scroll,
                navigationIcon = { BackButton(onClick = onBack) },
            )
        },
    ) { padding ->
        when {
            loaded == null && error.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 48.dp),
                ) {
                    item {
                        SectionHeader("On this account")
                        Text(
                            "Remove a passkey if that device is lost. Password sign-in still works.",
                            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (error.isNotEmpty()) {
                            Text(
                                error,
                                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        val credentials = loaded?.credentials.orEmpty()
                        if (credentials.isEmpty()) {
                            Text(
                                "No passkeys yet.",
                                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        } else {
                            SegmentedGroup {
                                credentials.forEach { passkey ->
                                    SettingRow(
                                        title = passkey.nickname,
                                        subtitle = passkey.createdAt.ifBlank { "Registered passkey" },
                                        icon = Icons.Rounded.Key,
                                        destructive = true,
                                        onClick = { pending = passkey },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
