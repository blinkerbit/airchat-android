package com.aird.chat.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.aird.chat.data.CollabRepository
import com.aird.chat.data.ConversationPrefs
import com.aird.chat.data.DraftStore
import com.aird.chat.model.formatDateHeader
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import com.aird.SharedContent
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.aird.designsystem.effects.SoundFx
import com.aird.designsystem.haptics.LocalAirdHaptics
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aird.AppLock
import com.aird.MainActivity
import com.aird.call.CallController
import com.aird.call.CallPhase
import com.aird.AirdConnectionService
import com.aird.chat.data.ChatNotifier
import com.aird.chat.data.ChatRepository
import com.aird.chat.model.ChatAttachment
import com.aird.chat.model.ChatMessage
import com.aird.chat.model.ChatPin
import com.aird.chat.data.UnreadBadge
import com.aird.chat.model.Conversation
import com.aird.chat.model.filterConversations
import com.aird.chat.model.seenLabel
import com.aird.session.AirdSocket
import com.aird.session.Session
import com.aird.theme.AirdPalettes
import com.aird.theme.ThemeStore
import com.aird.ui.LocalAirdReducedMotion
import com.aird.ui.airdEnter
import com.aird.ui.airdExit
import com.aird.ui.PressIconButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
private fun SearchRollBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        focus.requestFocus()
    }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close search")
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(placeholder) },
                modifier = Modifier.weight(1f).focusRequester(focus),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatHome(model: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val conversations by model.conversations.collectAsState()
    val active by model.activeId.collectAsState()
    val error by model.error.collectAsState()
    val linkFailed by AirdSocket.failed.collectAsState()
    val call by CallController.snapshot.collectAsState()
    val pip by MainActivity.inPip.collectAsState()
    val backgroundOnly by CallController.backgroundOnly.collectAsState()
    val pending by ChatRepository.pendingOpen.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var addMember by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var chatSearchActive by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var groupInfo by remember { mutableStateOf(false) }
    var confirmDeleteChat by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf(false) }
    var lists by remember { mutableStateOf(false) }
    var polls by remember { mutableStateOf(false) }
    var filePath by remember { mutableStateOf("") }
    var search by remember { mutableStateOf(false) }
    var shared by remember { mutableStateOf(false) }
    var keys by remember { mutableStateOf(false) }
    var enhanced by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val themeId = ThemeStore.prefs.collectAsState().value.paletteId
    val locked by AppLock.locked.collectAsState()
    val wantSearch by MainActivity.openSearch.collectAsState()
    val wantLists by MainActivity.openLists.collectAsState()
    val secureRooms by EnhancedSecureHub.summaries.collectAsState()
    val secureClose by EnhancedSecureHub.closeWindow.collectAsState()
    val openChat = conversations.firstOrNull { it.id == active }
    val wide = LocalConfiguration.current.screenWidthDp >= 720
    val overlay = files || lists || polls || search || shared || keys || enhanced || settings
    val density = LocalDensity.current
    var homeOrigin by remember { mutableStateOf(Offset.Zero) }
    var lift by remember { mutableStateOf<BubbleLift?>(null) }
    fun onListDrag(id: String, root: Offset, phase: BubblePhase) {
        when (phase) {
            BubblePhase.Hold, BubblePhase.Move -> lift = BubbleLift(id, root)
            BubblePhase.Cancel -> lift = null
            BubblePhase.Drop -> {
                lift = null
                conversations.firstOrNull { it.id == id }?.let { ChatNotifier.showBubble(context, it) }
            }
        }
    }

    LaunchedEffect(Unit) {
        EnhancedSecureHub.ensureStarted()
        model.refresh()
    }
    LaunchedEffect(secureClose) {
        if (secureClose > 0) enhanced = false
    }
    DisposableEffect(Unit) {
        onDispose { MainActivity.secureChat.value = false }
    }
    LaunchedEffect(enhanced) { MainActivity.secureChat.value = enhanced }
    LaunchedEffect(conversations) {
        UnreadBadge.apply(context, conversations.sumOf { it.unread })
    }
    LaunchedEffect(pending, locked) {
        if (locked || pending.isEmpty()) return@LaunchedEffect
        val id = pending
        ChatRepository.consumePending()
        model.open(id)
    }
    LaunchedEffect(wantLists, locked) {
        if (!wantLists || locked) return@LaunchedEffect
        MainActivity.openLists.value = false
        files = false
        polls = false
        lists = true
    }
    LaunchedEffect(wantSearch, locked, wide) {
        if (!wantSearch || locked) return@LaunchedEffect
        MainActivity.openSearch.value = false
        if (active.isNotEmpty() && !wide) model.back()
        searchActive = true
    }
    BackHandler(enabled = (searchActive || chatSearchActive) && !overlay) {
        searchActive = false
        searchQuery = ""
        chatSearchActive = false
        chatSearchQuery = ""
    }
    LaunchedEffect(active, wide) {
        sheet = false
        menu = false
        themeMenu = false
        addMember = false
        confirmLeave = false
        groupInfo = false
        confirmDeleteChat = false
        if (active.isNotEmpty() && !wide) {
            searchActive = false
            searchQuery = ""
        } else if (active.isEmpty()) {
            chatSearchActive = false
            chatSearchQuery = ""
        }
    }

    Box(
        Modifier.fillMaxSize().onGloballyPositioned { homeOrigin = it.positionInRoot() },
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            val roll = when {
                searchActive && (active.isEmpty() || wide) -> "home"
                active.isNotEmpty() && chatSearchActive -> "thread"
                else -> "bar"
            }
            val reducedBar = LocalAirdReducedMotion.current
            AnimatedContent(
                targetState = roll,
                transitionSpec = {
                    if (reducedBar) {
                        fadeIn(tween(80)) togetherWith fadeOut(tween(80))
                    } else if (targetState == "bar") {
                        (fadeIn(tween(200)) + slideInHorizontally(tween(280)) { -it / 5 }) togetherWith
                            (fadeOut(tween(180)) + slideOutHorizontally(tween(300)) { it })
                    } else {
                        (fadeIn(tween(160)) + slideInHorizontally(tween(320)) { it }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -it / 5 })
                    }
                },
                label = "searchRoll",
            ) { state ->
            if (state == "bar") TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                title = {
                    if (active.isEmpty()) {
                        Text("Aird Chat", fontWeight = FontWeight.Bold)
                    } else {
                        Box(Modifier.clickable(enabled = openChat?.kind == "group") { if (openChat?.kind == "group") groupInfo = true }) {
                            ThreadTitle(openChat, model)
                        }
                    }
                },
                navigationIcon = {
                    if (active.isNotEmpty()) {
                        IconButton(onClick = model::back) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (active.isEmpty()) {
                        IconButton(onClick = {
                            files = false
                            polls = false
                            lists = true
                        }) {
                            Icon(Icons.Default.Checklist, contentDescription = "Lists")
                        }
                        Box {
                            IconButton(onClick = { themeMenu = true }) {
                                Icon(Icons.Default.Palette, contentDescription = "Theme")
                            }
                            DropdownMenu(expanded = themeMenu, onDismissRequest = { themeMenu = false }) {
                                AirdPalettes.all.forEach { palette ->
                                    DropdownMenuItem(
                                        text = { Text(if (palette.id == themeId) "${palette.label}  •" else palette.label) },
                                        onClick = {
                                            ThemeStore.setPalette(context, palette.id)
                                            themeMenu = false
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = {
                            lists = false
                            polls = false
                            filePath = ""
                            files = true
                        }) {
                            Icon(Icons.Outlined.Description, contentDescription = "Files")
                        }
                        IconButton(onClick = { searchActive = !searchActive; if (!searchActive) searchQuery = "" }) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = { sheet = true }) { Icon(Icons.Default.Add, contentDescription = "New chat") }
                        val reducedMenu = LocalAirdReducedMotion.current
                        val menuTurn by animateFloatAsState(
                            targetValue = if (menu) 90f else 0f,
                            animationSpec = if (reducedMenu) tween(80) else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            label = "menuTurn",
                        )
                        Box {
                            IconButton(onClick = { menu = !menu }) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = "Menu",
                                    modifier = Modifier.graphicsLayer { rotationZ = if (reducedMenu) 0f else menuTurn },
                                )
                            }
                            HomeOverflowMenu(
                                expanded = menu,
                                reduced = reducedMenu,
                                onDismiss = { menu = false },
                                destructive = "Sign out",
                                items = listOf(
                                    "Lists" to { files = false; polls = false; lists = true },
                                    "Polls" to { files = false; lists = false; polls = true },
                                    "Files" to { lists = false; polls = false; filePath = ""; files = true },
                                    "Super Search" to { search = true },
                                    "Shared with me" to { shared = true },
                                    "Key backup" to { keys = true },
                                    "Enhanced secure" to {
                                        EnhancedSecureHub.reveal()
                                        EnhancedSecureHub.ensureStarted()
                                        enhanced = true
                                    },
                                    "Settings" to { settings = true },
                                    "Sign out" to { Session.signOut(context) },
                                ),
                            )
                        }
                    } else {
                        CallButtons(active, openChat?.name().orEmpty())
                        IconButton(onClick = { chatSearchActive = !chatSearchActive; if (!chatSearchActive) chatSearchQuery = "" }) {
                            Icon(Icons.Default.Search, contentDescription = "Search messages")
                        }
                        val reducedMenu = LocalAirdReducedMotion.current
                        val menuTurn by animateFloatAsState(
                            targetValue = if (menu) 90f else 0f,
                            animationSpec = if (reducedMenu) tween(80) else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            label = "chatMenuTurn",
                        )
                        val soundEnabled = ConversationPrefs.isSoundEnabled(context, active)
                        Box {
                            IconButton(onClick = { menu = !menu }) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = "Menu",
                                    modifier = Modifier.graphicsLayer { rotationZ = if (reducedMenu) 0f else menuTurn },
                                )
                            }
                            HomeOverflowMenu(
                                expanded = menu,
                                reduced = reducedMenu,
                                onDismiss = { menu = false },
                                destructive = "Delete conversation",
                                items = buildList {
                                    add((if (openChat?.muted == true) "Unmute" else "Mute") to { model.mute(openChat?.muted != true) })
                                    add((if (soundEnabled) "Mute sound" else "Unmute sound") to {
                                        ConversationPrefs.setSoundEnabled(context, active, !soundEnabled)
                                    })
                                    if (openChat?.kind == "dm" && openChat.peer.isNotBlank()) {
                                        add("Enhanced Secure Chat" to {
                                            EnhancedSecureHub.reveal()
                                            EnhancedSecureHub.ensureStarted()
                                            EnhancedSecureHub.start(openChat.peer)
                                            enhanced = true
                                        })
                                    }
                                    add("Clear on this device" to { model.clearLocalChat(active) })
                                    if (openChat?.kind == "group") {
                                        add("Group info" to { groupInfo = true })
                                        add("Add member" to { addMember = true })
                                        add("Leave group" to { confirmLeave = true })
                                    }
                                    add("Delete conversation" to { confirmDeleteChat = true })
                                },
                            )
                        }
                    }
                },
            )
            else SearchRollBar(
                value = if (state == "home") searchQuery else chatSearchQuery,
                onValueChange = { if (state == "home") searchQuery = it else chatSearchQuery = it },
                placeholder = if (state == "home") "Search conversations…" else "Search messages…",
                onClose = {
                    if (state == "home") {
                        searchActive = false
                        searchQuery = ""
                    } else {
                        chatSearchActive = false
                        chatSearchQuery = ""
                    }
                },
            )
            }
        },
    ) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (call.minimized && call.phase != CallPhase.Idle && !pip && (call.mode != "video" || backgroundOnly)) {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary).clickable { CallController.expand() }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    Text(
                        if (call.mode == "video") "Video call with ${call.peer}" else "Voice call with ${call.peer}",
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(start = 10.dp).weight(1f),
                    )
                    Text("Return", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
            val banner = error.ifEmpty { if (linkFailed) "Can't reach server" else "" }
            if (banner.isNotEmpty()) {
                Text(banner, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            val reduced = LocalAirdReducedMotion.current
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    ConversationList(
                        conversations,
                        model,
                        searchQuery,
                        selectedId = active,
                        modifier = Modifier.weight(0.38f).fillMaxHeight(),
                        onBubbleDrag = { id, root, phase -> onListDrag(id, root, phase) },
                        secure = secureRooms,
                        onSecure = { roomId ->
                            EnhancedSecureHub.reveal()
                            EnhancedSecureHub.show(roomId)
                            enhanced = true
                        },
                        onEnhanced = { peer ->
                            EnhancedSecureHub.reveal()
                            EnhancedSecureHub.ensureStarted()
                            EnhancedSecureHub.start(peer)
                            enhanced = true
                        },
                    )
                    Box(Modifier.weight(0.62f).fillMaxHeight()) {
                        if (active.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "Select a conversation",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        } else {
                            Thread(model, openChat, chatSearchQuery)
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = active.isEmpty(),
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (reduced) {
                            ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
                        } else {
                            ContentTransform(fadeIn(tween(200)), fadeOut(tween(180)), sizeTransform = null)
                        }
                    },
                    label = "conversation",
                ) { showList ->
                    if (showList) {
                        ConversationList(
                            conversations,
                            model,
                            searchQuery,
                            onBubbleDrag = { id, root, phase -> onListDrag(id, root, phase) },
                            secure = secureRooms,
                            onSecure = { roomId ->
                                EnhancedSecureHub.reveal()
                                EnhancedSecureHub.show(roomId)
                                enhanced = true
                            },
                            onEnhanced = { peer ->
                                EnhancedSecureHub.reveal()
                                EnhancedSecureHub.ensureStarted()
                                EnhancedSecureHub.start(peer)
                                enhanced = true
                            },
                        )
                    } else Thread(model, openChat, chatSearchQuery)
                }
            }
        }
    }
    val pendingShare by MainActivity.sharedContent.collectAsState()
    if (sheet) NewChatSheet(model, onDismiss = { sheet = false })
    if (addMember && openChat?.kind == "group") {
        AddMemberDialog(model, onDismiss = { addMember = false })
    }
    openChat?.takeIf { groupInfo }?.let { conversation ->
        GroupInfoSheet(
            conversation = conversation,
            model = model,
            onDismiss = { groupInfo = false },
            onAddMember = { addMember = true },
            onLeave = {
                groupInfo = false
                confirmLeave = true
            },
        )
    }
    if (confirmLeave && openChat?.kind == "group") {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave group") },
            text = { Text("Leave this group?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    model.leaveGroup()
                }) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
    if (confirmDeleteChat) {
        AlertDialog(
            onDismissRequest = { confirmDeleteChat = false },
            title = { Text("Delete conversation") },
            text = { Text("Delete this conversation?") },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteConversation(active) { ok ->
                        if (ok) {
                            confirmDeleteChat = false
                            model.back()
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteChat = false }) { Text("Cancel") } },
        )
    }
    if (!locked) {
        pendingShare?.let { sharedContent ->
            ShareToAirdSheet(shared = sharedContent, model = model, onDismiss = { MainActivity.sharedContent.value = null })
        }
    }
    AnimatedVisibility(visible = files, enter = airdEnter(), exit = airdExit()) {
        AirdFilesScreen(startPath = filePath, onBack = { files = false })
    }
    AnimatedVisibility(visible = lists, enter = airdEnter(), exit = airdExit()) {
        AirdListsScreen(onBack = { lists = false })
    }
    AnimatedVisibility(visible = polls, enter = airdEnter(), exit = airdExit()) {
        AirdPollsScreen(onBack = { polls = false })
    }
    AnimatedVisibility(visible = search, enter = airdEnter(), exit = airdExit()) {
        AirdSuperSearchScreen(
            startPath = "",
            onBack = { search = false },
            onOpenPath = { path ->
                filePath = path
                files = true
                search = false
            },
        )
    }
    AnimatedVisibility(visible = shared, enter = airdEnter(), exit = airdExit()) {
        SharedWithMeScreen(onBack = { shared = false })
    }
    if (keys) KeyBackupSheet(onDismiss = { keys = false })
    AnimatedVisibility(visible = enhanced, enter = airdEnter(), exit = airdExit()) {
        EnhancedSecureScreen(onBack = {
            EnhancedSecureHub.leaveWindow()
            enhanced = false
        })
    }
    if (settings) AppSettingsSheet(onDismiss = { settings = false })
    BackHandler(enabled = shared) { shared = false }
    BackHandler(enabled = keys) { keys = false }
    BackHandler(enabled = enhanced) {
        EnhancedSecureHub.leaveWindow()
        enhanced = false
    }
    lift?.let { drag ->
        val conversation = conversations.firstOrNull { it.id == drag.id }
        if (conversation != null) {
            val local = drag.root - homeOrigin
            val half = with(density) { 32.dp.toPx() }
            Box(
                Modifier
                    .offset { IntOffset((local.x - half).roundToInt(), (local.y - half).roundToInt()) }
                    .size(64.dp)
                    .graphicsLayer { alpha = 0.92f },
            ) {
                Avatar(conversation.name(), 64, isOnline = conversation.online)
            }
        }
    }
    }
}

