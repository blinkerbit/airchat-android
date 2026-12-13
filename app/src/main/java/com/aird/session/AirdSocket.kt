package com.aird.session

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.webkit.CookieManager
import com.aird.ServerStore
import com.aird.security.HostPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

object AirdSocket {
    private const val MAX_ATTEMPTS = 3
    private const val RETRY_MS = 5_000L
    private const val SLOW_RETRY_MS = 30_000L

    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()
    private val openListeners = CopyOnWriteArrayList<() -> Unit>()
    private val stateListeners = CopyOnWriteArrayList<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: OkHttpClient by lazy {
        AirdHttp.client.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var socket: WebSocket? = null
    @Volatile private var open = false
    @Volatile private var connectStartTime = 0L
    private var generation = 0
    private var running = false
    private var attempts = 0
    private var lastAuthClose = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var lastNetwork: Network? = null
    private var appContext: Context? = null
    private val outboundQueue = ArrayDeque<String>()
    private val queueLock = Any()

    enum class SendOutcome { Delivered, Queued, Offline }

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed

    enum class Link { Online, Connecting, Offline }

    private val _link = MutableStateFlow(Link.Offline)
    val link: StateFlow<Link> = _link

    private fun publishLink() {
        _link.value = when {
            open -> Link.Online
            running && !_failed.value -> Link.Connecting
            else -> Link.Offline
        }
    }

    private val reconnect = Runnable {
        val app = appContext ?: return@Runnable
        connect(app)
    }

    fun addListener(listener: (String) -> Unit) {
        listeners.add(listener)
    }

    fun addOpenListener(listener: () -> Unit) {
        openListeners.add(listener)
    }

    fun addStateListener(listener: () -> Unit) {
        stateListeners.add(listener)
    }

    fun isOpen(): Boolean = open

    fun start(context: Context) {
        val app = context.applicationContext
        appContext = app
        running = true
        registerNetworkCallback(app)
        registerScreenReceiver(app)
        handler.post {
            if (open) return@post
            val now = SystemClock.uptimeMillis()
            if (socket != null && (now - connectStartTime < 15_000L)) return@post
            attempts = 0
            lastAuthClose = false
            setFailed(false)
            connect(app)
        }
    }

    /** Reconnect when the chat socket is not open. */
    fun ensureConnected() {
        val app = appContext ?: return
        if (!running) return
        handler.post {
            if (open) return@post
            val now = SystemClock.uptimeMillis()
            if (socket != null && (now - connectStartTime < 15_000L)) return@post
            attempts = 0
            lastAuthClose = false
            setFailed(false)
            handler.removeCallbacks(reconnect)
            socket?.cancel()
            socket = null
            connect(app)
        }
    }

    fun stop() {
        running = false
        generation += 1
        open = false
        connectStartTime = 0L
        attempts = 0
        lastAuthClose = false
        setFailed(false)
        handler.removeCallbacks(reconnect)
        appContext?.let {
            unregisterNetworkCallback(it)
            unregisterScreenReceiver(it)
        }
        socket?.cancel()
        socket = null
        synchronized(queueLock) { outboundQueue.clear() }
        publishLink()
    }

    fun send(payload: String): Boolean = open && socket?.send(payload) == true

    fun sendWhenReady(payload: String, starter: Context? = null): SendOutcome {
        if (open && socket?.send(payload) == true) return SendOutcome.Delivered
        starter?.let { start(it.applicationContext) }
        val app = appContext
        if (app == null || !running) return SendOutcome.Offline
        ensureConnected()
        synchronized(queueLock) {
            outboundQueue.addLast(payload)
        }
        return SendOutcome.Queued
    }

    private fun flushOutbound() {
        val ws = socket
        if (!open || ws == null) return
        while (true) {
            val next = synchronized(queueLock) {
                outboundQueue.removeFirstOrNull()
            } ?: break
            if (!ws.send(next)) {
                synchronized(queueLock) {
                    outboundQueue.addFirst(next)
                }
                break
            }
        }
    }

    private fun wsOrigin(server: String): String {
        val uri = Uri.parse(server.trim())
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host.orEmpty()
        if (scheme.isEmpty() || host.isEmpty()) return server.trim()
        val port = uri.port
        val omitPort = port <= 0 ||
            (scheme == "https" && port == 443) ||
            (scheme == "http" && port == 80)
        return if (!omitPort) "$scheme://$host:$port" else "$scheme://$host"
    }

    private fun connect(context: Context) {
        if (!running) return
        handler.removeCallbacks(reconnect)
        CookieFlush.soon()
        val server = ServerStore.get(context)
        if (!HostPolicy.isSafeRemoteUrl(server)) {
            setFailed(true)
            return
        }
        val available = if (screenAvailable(context)) "1" else "0"
        val ws = server.replace("https://", "wss://").replace("http://", "ws://") +
            "/ws/chat?available=$available"
        val requestBuilder = Request.Builder().url(ws).header("Origin", wsOrigin(server))
        AirdHttp.attachWebViewCookies(requestBuilder, context, server)
        val request = requestBuilder.build()
        generation += 1
        val mine = generation
        val old = socket
        open = false
        socket = null
        old?.cancel()
        connectStartTime = SystemClock.uptimeMillis()
        publishLink()
        Log.d("AirdSocket", "Connecting WebSocket to $ws (gen=$mine, attempt=$attempts)")
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (mine != generation) {
                    webSocket.cancel()
                    return
                }
                connectStartTime = 0L
                open = true
                attempts = 0
                lastAuthClose = false
                setFailed(false)
                Log.d("AirdSocket", "WebSocket connected (gen=$mine)")
                announceAvailable()
                flushOutbound()
                handler.post {
                    if (mine != generation) return@post
                    openListeners.forEach { listener ->
                        try {
                            listener()
                        } catch (e: Exception) {
                            Log.w("AirdSocket", "Error in openListener", e)
                        }
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (mine != generation) return
                handler.post {
                    if (mine != generation) return@post
                    listeners.forEach { listener ->
                        try {
                            listener(text)
                        } catch (e: Exception) {
                            Log.w("AirdSocket", "Error in message listener", e)
                        }
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("AirdSocket", "WebSocket closing: code=$code reason=$reason")
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("AirdSocket", "WebSocket closed: code=$code reason=$reason")
                connectStartTime = 0L
                lost(context, mine, authClose(code, reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("AirdSocket", "WebSocket failure: ${t.message} (response=${response?.code})", t)
                connectStartTime = 0L
                lost(context, mine, auth = false)
            }
        })
    }

    private fun lost(context: Context, mine: Int, auth: Boolean) {
        handler.post {
            if (mine != generation) return@post
            open = false
            socket = null
            publishLink()
            if (!running) return@post
            if (auth) lastAuthClose = true
            attempts += 1
            handler.removeCallbacks(reconnect)
            if (attempts >= MAX_ATTEMPTS) {
                setFailed(true)
                if (attempts == MAX_ATTEMPTS && lastAuthClose) {
                    scope.launch { Session.probe(context) }
                }
                handler.postDelayed(reconnect, SLOW_RETRY_MS)
                return@post
            }
            handler.postDelayed(reconnect, RETRY_MS)
        }
    }

    private fun authClose(code: Int, reason: String): Boolean {
        if (code != 1008) return false
        return reason.contains("Authentication", ignoreCase = true) ||
            reason.contains("Invalid user", ignoreCase = true)
    }

    private fun setFailed(value: Boolean) {
        _failed.value = value
        publishLink()
        notifyState()
    }

    private fun notifyState() {
        handler.post {
            stateListeners.forEach { listener ->
                try {
                    listener()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun screenAvailable(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val interactive = power?.isInteractive != false
        val locked = keyguard?.isKeyguardLocked == true
        return interactive && !locked
    }

    private fun announceAvailable() {
        val app = appContext ?: return
        val online = if (screenAvailable(app)) "true" else "false"
        socket?.send("""{"type":"chat_available","online":$online}""")
    }

    private fun registerScreenReceiver(context: Context) {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                announceAvailable()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        screenReceiver = receiver
    }

    private fun unregisterScreenReceiver(context: Context) {
        val receiver = screenReceiver ?: return
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
        screenReceiver = null
    }

    private fun registerNetworkCallback(context: Context) {
        if (networkCallback != null) return
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val changed = lastNetwork != null && lastNetwork != network
                lastNetwork = network
                if (!running) return
                handler.post {
                    if (changed || socket == null) {
                        attempts = 0
                        lastAuthClose = false
                        setFailed(false)
                        connect(context)
                    }
                }
            }

            override fun onLost(network: Network) {
                if (lastNetwork == network) lastNetwork = null
            }
        }
        networkCallback = callback
        try {
            manager.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
        }
    }

    private fun unregisterNetworkCallback(context: Context) {
        val callback = networkCallback ?: return
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        try {
            manager.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        }
        networkCallback = null
        lastNetwork = null
    }
}
