package com.aird.call.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Outline
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Switch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.aird.MainActivity
import com.aird.call.CallController
import com.aird.call.CallDevices
import com.aird.call.CallPhase
import com.aird.call.DeviceChoice
import com.aird.call.ParticipantVideo
import com.aird.model.AudioKind
import com.aird.model.Option
import com.aird.model.PictureMode
import com.aird.ui.OptionSheet
import com.aird.designsystem.components.Avatar
import com.aird.designsystem.components.avatarBrush
import com.aird.designsystem.motion.AirdMotion
import com.aird.designsystem.theme.LocalAirdColors
import com.aird.ui.LocalAirdReducedMotion
import com.aird.ui.PressIconButton
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.track.RemoteVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoTrack
import io.livekit.android.room.track.video.VideoSinkVisibility
import kotlinx.coroutines.delay
import livekit.org.webrtc.Camera2Enumerator
import livekit.org.webrtc.RendererCommon
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CallScreen() {
    val context = LocalContext.current
    val call by CallController.snapshot.collectAsState()
    val remote by CallController.remoteVideo.collectAsState()
    val local by CallController.localVideo.collectAsState()
    val screen by CallController.screenVideo.collectAsState()
    val participants by CallController.participants.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val swapped by CallController.swapped.collectAsState()
    val collapsed by CallController.tileCollapsed.collectAsState()
    val tile by CallController.tile.collectAsState()
    val inPip by MainActivity.inPip.collectAsState()
    val colors = LocalAirdColors.current
    val scheme = MaterialTheme.colorScheme
    val callBg = if (colors.dark) scheme.surfaceContainerLowest else Color(0xFF0B141A)
    val glass = scheme.scrim.copy(alpha = 0.4f)
    val answer = colors.success
    val answerVideo = colors.online
    val decline = colors.danger
    val onOverlay = Color.White
    var menu by remember { mutableStateOf("") }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteract by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) CallController.setCallMode(context, true)
    }
    val answerWithVideo = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) CallController.accept(context, withCamera = true)
    }
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        MainActivity.suppressPip = false
        (context as? MainActivity)?.updatePipParams()
        val data = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) CallController.beginShare(context, data)
    }
    val localTrack = if (call.cameraOn) local else null
    val self = if (call.sharing) screen ?: localTrack else localTrack
    val full = if (call.mode == "video") {
        if (swapped) self ?: remote else remote ?: self
    } else {
        null
    }
    val tileFeed = if (call.mode != "video" || full == null) null else if (swapped) remote?.takeIf { it != full } else self?.takeIf { it != full }
    val isGroupCall = participants.size > 2
    val live = call.phase == CallPhase.Live
    val peerName = call.peer.ifEmpty { "Aird" }

    LaunchedEffect(call.connectedAt, call.phase) {
        if (call.connectedAt <= 0L || call.phase == CallPhase.Idle) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    LaunchedEffect(call.phase, lastInteract, live) {
        if (!live) {
            controlsVisible = true
            return@LaunchedEffect
        }
        controlsVisible = true
        delay(3_500)
        if (System.currentTimeMillis() - lastInteract >= 3_400) controlsVisible = false
    }

    fun bumpControls() {
        lastInteract = System.currentTimeMillis()
        controlsVisible = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(callBg)
            .pointerInput(live) {
                if (!live) return@pointerInput
                detectTapGestures {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) lastInteract = System.currentTimeMillis()
                }
            },
    ) {
        if (isGroupCall && call.mode == "video") {
            GroupStage(
                participants = participants,
                pinned = call.pinned,
                onPin = { CallController.pin(it) },
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 120.dp),
            )
        } else if (full != null) {
            key("stage") { VideoSurface(full, Modifier.fillMaxSize()) }
        }

        if (!inPip && call.mode != "video" && isGroupCall) {
            VoiceRoster(participants.filter { !it.isLocal }, Modifier.align(Alignment.Center))
        } else if (!inPip && full == null && !isGroupCall) {
            PeerBackdrop(name = peerName, ringing = call.phase == CallPhase.Incoming || call.phase == CallPhase.Outgoing)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                RingingAvatar(
                    name = peerName,
                    ringing = call.phase == CallPhase.Incoming || call.phase == CallPhase.Outgoing,
                    size = 112.dp,
                )
                Text(
                    peerName,
                    color = onOverlay,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 18.dp),
                )
                if (call.phase == CallPhase.Incoming) IncomingKind(call.mode == "video")
                else FadingStatus(call.status, Modifier.padding(top = 6.dp), onOverlay.copy(alpha = 0.78f))
            }
        }

        if (!inPip && full != null && !isGroupCall) {
            val overlay = if (call.status.isNotEmpty() && call.status != "Connected") call.status else ""
            FadingStatus(overlay, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp), onOverlay, 18.sp)
        }

        if (inPip && full == null && call.phase != CallPhase.Idle) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(name = peerName, size = 56.dp)
                Text(peerName, color = onOverlay, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            }
        }

        if (inPip && call.phase != CallPhase.Idle) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(scheme.scrim.copy(alpha = 0.6f)).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PressIconButton(onClick = { (context as? MainActivity)?.hideCallToBackground() }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Hide", tint = onOverlay)
                }
                PressIconButton(
                    onClick = {
                        CallController.expand()
                        (context as? MainActivity)?.leaveCallPip()
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Default.OpenInFull, contentDescription = "Maximize", tint = onOverlay)
                }
            }
        }

        // WhatsApp Style Floating Thumbnail Box (1-on-1 Video Call)
        if (!inPip && !isGroupCall && tileFeed != null && call.phase != CallPhase.Idle) {
            if (collapsed) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(2f)
                        .statusBarsPadding()
                        .padding(top = 56.dp, end = 16.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(scheme.scrim.copy(alpha = 0.7f))
                        .clickable {
                            CallController.restoreTile()
                            bumpControls()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = "Show tile", tint = onOverlay, modifier = Modifier.size(20.dp))
                }
            } else {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(2f)
                        .offset { IntOffset(tile.x.roundToInt(), tile.y.roundToInt()) }
                        .padding(top = 48.dp, end = 16.dp)
                        .size(width = 120.dp, height = 175.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .background(Color.Black, RoundedCornerShape(16.dp))
                        .pointerInput(tileFeed) {
                            var moved = 0f
                            detectDragGestures(
                                onDragStart = { moved = 0f },
                                onDrag = { change, drag ->
                                    change.consume()
                                    moved += abs(drag.x) + abs(drag.y)
                                    val current = CallController.tile.value
                                    CallController.moveTile(current.x + drag.x, current.y + drag.y)
                                    bumpControls()
                                },
                                onDragCancel = {
                                    if (moved < 10f) {
                                        CallController.swapFeeds()
                                        bumpControls()
                                    }
                                },
                                onDragEnd = {
                                    if (moved < 10f) {
                                        CallController.swapFeeds()
                                        bumpControls()
                                    }
                                },
                            )
                        },
                ) {
                    key("self") {
                        VideoSurface(
                            tileFeed,
                            Modifier.fillMaxSize(),
                            corners = 16.dp,
                        )
                    }
                    // Tap-to-swap badge on selfie/thumbnail tile
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Flip,
                                contentDescription = "Tap to swap",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (swapped) peerName else "You",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        "–",
                        color = onOverlay,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clickable {
                                CallController.collapseTile()
                                bumpControls()
                            }
                            .padding(8.dp),
                        fontSize = 22.sp,
                    )
                }
            }
        }

        if (!inPip && call.phase != CallPhase.Idle) {
            val reduced = LocalAirdReducedMotion.current
            AnimatedVisibility(
                visible = controlsVisible || call.phase == CallPhase.Incoming,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = AirdMotion.reveal(reduced),
                exit = AirdMotion.hide(reduced),
            ) {
                Column(
                    Modifier.navigationBarsPadding().padding(bottom = 12.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnimatedVisibility(
                        visible = call.routeHint.isNotEmpty(),
                        enter = AirdMotion.reveal(reduced),
                        exit = AirdMotion.hide(reduced),
                    ) {
                        Text(
                            call.routeHint,
                            color = onOverlay,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(scheme.scrim.copy(alpha = 0.8f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (call.phase == CallPhase.Incoming) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CallButton(answer, Icons.Default.Call, "Answer") { CallController.accept(context, withCamera = false) }
                                Text("Answer", color = onOverlay, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                            if (call.mode == "video") {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CallButton(answerVideo, Icons.Default.Videocam, "Video") {
                                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                        if (granted) CallController.accept(context, withCamera = true) else answerWithVideo.launch(Manifest.permission.CAMERA)
                                    }
                                    Text("Video", color = onOverlay, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CallButton(decline, Icons.Default.CallEnd, "Decline") { CallController.decline(context) }
                                Text("Decline", color = onOverlay, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                        } else {
                            val activeRoute = call.routes.firstOrNull { it.active }
                            val audioIcon = when (activeRoute?.kind) {
                                AudioKind.Speaker -> Icons.AutoMirrored.Filled.VolumeUp
                                AudioKind.Bluetooth, AudioKind.Wired, AudioKind.Usb -> Icons.Default.Headphones
                                else -> Icons.Default.Phone
                            }
                            val audioName = activeRoute?.name ?: when (call.output) {
                                "speaker" -> "Speaker"
                                "earpiece" -> "Earpiece"
                                else -> "Audio"
                            }
                            CallControl(glass, if (call.muted) Icons.Default.MicOff else Icons.Default.Mic, "Mute", onOverlay) {
                                CallController.toggleMute()
                                bumpControls()
                            }
                            CallControl(glass, audioIcon, audioName, onOverlay) {
                                bumpControls()
                                menu = if (menu == "audio") "" else "audio"
                            }
                            CallControl(glass, if (call.cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff, "Camera", onOverlay) {
                                bumpControls()
                                if (call.mode == "video") CallController.toggleCamera()
                                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    CallController.setCallMode(context, true)
                                } else {
                                    cameraPermission.launch(Manifest.permission.CAMERA)
                                }
                            }
                            CallControl(glass, Icons.Default.Cameraswitch, "Flip", onOverlay) {
                                bumpControls()
                                if (call.cameraOn) CallController.switchCamera(context)
                            }
                            CallControl(decline, Icons.Default.CallEnd, "End", onOverlay) { CallController.hangUp(context) }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = (controlsVisible || call.phase == CallPhase.Incoming) &&
                    (call.phase == CallPhase.Live || call.phase == CallPhase.Joining || call.phase == CallPhase.Outgoing),
                modifier = Modifier.align(Alignment.TopStart),
                enter = AirdMotion.reveal(reduced),
                exit = AirdMotion.hide(reduced),
            ) {
                val seconds = if (call.connectedAt > 0L) ((now - call.connectedAt) / 1000).coerceAtLeast(0) else 0L
                val duration = if (call.connectedAt > 0L) "%d:%02d".format(seconds / 60, seconds % 60) else ""
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallButton(glass, Icons.Default.KeyboardArrowDown, "Minimize") {
                        bumpControls()
                        CallController.minimize()
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(peerName, color = onOverlay, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (duration.isNotEmpty()) {
                            Text(duration, color = onOverlay.copy(alpha = 0.8f), fontSize = 12.sp)
                        }
                    }
                    TextButton(onClick = {
                        bumpControls()
                        menu = if (menu == "picture") "" else "picture"
                    }) {
                        Text("Picture", color = onOverlay, fontSize = 14.sp)
                    }
                }
            }
        }
        if (menu == "audio") {
            OptionSheet(
                title = "Audio",
                options = call.routes.map { route ->
                    Option(
                        id = route.id,
                        title = route.name,
                        detail = when (route.kind) {
                            AudioKind.Bluetooth -> "Bluetooth"
                            AudioKind.Wired -> "Wired"
                            AudioKind.Usb -> "USB"
                            else -> ""
                        },
                        selected = route.active,
                    )
                },
                onDismiss = { menu = "" },
                onPick = { option ->
                    menu = ""
                    val choice = CallDevices.audioOutputs(context, CallController.room()).firstOrNull { it.id == option.id }
                        ?: return@OptionSheet
                    CallController.chooseOutput(context, choice)
                    bumpControls()
                },
            )
        }
        if (menu == "picture") {
            OptionSheet(
                title = "Picture",
                options = listOf(
                    Option("auto", "Auto", "Adapts", call.picture.mode == PictureMode.Auto),
                    Option("saver", "Saver", "Uses less data", call.picture.mode == PictureMode.Saver),
                    Option("clear", "Clear", "Sharper", call.picture.mode == PictureMode.Clear),
                    Option("share", if (call.sharing) "Stop sharing" else "Share screen"),
                ),
                onDismiss = { menu = "" },
                onPick = { option ->
                    menu = ""
                    if (option.id == "share") {
                        if (call.sharing) {
                            CallController.stopShare(context)
                        } else {
                            MainActivity.suppressPip = true
                            (context as? MainActivity)?.updatePipParams()
                            try {
                                capture.launch(context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
                            } catch (_: Exception) {
                                MainActivity.suppressPip = false
                                (context as? MainActivity)?.updatePipParams()
                            }
                        }
                    } else {
                        CallController.setPicture(
                            when (option.id) {
                                "saver" -> PictureMode.Saver
                                "clear" -> PictureMode.Clear
                                else -> PictureMode.Auto
                            },
                        )
                    }
                },
                footer = {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Noise suppression", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = call.picture.noiseSuppression,
                            onCheckedChange = { CallController.setNoise(it) },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun GroupStage(
    participants: List<ParticipantVideo>,
    pinned: String,
    onPin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stage = participants.firstOrNull { it.identity == pinned }
        ?: participants.firstOrNull { it.isSpeaking }
        ?: participants.firstOrNull()
    val strip = participants.filter { it.identity != stage?.identity }
    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (stage?.videoTrack != null) VideoSurface(stage.videoTrack, Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Avatar(name = stage?.name ?: "Aird", size = 96.dp) }
            if (stage?.isMuted == true) {
                Icon(Icons.Default.MicOff, contentDescription = "Muted", tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
            }
        }
        if (strip.isNotEmpty()) {
            LazyRow(Modifier.fillMaxWidth().height(96.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(strip, key = { it.identity }) { person ->
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier
                            .width(72.dp)
                            .fillMaxHeight()
                            .clip(shape)
                            .then(if (person.isSpeaking) Modifier.border(2.dp, LocalAirdColors.current.online, shape) else Modifier)
                            .clickable { onPin(person.identity) },
                    ) {
                        if (person.videoTrack != null) VideoSurface(person.videoTrack, Modifier.fillMaxSize(), corners = 12.dp)
                        else Box(Modifier.fillMaxSize().background(Color(0xFF141F28)), contentAlignment = Alignment.Center) {
                            Avatar(name = person.name, size = 36.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceRoster(people: List<ParticipantVideo>, modifier: Modifier = Modifier) {
    LazyRow(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(people, key = { it.identity }) { person ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(name = person.name, size = 72.dp, ring = if (person.isSpeaking) LocalAirdColors.current.online else null)
                Text(person.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp).width(80.dp))
            }
        }
    }
}

@Composable
private fun GroupVideoGrid(
    participants: List<ParticipantVideo>,
    modifier: Modifier = Modifier,
) {
    val onlineColor = LocalAirdColors.current.online
    val columns = if (participants.size <= 4) 2 else 3
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(participants, key = { it.identity }) { p ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.85f)
                    .clip(RoundedCornerShape(16.dp))
                    .then(
                        if (p.isSpeaking) Modifier.border(2.5.dp, onlineColor, RoundedCornerShape(16.dp))
                        else Modifier.border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                    )
                    .background(Color(0xFF141F28)),
            ) {
                if (p.videoTrack != null) {
                    VideoSurface(p.videoTrack, Modifier.fillMaxSize(), corners = 16.dp)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Avatar(name = p.name, size = 64.dp)
                    }
                }

                // Participant Name Tag Overlay
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = p.name,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (p.isMuted) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.MicOff,
                                contentDescription = "Muted",
                                tint = Color.Red.copy(alpha = 0.9f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnhancementsMenu(
    open: Boolean,
    noiseCancel: Boolean,
    autoOpt: Boolean,
    onDismiss: () -> Unit,
    onToggleNoise: () -> Unit,
    onToggleOpt: () -> Unit,
) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("LiveKit Features", fontWeight = FontWeight.Bold) },
            onClick = {},
            enabled = false,
        )
        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Noise Cancellation")
                    Spacer(Modifier.weight(1f))
                    if (noiseCancel) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            },
            onClick = {
                onToggleNoise()
                onDismiss()
            },
        )
        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto Video Optimization")
                    Spacer(Modifier.weight(1f))
                    if (autoOpt) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            },
            onClick = {
                onToggleOpt()
                onDismiss()
            },
        )
    }
}

@Composable
private fun PeerBackdrop(name: String, ringing: Boolean) {
    val dark = LocalAirdColors.current.dark
    val brush = remember(name, dark) { avatarBrush(name, dark) }
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(48.dp) else Modifier)
                .background(brush)
                .graphicsLayer { alpha = 0.55f },
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            scheme.scrim.copy(alpha = 0.35f),
                            scheme.scrim.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )
        if (ringing && Build.VERSION.SDK_INT < 31) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.primary.copy(alpha = 0.08f)),
            )
        }
    }
}

@Composable
private fun RingingAvatar(name: String, ringing: Boolean, size: Dp) {
    val reduced = LocalAirdReducedMotion.current
    val ring = LocalAirdColors.current.online
    val transition = rememberInfiniteTransition(label = "ringPulse")
    val animated by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            tween(900, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "ringScale",
    )
    val pulse = if (ringing && !reduced) animated else 1f
    Box(contentAlignment = Alignment.Center) {
        if (ringing) {
            Box(
                Modifier
                    .size(size + 18.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        alpha = if (reduced) 0.55f else (1.4f - pulse).coerceIn(0.25f, 0.7f)
                    }
                    .border(3.dp, ring.copy(alpha = 0.7f), CircleShape),
            )
        }
        Avatar(name = name, size = size, ring = if (ringing) ring else null)
    }
}

@Composable
fun CallBubble() {
    val call by CallController.snapshot.collectAsState()
    val remote by CallController.remoteVideo.collectAsState()
    val local by CallController.localVideo.collectAsState()
    val screen by CallController.screenVideo.collectAsState()
    val swapped by CallController.swapped.collectAsState()
    val bubble by CallController.bubble.collectAsState()
    val context = LocalContext.current
    val colors = LocalAirdColors.current
    val self = if (call.sharing) screen ?: local else local
    val feed = if (swapped) self ?: remote else remote ?: self
    val peerName = call.peer.ifEmpty { "Aird" }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 72.dp)
                .offset { IntOffset(bubble.x.roundToInt(), bubble.y.roundToInt()) }
                .size(width = 104.dp, height = 180.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black),
        ) {
            val drag = Modifier.pointerInput(feed) {
                var moved = 0f
                detectDragGestures(
                    onDragStart = { moved = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        moved += abs(dragAmount.x) + abs(dragAmount.y)
                        val current = CallController.bubble.value
                        CallController.moveBubble(current.x + dragAmount.x, current.y + dragAmount.y)
                    },
                    onDragEnd = { if (moved < 12f) CallController.expand() },
                )
            }
            if (feed != null) {
                VideoSurface(feed, Modifier.fillMaxSize().then(drag), corners = 20.dp)
            } else {
                Box(Modifier.fillMaxSize().then(drag), contentAlignment = Alignment.Center) {
                    Avatar(name = peerName, size = 48.dp)
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PressIconButton(onClick = CallController::toggleMute, modifier = Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))) {
                    Icon(if (call.muted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = "Mute", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                PressIconButton(onClick = { CallController.hangUp(context) }, modifier = Modifier.size(32.dp).clip(CircleShape).background(colors.danger)) {
                    Icon(Icons.Default.CallEnd, contentDescription = "End", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AudioMenu(
    open: Boolean,
    devices: List<DeviceChoice>,
    onDismiss: () -> Unit,
    onSelect: (DeviceChoice) -> Unit,
) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("Audio Output", fontWeight = FontWeight.Bold) }, onClick = {}, enabled = false)
        devices.forEach { device ->
            val icon = when {
                device.label.contains("Bluetooth", true) -> "🎧 "
                device.label.contains("Speaker", true) -> "🔊 "
                device.label.contains("Earpiece", true) -> "👂 "
                else -> "🎧 "
            }
            DropdownMenuItem(
                text = { Text("$icon${device.label}") },
                onClick = { onSelect(device) },
            )
        }
    }
}

@Composable
private fun IncomingKind(video: Boolean) {
    val colors = LocalAirdColors.current
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (video) "Video call" else "Voice call",
            color = if (video) scheme.onTertiaryContainer else Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 14.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (video) scheme.tertiaryContainer else colors.online.copy(alpha = 0.85f))
                .padding(horizontal = 18.dp, vertical = 8.dp),
        )
        Text(
            if (video) "Answer keeps your camera off" else "Voice only. Your camera stays off",
            color = if (video) scheme.tertiaryContainer else Color.White.copy(alpha = 0.78f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun CallButton(color: Color, icon: ImageVector, label: String, size: Dp = 48.dp, onClick: () -> Unit) {
    PressIconButton(onClick = onClick, modifier = Modifier.size(size).clip(CircleShape).background(color)) {
        Icon(icon, contentDescription = label, tint = Color.White)
    }
}

@Composable
private fun CallControl(color: Color, icon: ImageVector, label: String, labelColor: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp)) {
        CallButton(color, icon, label, 56.dp, onClick)
        Text(
            label,
            color = labelColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun FadingStatus(text: String, modifier: Modifier = Modifier, color: Color, fontSize: TextUnit = TextUnit.Unspecified) {
    val reduced = LocalAirdReducedMotion.current
    val outcome = text == "Connected" || text == "Call declined" || text == "Call ended"
    var shown by remember { mutableStateOf(if (reduced || !outcome) text else "") }
    LaunchedEffect(text) { shown = text }
    AnimatedContent(
        targetState = shown,
        modifier = modifier,
        transitionSpec = { AirdMotion.through(reduced) },
        label = "callStatus",
    ) { value ->
        if (value.isNotEmpty()) Text(value, color = color, fontSize = fontSize)
    }
}

@Composable
private fun VideoSurface(
    track: VideoTrack,
    modifier: Modifier,
    mirror: Boolean? = null,
    fit: Boolean = false,
    corners: Dp = 0.dp,
) {
    val context = LocalContext.current
    val call by CallController.snapshot.collectAsState()
    val localVideo by CallController.localVideo.collectAsState()
    val screenVideo by CallController.screenVideo.collectAsState()
    val room = CallController.room()
    val radiusPx = with(LocalDensity.current) { corners.toPx() }
    val visibility = remember(track) { ComposeVideoVisibility() }
    var renderer by remember { mutableStateOf<TextureViewRenderer?>(null) }
    var boundTrack by remember { mutableStateOf<VideoTrack?>(null) }

    val shouldMirror = remember(track, mirror, call.cameraId, localVideo, screenVideo) {
        if (mirror != null) {
            mirror
        } else if (track == localVideo && track != screenVideo) {
            val cid = call.cameraId
            if (cid.isNotEmpty()) {
                try {
                    val enumerator = Camera2Enumerator(context)
                    !enumerator.isBackFacing(cid)
                } catch (_: Exception) {
                    true
                }
            } else {
                true
            }
        } else {
            false
        }
    }

    val scalingType = if (fit || track == screenVideo) {
        RendererCommon.ScalingType.SCALE_ASPECT_FIT
    } else {
        RendererCommon.ScalingType.SCALE_ASPECT_FILL
    }

    fun bindTrack(view: TextureViewRenderer, next: VideoTrack) {
        if (boundTrack === next) return
        boundTrack?.removeRenderer(view)
        boundTrack = next
        if (next is RemoteVideoTrack) next.addRenderer(view, visibility)
        else next.addRenderer(view)
    }

    DisposableEffect(track, visibility) {
        onDispose {
            visibility.onDispose()
            renderer?.let { view -> boundTrack?.removeRenderer(view) }
            boundTrack = null
        }
    }

    if (room == null) {
        Box(modifier.background(Color.Black))
        return
    }

    AndroidView(
        modifier = modifier.onGloballyPositioned { visibility.onGloballyPositioned(it) },
        factory = { ctx ->
            TextureViewRenderer(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                room.initVideoRenderer(this)
                setEnableHardwareScaler(false)
                setScalingType(scalingType)
                setMirror(shouldMirror)
                applyCorners(radiusPx)
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> v.invalidateOutline() }
                bindTrack(this, track)
                renderer = this
            }
        },
        update = { view ->
            view.applyCorners(radiusPx)
            view.setScalingType(scalingType)
            view.setMirror(shouldMirror)
            bindTrack(view, track)
            renderer = view
        },
        onRelease = { view ->
            boundTrack?.removeRenderer(view)
            boundTrack = null
            view.release()
            if (renderer === view) renderer = null
        },
    )
}

/** Compose-aware visibility so LiveKit adaptiveStream actually starts remote video. */
private class ComposeVideoVisibility : VideoSinkVisibility() {
    private var coordinates: LayoutCoordinates? = null
    private var lastVisible = false
    private var lastSize = Track.Dimensions(0, 0)

    override fun isVisible(): Boolean {
        val coords = coordinates ?: return false
        return coords.isAttached && coords.size.width != 0 && coords.size.height != 0
    }

    override fun size(): Track.Dimensions {
        val coords = coordinates ?: return Track.Dimensions(0, 0)
        return Track.Dimensions(coords.size.width, coords.size.height)
    }

    fun onGloballyPositioned(layoutCoordinates: LayoutCoordinates) {
        coordinates = layoutCoordinates
        val visible = isVisible()
        val nextSize = size()
        if (lastVisible != visible || lastSize != nextSize) notifyChanged()
        lastVisible = visible
        lastSize = nextSize
    }

    fun onDispose() {
        if (coordinates == null) return
        coordinates = null
        notifyChanged()
    }
}

private fun View.applyCorners(radiusPx: Float) {
    if (radiusPx <= 0f) {
        clipToOutline = false
        outlineProvider = ViewOutlineProvider.BACKGROUND
        return
    }
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }
}