@Composable
private fun HomeOverflowMenu(
    expanded: Boolean,
    reduced: Boolean,
    onDismiss: () -> Unit,
    items: List<Pair<String, () -> Unit>>,
    destructive: String? = null,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return
    val y = with(LocalDensity.current) { 40.dp.roundToPx() }
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, y),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = state,
            enter = if (reduced) {
                fadeIn(tween(120))
            } else {
                fadeIn(tween(140)) + scaleIn(
                    initialScale = 0.84f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                )
            },
            exit = if (reduced) fadeOut(tween(80)) else fadeOut(tween(110)) + scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = tween(130),
            ),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 12.dp,
                tonalElevation = 3.dp,
            ) {
                Column(
                    Modifier
                        .width(236.dp)
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                ) {
                    items.forEach { (label, action) ->
                        val parting = destructive != null && label == destructive
                        if (parting) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(
                            label,
                            color = if (parting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    action()
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadTitle(conversation: Conversation?, model: ChatViewModel) {
    val presence by model.presence.collectAsState()

    val isPeerOnline = if (conversation != null && conversation.kind == "dm") {
        presence[conversation.peer] ?: presence[conversation.peer.lowercase()] ?: conversation.online
    } else false

    val onlineCount = if (conversation?.kind == "group") {
        conversation.members.count { member ->
            presence[member.username] ?: presence[member.username.lowercase()] ?: member.online
        }
    } else 0

    val subtitle = when {
        conversation == null -> "end-to-end encrypted"
        conversation.kind == "group" -> {
            val muted = if (conversation.muted) " · muted" else ""
            "${conversation.members.size} members · $onlineCount online$muted"
        }
        else -> {
            val muted = if (conversation.muted) " · muted" else ""
            if (isPeerOnline) "Online$muted" else "Offline$muted"
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(conversation?.name().orEmpty(), 38, isOnline = isPeerOnline)
        Column(Modifier.padding(start = 10.dp)) {
            Text(conversation?.name() ?: "Chat", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                fontSize = 12.sp,
                fontWeight = if (isPeerOnline) FontWeight.Medium else FontWeight.Normal,
                color = if (isPeerOnline) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

private val AvatarGradients = listOf(
    listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)), // Indigo -> Violet
    listOf(Color(0xFF059669), Color(0xFF14B8A6)), // Emerald -> Teal
    listOf(Color(0xFFD97706), Color(0xFFF43F5E)), // Amber -> Rose
    listOf(Color(0xFF0284C7), Color(0xFF3B82F6)), // Sky -> Blue
    listOf(Color(0xFFC026D3), Color(0xFFEC4899)), // Fuchsia -> Pink
    listOf(Color(0xFFEA580C), Color(0xFFF59E0B)), // Orange -> Amber
    listOf(Color(0xFF0891B2), Color(0xFF10B981)), // Cyan -> Emerald
    listOf(Color(0xFF9333EA), Color(0xFF4F46E5)), // Purple -> Indigo
)

@Composable
private fun Avatar(name: String, size: Int, isOnline: Boolean = false) {
    val hash = kotlin.math.abs(name.hashCode())
    val gradientColors = AvatarGradients[hash % AvatarGradients.size]
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        .take(2).map { it.first().uppercase() }.joinToString("")
        .ifEmpty { name.take(1).uppercase().ifEmpty { "?" } }

    Box(
        modifier = Modifier.size(size.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.linearGradient(gradientColors))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size * 0.38).sp,
                letterSpacing = (-0.5).sp
            )
        }
        if (isOnline) {
            val dotSize = (size * 0.28).coerceIn(8.0, 14.0).dp
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981))
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

@Composable
internal fun CallButtons(conversationId: String, peer: String) {
    val context = LocalContext.current
    var pendingMode by remember { mutableStateOf("audio") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) CallController.start(context, conversationId, peer, pendingMode)
    }
    fun place(mode: String) {
        pendingMode = mode
        val needs = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (mode == "video") add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (needs.isEmpty()) CallController.start(context, conversationId, peer, mode)
        else launcher.launch(needs.toTypedArray())
    }
    IconButton(onClick = { place("audio") }) { Icon(Icons.Default.Call, contentDescription = "Voice call", tint = MaterialTheme.colorScheme.onSurface) }
    IconButton(onClick = { place("video") }) { Icon(Icons.Default.Videocam, contentDescription = "Video call", tint = MaterialTheme.colorScheme.onSurface) }
}

private enum class BubblePhase { Hold, Move, Drop, Cancel }

private data class BubbleLift(val id: String, val root: Offset)

@Composable
private fun ConversationList(
    items: List<Conversation>,
    model: ChatViewModel,
    query: String = "",
    selectedId: String = "",
    modifier: Modifier = Modifier.fillMaxSize(),
    onBubbleDrag: (String, Offset, BubblePhase) -> Unit = { _, _, _ -> },
    secure: List<SecureSummary> = emptyList(),
    onSecure: (String) -> Unit = {},
    onEnhanced: (String) -> Unit = {},
) {
    val q = query.trim()
    val shown = filterConversations(items, q)
    val secureShown = if (q.isEmpty()) {
        secure
    } else {
        secure.filter { it.peer.contains(q, true) || it.preview.contains(q, true) }
    }
    Column(modifier) {
        if (shown.isEmpty() && secureShown.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (q.isEmpty()) "No conversations yet" else "No matches",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            return
        }
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(secureShown, key = { "secure:${it.roomId}" }) { room ->
                Surface(
                    onClick = { onSecure(room.roomId) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                        Text(
                            room.peer.ifBlank { "Enhanced Secure Chat" },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            room.preview,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(shown, key = { it.id }) { conversation ->
                val unread = conversation.unread > 0
                val isOnline = conversation.online
                val haptic = LocalAirdHaptics.current
                var rowOrigin by remember(conversation.id) { mutableStateOf(Offset.Zero) }
                val drag by rememberUpdatedState(onBubbleDrag)
                val origin by rememberUpdatedState(rowOrigin)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                Surface(
                    onClick = { model.open(conversation.id) },
                    shape = RoundedCornerShape(16.dp),
                    color = when {
                        conversation.id == selectedId && selectedId.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
                        unread -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        else -> Color.Transparent
                    },
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { rowOrigin = it.positionInRoot() }
                        .pointerInput(conversation.id) {
                            val slop = viewConfiguration.touchSlop
                            val timeout = viewConfiguration.longPressTimeoutMillis
                            val liftDistance = 28.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val pointerId = down.id
                                var local = down.position
                                var mode = "wait"
                                try {
                                    withTimeout(timeout) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                            if (change == null || change.isConsumed) {
                                                mode = "scroll"
                                                return@withTimeout
                                            }
                                            if (!change.pressed) {
                                                mode = "tap"
                                                return@withTimeout
                                            }
                                            val delta = change.positionChange()
                                            local += delta
                                            if (abs(local.x - down.position.x) > slop || abs(local.y - down.position.y) > slop) {
                                                mode = "scroll"
                                                return@withTimeout
                                            }
                                        }
                                    }
                                } catch (_: PointerEventTimeoutCancellationException) {
                                    mode = "hold"
                                }
                                if (mode != "hold") return@awaitEachGesture
                                haptic.longPress()
                                val held = origin + local
                                drag(conversation.id, held, BubblePhase.Hold)
                                var moved = false
                                var root = held
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) break
                                    val delta = change.positionChange()
                                    change.consume()
                                    local += delta
                                    root = origin + local
                                    if (!moved && (root - held).getDistance() > liftDistance) moved = true
                                    if (moved) drag(conversation.id, root, BubblePhase.Move)
                                }
                                drag(conversation.id, root, if (moved) BubblePhase.Drop else BubblePhase.Cancel)
                            }
                        },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(conversation.name(), 48, isOnline = isOnline)
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = conversation.name(),
                                    fontSize = 16.sp,
                                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = conversation.whenLabel(),
                                    fontSize = 12.sp,
                                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val requestLabel = when (conversation.request) {
                                        "incoming" -> "Request"
                                        "outgoing" -> "Pending"
                                        else -> ""
                                    }
                                    if (requestLabel.isNotEmpty()) {
                                        val incoming = conversation.request == "incoming"
                                        Text(
                                            requestLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (incoming) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (incoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer)
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                    Text(
                                        text = conversation.preview.ifEmpty { "Encrypted message" },
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (unread) {
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = conversation.unread.coerceAtMost(99).toString(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (conversation.kind == "dm" && conversation.peer.isNotBlank()) {
                    var more by remember(conversation.id) { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { more = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Conversation actions")
                        }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            DropdownMenuItem(
                                text = { Text("Enhanced Secure Chat") },
                                onClick = {
                                    more = false
                                    onEnhanced(conversation.peer)
                                },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

private data class ChatScrollPosition(val index: Int, val offset: Int)

private object ChatScrollStore {
    private val positions = mutableMapOf<String, ChatScrollPosition>()

    fun get(conversationId: String): ChatScrollPosition? = positions[conversationId]

    fun save(conversationId: String, index: Int, offset: Int) {
        if (conversationId.isNotEmpty() && index >= 0) {
            positions[conversationId] = ChatScrollPosition(index, offset)
        }
    }
}

@Composable
fun ChatBubbleHost(
    conversationId: String,
    onOpenFullApp: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val model: ChatViewModel = viewModel()
    var signedIn by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(conversationId) {
        com.aird.app.Startup.restore(context, fresh = false)
        val ok = Session.probe(context)
        signedIn = ok
        if (!ok || conversationId.isEmpty()) return@LaunchedEffect
        try {
            AirdConnectionService.start(context)
            ChatRepository.prepare(context)
            model.open(conversationId)
        } catch (err: CancellationException) {
            throw err
        } catch (_: Exception) {
        }
    }
    when (signedIn) {
        null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        false -> Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Text("Open Aird to sign in", color = MaterialTheme.colorScheme.onBackground)
        }
        true -> {
            val conversations by model.conversations.collectAsState()
            val conversation = conversations.firstOrNull { it.id == conversationId }
                ?: Conversation(conversationId, "", "", "", 0, "")
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Thread(model, conversation)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Thread(model: ChatViewModel, conversation: Conversation?, searchQuery: String = "") {
    val context = LocalContext.current
    val messages by model.messages.collectAsState()
    val receipts by model.receipts.collectAsState()
    val pins by model.pins.collectAsState()
    val uploading by model.uploading.collectAsState()
    val me by Session.username.collectAsState()

    val conversationId = conversation?.id.orEmpty()
    val savedScroll = remember(conversationId) { ChatScrollStore.get(conversationId) }
    val startIndex = if (savedScroll != null && savedScroll.index < messages.size) {
        savedScroll.index
    } else {
        messages.lastIndex.coerceAtLeast(0)
    }
    val startOffset = if (savedScroll != null && savedScroll.index < messages.size) savedScroll.offset else 0
    val listState = key(conversationId) {
        rememberLazyListState(
            initialFirstVisibleItemIndex = startIndex,
            initialFirstVisibleItemScrollOffset = startOffset,
        )
    }
    var draft by remember(conversationId) { mutableStateOf(DraftStore.get(conversationId)) }
    LaunchedEffect(draft, conversationId) {
        DraftStore.set(conversationId, draft)
    }
    var selectedIds by remember(conversationId) { mutableStateOf(setOf<String>()) }
    val filteredMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter {
            it.body.contains(searchQuery, ignoreCase = true) ||
                it.sender.contains(searchQuery, ignoreCase = true) ||
                it.cardTitle.contains(searchQuery, ignoreCase = true)
        }
    }
    var panel by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf<ChatMessage?>(null) }
    var highlightId by remember { mutableStateOf("") }
    var selecting by remember(conversationId) { mutableStateOf(false) }
    var selectNotice by remember(conversationId) { mutableStateOf("") }
    var confirmBulkDelete by remember(conversationId) { mutableStateOf(false) }
    var forward by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    val conversations by model.conversations.collectAsState()
    var picking by remember { mutableStateOf(false) }
    var saveTarget by remember { mutableStateOf<Pair<ChatMessage, List<ChatAttachment>>?>(null) }
    var pinCursor by remember(conversation?.id) { mutableStateOf(0) }
    var reactBurst by remember { mutableStateOf("") }
    var dropHighlight by remember { mutableStateOf(false) }
    fun sendUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val caption = draft.trim()
        draft = ""
        panel = ""
        model.attach(uris.take(10), caption, reply?.id)
        reply = null
    }
    val onDropUris = rememberUpdatedState<(List<Uri>) -> Unit> { sendUris(it) }
    val dropTarget = remember {
        object : DragAndDropTarget {
            override fun onStarted(event: DragAndDropEvent) {
                dropHighlight = true
            }
            override fun onEnded(event: DragAndDropEvent) {
                dropHighlight = false
            }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dropHighlight = false
                val androidEvent = event.toAndroidDragEvent()
                val clip = androidEvent.clipData ?: return false
                val uris = buildList {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i)?.uri?.let { add(it) }
                    }
                }
                if (uris.isEmpty()) return false
                onDropUris.value(uris)
                return true
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        sendUris(uris)
    }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraVideo by remember { mutableStateOf(false) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) sendUris(listOf(uri))
    }
    val takeVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) sendUris(listOf(uri))
    }
    fun launchCapture(video: Boolean) {
        AppLock.pauseLocking(45_000L)
        val uri = newCaptureUri(context, if (video) "mp4" else "jpg")
        cameraUri = uri
        if (video) takeVideo.launch(uri) else takePhoto.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCapture(cameraVideo)
    }
    fun ensureCamera(video: Boolean) {
        cameraVideo = video
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCapture(video) else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        sendUris(uris)
    }
    fun launchPhotos() {
        AppLock.pauseLocking(45_000L)
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        } else {
            picker.launch(arrayOf("image/*", "video/*"))
        }
    }
    val haptic = LocalAirdHaptics.current
    val coroutineScope = rememberCoroutineScope()
    val loadingMore by model.loadingMore.collectAsState()
    val hasMore by model.hasMore.collectAsState()
    var followBottom by remember(conversationId) { mutableStateOf(true) }
    var placed by remember(conversationId) { mutableStateOf(false) }
    var searched by remember(conversationId) { mutableStateOf(false) }
    var listHeight by remember(conversationId) { mutableIntStateOf(0) }
    var finger by remember(conversationId) { mutableStateOf(false) }
    var touched by remember(conversationId) { mutableStateOf(false) }
    val scrolling = remember(conversationId) { mutableIntStateOf(0) }
    val searching = searchQuery.isNotBlank()

    val entering = enteringMessageIds(conversationId, messages)

    suspend fun revealEnd() {
        val count = listState.layoutInfo.totalItemsCount
        if (count == 0) return
        val last = count - 1
        scrolling.intValue += 1
        try {
            listState.scrollToItem(last)
            val item = listState.layoutInfo.visibleItemsInfo.lastOrNull { it.index == last }
            if (item != null) {
                val overflow = item.offset + item.size - listState.layoutInfo.viewportEndOffset
                if (overflow > 0) listState.scrollToItem(last, overflow)
            }
        } finally {
            scrolling.intValue -= 1
        }
    }

    fun atEnd(): Boolean {
        val info = listState.layoutInfo
        if (info.totalItemsCount == 0) return true
        val last = info.visibleItemsInfo.lastOrNull() ?: return false
        return last.index >= info.totalItemsCount - 1
    }

    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, searching) {
        if (searching || conversationId.isEmpty() || listState.layoutInfo.totalItemsCount == 0 || scrolling.intValue > 0) return@LaunchedEffect
        ChatScrollStore.save(
            conversationId,
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset,
        )
    }

    LaunchedEffect(conversationId, messages.isNotEmpty()) {
        if (placed || messages.isEmpty() || searching) return@LaunchedEffect
        placed = true
        val saved = ChatScrollStore.get(conversationId)
        val end = saved == null || saved.index >= messages.lastIndex
        followBottom = end
        if (end) revealEnd() else listState.scrollToItem(saved.index.coerceAtMost(messages.lastIndex), saved.offset)
    }

    LaunchedEffect(messages.lastOrNull()?.id, messages.size, followBottom, searching) {
        if (!placed || !followBottom || searching || messages.isEmpty()) return@LaunchedEffect
        revealEnd()
    }

    val refs by CollabRepository.refs.collectAsState()
    val shelfFor by CollabRepository.shelfFor.collectAsState()
    val openShelfCount = remember(refs, shelfFor, conversationId) {
        refs.count { (it.kind == "list" || it.kind == "poll") && it.active && shelfFor == conversationId }
    }
    LaunchedEffect(openShelfCount) {
        if (placed && !searching) {
            followBottom = true
            delay(60)
            revealEnd()
        }
    }

    LaunchedEffect(listState, conversationId) {
        var previous = listState.firstVisibleItemIndex
        snapshotFlow {
            Triple(listState.isScrollInProgress, listState.firstVisibleItemIndex, atEnd())
        }.collect { (moving, index, end) ->
            if (searchQuery.isNotBlank() || scrolling.intValue > 0) {
                previous = index
                return@collect
            }
            if (finger && index < previous) {
                followBottom = false
            }
            if (!moving && !finger && end) {
                followBottom = true
            }
            previous = index
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank()) {
            searched = true
            followBottom = false
            return@LaunchedEffect
        }
        if (!searched || !placed) return@LaunchedEffect
        searched = false
        val saved = ChatScrollStore.get(conversationId)
        if (saved != null && saved.index < messages.size) {
            followBottom = saved.index >= messages.lastIndex
            listState.scrollToItem(saved.index, saved.offset)
        }
    }

    LaunchedEffect(conversationId, hasMore, searching) {
        var guard = 0
        while (guard < 30 && !searching && hasMore) {
            snapshotFlow { listState.firstVisibleItemIndex }.first { index ->
                searchQuery.isNotBlank() || (index <= 2 && model.hasMore.value && !model.loadingMore.value && model.messages.value.isNotEmpty())
            }
            if (searchQuery.isNotBlank() || !model.hasMore.value) break
            val anchorIndex = listState.firstVisibleItemIndex
            val anchor = filteredMessages.getOrNull(anchorIndex)
                ?: model.messages.value.firstOrNull { it.msgType != "sync" && !it.pending }
            val anchorId = anchor?.id ?: break
            val offset = listState.firstVisibleItemScrollOffset
            val added = suspendCancellableCoroutine { cont ->
                model.loadMore { count -> if (cont.isActive) cont.resume(count) }
            }
            guard += 1
            if (added <= 0) break
            val newIndex = model.messages.value.indexOfFirst { it.id == anchorId }
            if (newIndex >= 0) {
                scrolling.intValue += 1
                try {
                    listState.scrollToItem(newIndex, offset)
                } finally {
                    scrolling.intValue -= 1
                }
            }
            if (listState.firstVisibleItemIndex > 2) break
        }
    }

    LaunchedEffect(conversationId) {
        CollabRepository.close()
        CollabRepository.loadShelf(context, conversationId)
    }

    LaunchedEffect(highlightId) {
        if (highlightId.isEmpty()) return@LaunchedEffect
        delay(1500)
        highlightId = ""
    }

    fun focusMessage(id: String) {
        coroutineScope.launch {
            var guard = 0
            while (model.messages.value.none { it.id == id } && model.hasMore.value && guard < 40) {
                guard += 1
                val added = suspendCancellableCoroutine { cont ->
                    model.loadMore { count -> if (cont.isActive) cont.resume(count) }
                }
                if (added == 0) break
            }
            val index = model.messages.value.indexOfFirst { it.id == id }
            if (index >= 0) {
                listState.animateScrollToItem(index)
                highlightId = id
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                if (dropHighlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.12f),
            )
            .then(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    Modifier.dragAndDropTarget(
                        shouldStartDragAndDrop = { event ->
                            event.mimeTypes().any { it.startsWith("image/") || it.startsWith("video/") || it.startsWith("application/") || it == "*/*" || it.startsWith("text/") }
                        },
                        target = dropTarget,
                    )
                } else Modifier,
            )
            .navigationBarsPadding()
            .imePadding(),
    ) {
    Column(Modifier.fillMaxSize()) {
        if (pins.isNotEmpty()) {
            val index = pinCursor.mod(pins.size)
            val pin = pins[index]
            val label = pinLabel(pin, messages)
            val text = if (pins.size > 1) "$label · ${pins.size}" else label
            Text(
                text,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable {
                        focusMessage(pin.messageId)
                        pinCursor = index + 1
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selectedIds.isNotEmpty() || selecting) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        selectedIds = emptySet()
                        selecting = false
                        selectNotice = ""
                    }) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
                    Text(
                        "${selectedIds.size}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        val ready = filteredMessages.filter {
                            !it.pending && !it.failed && !it.id.startsWith("local-")
                        }.map { it.id }.toSet()
                        selectedIds = ready
                        selecting = ready.isNotEmpty()
                    }) { Icon(Icons.Default.SelectAll, contentDescription = "Select all") }
                    IconButton(onClick = {
                        val ready = messages.filter {
                            it.id in selectedIds && !it.pending && !it.failed && !it.id.startsWith("local-")
                        }
                        if (ready.isEmpty()) selectNotice = "Wait until the message is sent" else {
                            selectNotice = ""
                            forward = ready
                        }
                    }) { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = "Forward") }
                    IconButton(onClick = {
                        val mine = messages.filter { it.id in selectedIds && (it.mine || it.id.startsWith("local-")) }
                        if (mine.isEmpty()) selectNotice = "Only messages you sent can be deleted" else {
                            selectNotice = ""
                            confirmBulkDelete = true
                        }
                    }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
                }
                if (selectNotice.isNotEmpty()) {
                    Text(
                        selectNotice,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    )
                }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { size ->
                    val next = size.height
                    val previous = listHeight
                    listHeight = next
                    if (next == previous || !followBottom || searching || finger) return@onSizeChanged
                    coroutineScope.launch {
                        revealEnd()
                    }
                },
        ) {
            LazyColumn(
                Modifier.fillMaxSize().pointerInput(conversationId) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        finger = true
                        touched = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.none { it.pressed }) break
                            }
                        } finally {
                            finger = false
                        }
                    }
                },
                state = listState,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (searchQuery.isNotBlank() && filteredMessages.isEmpty()) {
                    item(key = "empty_search_result") {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "No messages match \"$searchQuery\"",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
                itemsIndexed(filteredMessages, key = { _, it -> it.id }) { index, message ->
                    val header = formatDateHeader(message.createdAt)
                    val showDateHeader = header.isNotEmpty() && (index == 0 ||
                        formatDateHeader(filteredMessages[index - 1].createdAt) != header)
                    if (showDateHeader) {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                formatDateHeader(message.createdAt),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    val quoteMsg = messages.firstOrNull { it.id == message.replyTargetId() }
                    val quoteText = quoteMsg?.body.orEmpty()
                    MessageRow(
                        message = message,
                        quoteMessage = quoteMsg,
                        quoteText = quoteText,
                        seen = seenLabel(message, messages, receipts, me, conversation?.kind ?: "dm"),
                        receipts = receipts,
                        me = me,
                        highlighted = message.id == highlightId,
                        onQuoteClick = { focusMessage(it) },
                        onReply = { reply = message },
                        onForward = { forward = listOf(message) },
                        onEdit = { model.edit(message, it) },
                        onDelete = { model.delete(message) },
                        onReact = {
                            haptic.react()
                            SoundFx.playReact(context)
                            reactBurst = it
                            model.react(message, it)
                        },
                        onPin = { model.pin(message) },
                        onSave = { files -> saveTarget = message to files },
                        onRetry = { model.retry(message) },
                        pinned = pins.any { it.messageId == message.id },
                        enter = searchQuery.isBlank() && message.msgType != "sync" && message.id in entering,
                        selected = message.id in selectedIds,
                        onSelect = if (selecting || selectedIds.isNotEmpty()) {
                            {
                                val next = if (message.id in selectedIds) selectedIds - message.id else selectedIds + message.id
                                selectedIds = next
                                selecting = next.isNotEmpty()
                            }
                        } else null,
                        onStartSelect = {
                            selecting = true
                            selectNotice = ""
                            selectedIds = selectedIds + message.id
                        },
                    )
                }
            }
            if (loadingMore && searchQuery.isBlank()) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val showEnd = !followBottom && searchQuery.isBlank() && messages.isNotEmpty()
            val endAlpha by animateFloatAsState(if (showEnd) 1f else 0f, tween(160), label = "end")
            if (endAlpha > 0.01f) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .graphicsLayer { alpha = endAlpha }
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(enabled = showEnd) {
                            followBottom = true
                            coroutineScope.launch { revealEnd() }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = "Scroll to bottom",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        when (conversation?.request) {
            "incoming" -> Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    "This chat stays locked until you accept.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { model.respond("decline") }) { Text("Decline") }
                    TextButton(onClick = { model.respond("accept") }) { Text("Accept") }
                }
            }
            "outgoing" -> Text(
                "Waiting for acceptance",
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            else -> {
                val typingStatus by model.typing.collectAsState()
                val isTyping = typingStatus.isNotEmpty() && typingStatus != me
                Column(Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = isTyping,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150)),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Text(
                            text = "$typingStatus is typing…",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Composer(
                    draft = draft,
                onDraft = {
                    draft = it
                    model.typing()
                },
                panel = panel,
                onPanel = { panel = if (panel == it) "" else it },
                reply = reply?.let { "Reply to ${it.sender}: ${it.previewLabel()}" }.orEmpty(),
                onClearReply = { reply = null },
                uploading = uploading,
                onPhotos = {
                    panel = ""
                    launchPhotos()
                },
                onTakePhoto = {
                    panel = ""
                    ensureCamera(false)
                },
                onRecordVideo = {
                    panel = ""
                    ensureCamera(true)
                },
                onPickDevice = {
                    panel = ""
                    picker.launch(arrayOf("*/*"))
                },
                onPickAird = {
                    panel = ""
                    picking = true
                },
                onSend = {
                    val text = draft.trim()
                    if (text.isEmpty()) return@Composer
                    haptic.send()
                    SoundFx.playSend(context)
                    val replyId = reply?.id
                    draft = ""
                    DraftStore.set(conversationId, "")
                    panel = ""
                    reply = null
                    model.send(text, replyId) { ok ->
                        if (!ok && draft.isEmpty()) {
                            draft = text
                            DraftStore.set(conversationId, text)
                        }
                    }
                },
                onContent = { uri: Uri, _, voice ->
                    val caption = draft.trim()
                    val replyId = reply?.id
                    draft = ""
                    reply = null
                    panel = ""
                    model.attach(listOf(uri), caption, replyId, if (voice) "voice" else null)
                },
                onPickGif = { url, title ->
                    model.sendGifUrl(url, title)
                },
            )
                }
            }
        }
    }
    if (forward.isNotEmpty()) {
        ForwardSheet(
            conversations = conversations.filter { it.request.isEmpty() },
            onDismiss = { forward = emptyList() },
            onSend = { ids ->
                val batch = forward
                forward = emptyList()
                selectedIds = emptySet()
                selecting = false
                model.forwardAll(batch, ids)
            },
        )
    }
    if (confirmBulkDelete) {
        val mine = messages.filter { it.id in selectedIds && (it.mine || it.id.startsWith("local-")) }
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text(if (mine.size == 1) "Delete message" else "Delete ${mine.size} messages") },
            text = {
                Text(
                    if (mine.size == selectedIds.size) "Delete the selected messages?"
                    else "Only messages you sent will be deleted.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmBulkDelete = false
                    mine.forEach { model.delete(it) }
                    selectedIds = emptySet()
                    selecting = false
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") }
            },
        )
    }
    CollabFocusSheet()
    if (picking) {
        AirdPathSheet(
            mode = AirdPickMode.Attach,
            onDismiss = { picking = false },
            onConfirm = { paths ->
                val caption = draft.trim()
                draft = ""
                model.attachPaths(paths, caption, reply?.id)
                reply = null
                picking = false
            },
        )
    }
    saveTarget?.let { (message, files) ->
        AirdPathSheet(
            mode = AirdPickMode.Save,
            onDismiss = { saveTarget = null },
            onConfirm = { paths ->
                model.saveCopies(message, files, paths.firstOrNull().orEmpty())
                saveTarget = null
            },
        )
    }
    if (reactBurst.isNotEmpty()) {
        com.aird.designsystem.effects.ReactionBurst(
            emoji = reactBurst,
            active = true,
            onFinished = { reactBurst = "" },
        )
    }
    }
}

private fun pinLabel(pin: ChatPin, messages: List<ChatMessage>): String {
    val loaded = messages.firstOrNull { it.id == pin.messageId }
    val body = loaded?.body?.trim().orEmpty()
    if (body.isNotEmpty() && !body.equals("Encrypted message", true)) return body
    val preview = pin.preview.trim()
    if (preview.isNotEmpty()) return preview
    return loaded?.previewLabel() ?: "Pinned message"
}

@Composable
internal fun AddMemberDialog(model: ChatViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val people by model.people.collectAsState()
    LaunchedEffect(query) {
        delay(200)
        model.lookup(query)
    }
    val name = chosen.trim().ifBlank { query.trim() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add member") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        chosen = ""
                        errorMsg = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Username") },
                    singleLine = true,
                )
                if (errorMsg.isNotEmpty()) {
                    Text(
                        errorMsg,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp),
                ) {
                    people.forEach { username ->
                        Text(
                            username,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosen = username
                                    query = username
                                    errorMsg = ""
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotEmpty() && !loading) {
                        loading = true
                        errorMsg = ""
                        model.addMember(name) { ok ->
                            loading = false
                            if (ok) onDismiss()
                            else errorMsg = "Could not add user $name"
                        }
                    }
                },
                enabled = name.isNotEmpty() && !loading,
            ) { Text(if (loading) "Adding…" else "Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupInfoSheet(
    conversation: Conversation,
    model: ChatViewModel,
    onDismiss: () -> Unit,
    onAddMember: () -> Unit,
    onLeave: () -> Unit,
) {
    val presence by model.presence.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(conversation.name(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "${conversation.members.size} members",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 12.dp),
            )
            TextButton(
                onClick = {
                    onDismiss()
                    onAddMember()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Add member")
            }
            TextButton(
                onClick = onLeave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Leave group", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(8.dp))
            Text("Members", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            LazyColumn(Modifier.fillMaxWidth().height(260.dp).padding(top = 8.dp)) {
                items(conversation.members, key = { it.username }) { member ->
                    val isOnline = presence[member.username] ?: presence[member.username.lowercase()] ?: member.online
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(member.username, 36)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(member.username, fontWeight = FontWeight.Medium)
                            Text(
                                if (isOnline) "Online" else "Offline",
                                fontSize = 12.sp,
                                color = if (isOnline) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatSheet(model: ChatViewModel, onDismiss: () -> Unit) {
    var mode by remember { mutableStateOf("dm") }
    var query by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(listOf<String>()) }
    val people by model.people.collectAsState()
    LaunchedEffect(query) {
        delay(200)
        model.lookup(query)
    }
    val reduced = LocalAirdReducedMotion.current
    val panelEnter = if (reduced) EnterTransition.None else fadeIn(tween(220)) + expandVertically(tween(240))
    val panelExit = if (reduced) ExitTransition.None else fadeOut(tween(180)) + shrinkVertically(tween(200))
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                TextButton(onClick = { mode = "dm" }) {
                    Text(if (mode == "dm") "• Direct Message" else "Direct Message", fontWeight = if (mode == "dm") FontWeight.Bold else FontWeight.Normal)
                }
                Spacer(Modifier.size(12.dp))
                TextButton(onClick = { mode = "group" }) {
                    Text(if (mode == "group") "• Group Chat" else "Group Chat", fontWeight = if (mode == "group") FontWeight.Bold else FontWeight.Normal)
                }
            }
            AnimatedVisibility(visible = mode == "group", enter = panelEnter, exit = panelExit) {
                Column {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        placeholder = { Text("Group name") },
                        singleLine = true,
                    )
                    AnimatedVisibility(visible = picked.isNotEmpty(), enter = panelEnter, exit = panelExit) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Members:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            picked.forEach { member ->
                                Box(
                                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable { picked = picked - member }.padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("$member ✕", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (mode == "dm") "Search username" else "Add member username") },
                    singleLine = true,
                )
                if (query.isNotBlank()) {
                    TextButton(
                        onClick = {
                            val user = query.trim()
                            if (mode == "dm") {
                                model.createDm(user)
                            } else {
                                if (user !in picked) picked = picked + user
                                query = ""
                            }
                        },
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Text(if (mode == "dm") "Start" else "Add")
                    }
                }
            }
            LazyColumn(Modifier.fillMaxWidth().height(200.dp).padding(top = 8.dp)) {
                items(people, key = { it }) { username ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (mode == "dm") {
                                model.createDm(username)
                            } else if (username !in picked) {
                                picked = picked + username
                                query = ""
                            }
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(username, 32)
                        Text(username, modifier = Modifier.padding(start = 12.dp), fontWeight = FontWeight.Medium)
                    }
                }
            }
            AnimatedVisibility(visible = mode == "group", enter = panelEnter, exit = panelExit) {
                TextButton(
                    onClick = { model.createGroup(title, picked) },
                    enabled = mode == "group" && title.isNotBlank() && picked.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Create Group Chat", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForwardSheet(conversations: List<Conversation>, onDismiss: () -> Unit, onSend: (List<String>) -> Unit) {
    var picked by remember { mutableStateOf(setOf<String>()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Forward", fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                items(conversations, key = { it.id }) { conversation ->
                    val on = conversation.id in picked
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            picked = if (on) picked - conversation.id else picked + conversation.id
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = on,
                            onCheckedChange = {
                                picked = if (on) picked - conversation.id else picked + conversation.id
                            },
                        )
                        Text(conversation.name(), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            TextButton(onClick = { onSend(picked.toList()) }, enabled = picked.isNotEmpty()) { Text("Send") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareToAirdSheet(
    shared: SharedContent,
    model: ChatViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val conversations by model.conversations.collectAsState()
    var query by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()

    val filtered = remember(query, conversations) {
        if (query.isBlank()) conversations
        else conversations.filter { it.name().contains(query, ignoreCase = true) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                "Share to Aird Chat",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (shared.uris.isNotEmpty()) {
                Text(
                    "📎 ${shared.uris.size} file(s) selected",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            if (shared.text.isNotEmpty()) {
                Text(
                    "\"${shared.text.take(80)}\"",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                placeholder = { Text("Search chat or contact") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp)
            )

            LazyColumn(Modifier.fillMaxWidth().height(240.dp).padding(top = 8.dp)) {
                items(filtered, key = { it.id }) { conv ->
                    val isSelected = conv.id in selectedIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (isSelected) selectedIds - conv.id else selectedIds + conv.id
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(conv.name(), 40)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(conv.name(), fontWeight = FontWeight.SemiBold)
                        }
                        if (isSelected) {
                            Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val targets = selectedIds.toList()
                    onDismiss()
                    scope.launch {
                        targets.forEach { targetId ->
                            if (shared.uris.isNotEmpty()) {
                                model.attachTo(targetId, shared.uris, shared.text)
                            } else if (shared.text.isNotEmpty()) {
                                model.sendTo(targetId, shared.text)
                            }
                        }
                        // Open only the first conversation so we don't flash
                        // through every target and lose send state.
                        targets.firstOrNull()?.let { model.open(it) }
                    }
                },
                enabled = selectedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            ) {
                Text("Send to ${selectedIds.size} chat(s)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private class EnterGate {
    var primed = false
    var conversationId = ""
    val issued = HashSet<String>()
    var previous = emptyList<ChatMessage>()
}

@Composable
private fun enteringMessageIds(conversationId: String, messages: List<ChatMessage>): Set<String> {
    val gate = remember { EnterGate() }
    val reduced = LocalAirdReducedMotion.current
    val visible = if (conversationId.isEmpty()) messages else messages.filter { it.conversationId == conversationId }
    val switched = gate.primed && conversationId.isNotEmpty() && conversationId != gate.conversationId
    val entering = if (reduced || !gate.primed || switched) {
        emptySet()
    } else {
        val prevIds = gate.previous.map { it.id }.toSet()
        val currentIds = visible.map { it.id }.toSet()
        val removedPending = gate.previous.filter { it.pending && it.id !in currentIds }
        val fresh = visible.filter { msg ->
            msg.id !in prevIds && msg.id !in gate.issued &&
                removedPending.none { old -> old.mine == msg.mine && old.body == msg.body && old.sender == msg.sender }
        }
        val historyFill = gate.previous.isEmpty() && fresh.none { it.pending }
        val tail = fresh.all { msg ->
            val last = gate.previous.lastOrNull { it.msgType != "sync" } ?: return@all true
            msg.createdAt >= last.createdAt
        }
        if (fresh.isEmpty() || fresh.size > 3 || historyFill || !tail || fresh.any { it.msgType == "sync" }) emptySet() else fresh.map { it.id }.toSet()
    }
    SideEffect {
        if (switched) {
            gate.issued.clear()
            gate.issued.addAll(visible.map { it.id })
            gate.previous = visible
            gate.conversationId = conversationId
            gate.primed = true
        } else {
            gate.issued.addAll(visible.map { it.id })
            gate.previous = visible
            if (conversationId.isNotEmpty()) gate.conversationId = conversationId
            gate.primed = true
        }
    }
    return entering
}
