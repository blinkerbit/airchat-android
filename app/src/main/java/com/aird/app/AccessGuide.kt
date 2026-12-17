package com.aird.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aird.designsystem.components.SegmentedGroup
import com.aird.designsystem.components.SettingRow
import com.aird.designsystem.components.SwitchRow
import com.aird.designsystem.theme.Spacing
import com.aird.feature.settings.DeviceAccess
import com.aird.model.AccessKind
import com.aird.model.PhotoGrant
import com.aird.transfer.CameraBackup

@Composable
fun AccessGuide(onFinished: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var backup by remember { mutableStateOf(CameraBackup.Prefs(context).enabled) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val access = remember(tick) { DeviceAccess.read(context) }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++
        val grant = DeviceAccess.photoGrant(context)
        if (grant != PhotoGrant.None) {
            backup = true
            CameraBackup.Prefs(context).enabled = true
            CameraBackup.schedule(context, immediate = true)
        }
    }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (!granted) DeviceAccess.openNotifications(context)
    }

    fun finish() {
        DeviceAccess.setGuideDone(context)
        onFinished()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xxxl, vertical = Spacing.xxl)
            .navigationBarsPadding(),
    ) {
        Spacer(Modifier.height(Spacing.xl))
        Text("Allow alerts", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(Spacing.md))
        Text(
            "Messages, calls, and the ringer need the items below.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xl))
        SegmentedGroup {
            access.items().forEach { item ->
                val (title, line, icon) = when (item.kind) {
                    AccessKind.Notifications -> Triple("Notifications", "Message alerts and the call ring", Icons.Rounded.Notifications)
                    AccessKind.FullScreen -> Triple("Lock screen calls", "Show an incoming call on the lock screen", Icons.Rounded.PhoneInTalk)
                    AccessKind.Battery -> Triple("Battery", "Keep the ringer from waiting", Icons.Rounded.BatteryChargingFull)
                    AccessKind.Bubbles -> Triple("Chat bubbles", "Open a chat over other apps", Icons.Rounded.Chat)
                }
                SettingRow(
                    title = title,
                    subtitle = line,
                    icon = icon,
                    onClick = if (item.granted) null else {
                        {
                            when (item.kind) {
                                AccessKind.Notifications -> if (android.os.Build.VERSION.SDK_INT >= 33 && !access.notifications) {
                                    notify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    DeviceAccess.open(context, item.kind)
                                }
                                else -> DeviceAccess.open(context, item.kind)
                            }
                        }
                    },
                    trailing = {
                        if (item.granted) {
                            Text("Done", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        } else {
                            Text("Allow", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    },
                )
            }
            SwitchRow(
                title = "Photo backup",
                subtitle = "New photos upload to Camera Backup on Wi-Fi",
                checked = backup,
                onCheckedChange = { on ->
                    if (!on) {
                        backup = false
                        CameraBackup.Prefs(context).enabled = false
                        CameraBackup.cancel(context)
                    } else if (DeviceAccess.photoGrant(context) == PhotoGrant.None) {
                        photos.launch(DeviceAccess.photoPermissions())
                    } else {
                        backup = true
                        CameraBackup.Prefs(context).enabled = true
                        CameraBackup.schedule(context, immediate = true)
                    }
                },
            )
        }
        Spacer(Modifier.height(Spacing.xxl))
        Button(onClick = ::finish, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Continue") }
        TextButton(onClick = ::finish, modifier = Modifier.fillMaxWidth()) { Text("Skip") }
    }
}
