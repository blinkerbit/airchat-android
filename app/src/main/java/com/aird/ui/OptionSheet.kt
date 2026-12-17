package com.aird.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aird.designsystem.components.AirdSheet
import com.aird.designsystem.components.Segment
import com.aird.designsystem.components.SegmentedGroup
import com.aird.designsystem.components.SegmentedScope
import com.aird.designsystem.haptics.LocalAirdHaptics
import com.aird.model.Option

@Composable
fun OptionSheet(
    title: String,
    options: List<Option>,
    onDismiss: () -> Unit,
    onPick: (Option) -> Unit,
    header: @Composable (() -> Unit)? = null,
    footer: @Composable (() -> Unit)? = null,
) {
    val plain = options.filterNot { it.destructive }
    val danger = options.filter { it.destructive }
    AirdSheet(onDismiss = onDismiss) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        )
        if (header != null) {
            header()
        }
        if (plain.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            SegmentedGroup {
                plain.forEach { option ->
                    OptionRow(option) {
                        onPick(option)
                    }
                }
            }
        }
        if (danger.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            SegmentedGroup {
                danger.forEach { option ->
                    OptionRow(option) {
                        onPick(option)
                    }
                }
            }
        }
        if (footer != null) {
            Spacer(Modifier.height(8.dp))
            footer()
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SegmentedScope.OptionRow(option: Option, onClick: () -> Unit) {
    val haptics = LocalAirdHaptics.current
    val interaction = remember(option.id) { MutableInteractionSource() }
    val color = if (option.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Segment(modifier = pressScale(interaction), onClick = {
        haptics.lightTick()
        onClick()
    }) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(iconFor(option.id), option.destructive)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(option.title, style = MaterialTheme.typography.bodyLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (option.detail.isNotBlank()) {
                Text(
                    option.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (option.selected) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
    }
}

@Composable
private fun IconTile(icon: ImageVector, destructive: Boolean) {
    val bg = if (destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (destructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    androidx.compose.foundation.layout.Box(
        Modifier.size(40.dp).background(bg, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
    }
}

private fun iconFor(id: String): ImageVector = when (id) {
    "reply" -> Icons.AutoMirrored.Outlined.Reply
    "copy" -> Icons.Outlined.ContentCopy
    "forward" -> Icons.AutoMirrored.Outlined.Forward
    "pin" -> Icons.Outlined.PushPin
    "select" -> Icons.Outlined.SelectAll
    "edit" -> Icons.Outlined.Edit
    "save" -> Icons.Outlined.Save
    "share" -> Icons.Outlined.Share
    "delete" -> Icons.Outlined.Delete
    "search" -> Icons.Outlined.Search
    "info" -> Icons.Outlined.Info
    "media" -> Icons.Outlined.Photo
    "appearance" -> Icons.Outlined.Palette
    "mute" -> Icons.Outlined.Notifications
    "sound" -> Icons.Outlined.MusicNote
    "clear" -> Icons.Outlined.CleaningServices
    "open" -> Icons.Outlined.OpenInNew
    "rename" -> Icons.Outlined.Edit
    "move" -> Icons.AutoMirrored.Outlined.DriveFileMove
    "favorite" -> Icons.Outlined.Star
    "tags" -> Icons.AutoMirrored.Outlined.Label
    "upload" -> Icons.Outlined.FileUpload
    "link" -> Icons.Outlined.Link
    "camera" -> Icons.Outlined.CameraAlt
    "video" -> Icons.Outlined.Videocam
    "photos" -> Icons.Outlined.Photo
    "files" -> Icons.Outlined.InsertDriveFile
    "folder" -> Icons.Outlined.Folder
    "auto", "saver", "clear-picture" -> Icons.Outlined.HighQuality
    "speaker" -> Icons.AutoMirrored.Outlined.VolumeUp
    "earpiece" -> Icons.Outlined.Phone
    "bluetooth" -> Icons.Outlined.Bluetooth
    "wired" -> Icons.Outlined.Headphones
    "usb" -> Icons.Outlined.Usb
    else -> Icons.Outlined.InsertDriveFile
}
