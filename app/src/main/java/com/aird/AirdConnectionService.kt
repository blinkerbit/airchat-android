package com.aird

import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.aird.AppForeground
import com.aird.call.CallController
import com.aird.call.CallPhase
import com.aird.call.CallSnapshot
import com.aird.chat.data.ChatRepository
import com.aird.session.AirdSocket

class AirdConnectionService : Service() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        AppForeground.install()
        createChannels()
        startAs(listening(), remoteOnly = true)
        if (CallController.snapshot.value.phase == CallPhase.Idle) presentIdle()
        if (!hooked) {
            hooked = true
            val app = applicationContext
            AirdSocket.addListener { raw ->
                ChatRepository.onEvent(app, raw)
                if (raw.contains("\"call_")) CallController.onEvent(app, raw)
            }
            // Every (re)connect: catch up on anything sent while the link was down.
            AirdSocket.addOpenListener {
                ChatRepository.resyncAsync(app)
                com.aird.chat.data.CollabRepository.resyncOpen(app)
                CallController.recover(app)
            }
            AirdSocket.addStateListener { instance?.refreshIdleNotification() }
        }
        AirdSocket.start(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.getStringExtra(EXTRA_MODE)) {
            "video", "audio" -> {
                if (CallController.snapshot.value.phase == CallPhase.Idle) {
                    presentIdle()
                    return START_STICKY
                }
                val video = intent.getStringExtra(EXTRA_MODE) == "video"
                val camera = intent.getBooleanExtra(EXTRA_CAMERA, video)
                val peer = intent.getStringExtra(EXTRA_PEER).orEmpty().ifEmpty { "Aird Chat" }
                // Without the microphone or camera permission the typed start throws. Degrade instead of crashing.
                val full = tryStart(ongoingCall(peer, video), remoteOnly = false, video = camera)
                if (!full && !tryStart(ongoingCall(peer, video), remoteOnly = false, video = false)) {
                    tryStart(plainOngoing(peer, "In call"), remoteOnly = true, includeCall = false)
                }
            }
            "ringing" -> {
                val conv = intent.getStringExtra(EXTRA_CONVERSATION).orEmpty()
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val peer = intent.getStringExtra(EXTRA_PEER).orEmpty()
                val mode = intent.getStringExtra(EXTRA_MODE_KIND).orEmpty().ifEmpty { "audio" }
                if (conv.isNotEmpty()) {
                    CallController.restoreIncoming(this, conv, callId, mode, peer)
                }
                presentIncoming(intent.getBooleanExtra(EXTRA_ALERT, true))
            }
            "joining" -> if (CallController.snapshot.value.phase == CallPhase.Idle) presentIdle() else presentJoining()
            "idle" -> presentIdle()
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val restart = PendingIntent.getService(
            this,
            1,
            Intent(this, AirdConnectionService::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarm = getSystemService(AlarmManager::class.java)
        alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 1500, restart)
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (instance === this) instance = null
        AirdSocket.stop()
        super.onDestroy()
    }

    private fun startAs(
        notification: Notification,
        remoteOnly: Boolean,
        video: Boolean = false,
        includeCall: Boolean = !remoteOnly,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            if (includeCall) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            if (!remoteOnly) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                if (video) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun tryStart(
        notification: Notification,
        remoteOnly: Boolean,
        video: Boolean = false,
        includeCall: Boolean = !remoteOnly,
    ): Boolean {
        return try {
            startAs(notification, remoteOnly, video, includeCall)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun presentIncoming(alert: Boolean) {
        val call = CallController.snapshot.value
        if (call.phase != CallPhase.Incoming) return
        val manager = getSystemService(NotificationManager::class.java)
        // A new id. Updating the silent "Connected" foreground notification does not ring or heads-up.
        val loud = incomingNotification(
            call,
            callStyle = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            fullScreen = alert,
        )
        try {
            manager.notify(INCOMING_ALERT_ID, loud)
        } catch (_: RuntimeException) {
        }
        if (!tryStart(listening(), remoteOnly = true, includeCall = true)) {
            tryStart(listening(), remoteOnly = true, includeCall = false)
        }
    }

    private fun presentJoining() {
        val call = CallController.snapshot.value
        if (call.phase != CallPhase.Joining && call.phase != CallPhase.Outgoing) return
        val peer = call.peer.ifEmpty { "Aird Chat" }
        val styled = ongoingCall(peer, call.mode == "video", "Joining…")
        if (tryStart(styled, remoteOnly = true, includeCall = true)) return
        tryStart(plainOngoing(peer, "Joining…"), remoteOnly = true, includeCall = false)
    }

    private fun createChannels() {
        ensureChannels(this)
    }

    private fun openCall(): PendingIntent = activityPending(
        3,
        InternalLaunch.stamp(this, Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "expand_call")
        }),
    )

    private fun acceptCall(call: CallSnapshot): PendingIntent = activityPending(
        (call.conversationId + "accept").hashCode(),
        InternalLaunch.stamp(this, Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "accept_call")
            putExtra("conversation_id", call.conversationId)
            putExtra("call_id", call.callId)
            putExtra("call_mode", call.mode)
            putExtra("call_from", call.peer)
        }),
    )

    private fun activityPending(requestCode: Int, intent: Intent): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val options = ActivityOptions.makeBasic().apply {
                setPendingIntentCreatorBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
            }
            return PendingIntent.getActivity(this, requestCode, intent, flags, options.toBundle())
        }
        return PendingIntent.getActivity(this, requestCode, intent, flags)
    }

    private fun openApp(): PendingIntent = activityPending(
        0,
        Intent(this, MainActivity::class.java),
    )

    private fun refreshIdleNotification() {
        if (CallController.snapshot.value.phase != CallPhase.Idle) return
        presentIdle()
    }

    /** Drop the call-style lock-screen notification, including its running timer. */
    private fun presentIdle() {
        val manager = getSystemService(NotificationManager::class.java)
        try {
            manager.cancel(INCOMING_ALERT_ID)
        } catch (_: RuntimeException) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: RuntimeException) {
            }
        }
        tryStart(listening(), remoteOnly = true)
    }

    private fun listening(): Notification {
        val text = when {
            AirdSocket.isOpen() -> "Connected"
            AirdSocket.failed.value -> "Can't reach server"
            else -> "Reconnecting…"
        }
        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Aird Chat")
            .setContentText(text)
            .setContentIntent(openApp())
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setUsesChronometer(false)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun ongoingCall(peer: String, video: Boolean, status: String = ""): Notification {
        val hangup = hangupIntent()
        val kind = if (video) "Video call" else "Voice call"
        val person = Person.Builder().setName("$peer · $kind").setImportant(true).build()
        val builder = NotificationCompat.Builder(this, CALL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(kind)
            .setContentText(if (video) "$peer · Video" else "$peer · Voice only")
            .setContentIntent(openCall())
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setUsesChronometer(status.isEmpty())
            .setWhen(System.currentTimeMillis())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hangup))
        } else {
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "End", hangup)
        }
        return builder.build()
    }

    private fun plainOngoing(peer: String, status: String): Notification {
        return NotificationCompat.Builder(this, CALL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(status)
            .setContentText(peer)
            .setContentIntent(openCall())
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End", hangupIntent())
            .build()
    }

    private fun incomingNotification(call: CallSnapshot, callStyle: Boolean, fullScreen: Boolean): Notification {
        val accept = acceptCall(call)
        val decline = callAction(
            IncomingCallReceiver.ACTION_DECLINE,
            (call.conversationId + "decline").hashCode(),
            call,
        )
        val openIntent = InternalLaunch.stamp(this, Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "incoming_call")
            putExtra("conversation_id", call.conversationId)
            putExtra("call_id", call.callId)
            putExtra("call_mode", call.mode)
            putExtra("call_from", call.peer)
        })
        val open = activityPending(("call-open:" + call.conversationId).hashCode(), openIntent)
        val video = call.mode == "video"
        val caller = call.peer.ifEmpty { "Incoming call" }
        val title = if (video) "Incoming video call" else "Incoming voice call"
        val detail = if (video) "Camera stays off until you turn it on" else "Voice call"
        val person = Person.Builder().setName(caller).setImportant(true).build()
        val builder = NotificationCompat.Builder(this, CALL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(caller)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addPerson(person)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        val manager = getSystemService(NotificationManager::class.java)
        val allowFullScreen = fullScreen && (Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent())
        if (allowFullScreen) builder.setFullScreenIntent(open, true)
        if (callStyle && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(
                NotificationCompat.CallStyle.forIncomingCall(person, decline, accept)
                    .setVerificationText(detail),
            )
        } else {
            builder.setVibrate(longArrayOf(0, 400, 200, 400))
            builder.addAction(android.R.drawable.ic_menu_call, "Accept", accept)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", decline)
        }
        return builder.build()
    }

    private fun callAction(action: String, requestCode: Int, call: CallSnapshot): PendingIntent {
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            Intent(this, IncomingCallReceiver::class.java).apply {
                this.action = action
                putExtra(IncomingCallReceiver.KEY_CONVERSATION, call.conversationId)
                putExtra(IncomingCallReceiver.KEY_CALL, call.callId)
                putExtra(IncomingCallReceiver.KEY_MODE, call.mode)
                putExtra(IncomingCallReceiver.KEY_FROM, call.peer)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun hangupIntent(): PendingIntent {
        return PendingIntent.getBroadcast(
            this,
            7,
            Intent(this, IncomingCallReceiver::class.java).apply { action = IncomingCallReceiver.ACTION_HANGUP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "aird_chat_messages_v3"
        const val CALL_CHANNEL_ID = "aird_chat_calls_v4"
        const val SERVICE_CHANNEL_ID = "aird_chat_connection"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_PEER = "peer"
        private const val EXTRA_CAMERA = "camera"
        private const val EXTRA_ALERT = "alert"
        private const val EXTRA_CONVERSATION = "conversation_id"
        private const val EXTRA_CALL_ID = "call_id"
        private const val EXTRA_MODE_KIND = "mode_kind"
        private const val NOTIFICATION_ID = 42
        private const val INCOMING_ALERT_ID = 43
        private var hooked = false

        @Volatile
        private var instance: AirdConnectionService? = null
        private val main = Handler(Looper.getMainLooper())

        fun stop(context: Context) {
            context.stopService(Intent(context, AirdConnectionService::class.java))
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return

            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Chat Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Chat message alerts"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 250, 250, 250)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setAllowBubbles(true)
                    },
                )
            }

            manager.deleteNotificationChannel("aird_chat_calls_v3")
            if (manager.getNotificationChannel(CALL_CHANNEL_ID) == null) {
                val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val callAudioAttr = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                manager.createNotificationChannel(
                    NotificationChannel(CALL_CHANNEL_ID, "Incoming Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Incoming voice and video calls"
                        setSound(ringtoneUri, callAudioAttr)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 400, 200, 400)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                )
            }

            if (manager.getNotificationChannel(SERVICE_CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(SERVICE_CHANNEL_ID, "Aird Chat Connection", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Keeps chat and call connection active"
                        setSound(null, null)
                    },
                )
            }
        }

        fun start(context: Context) {
            ensureChannels(context)
            launch(context, null)
        }

        fun showRinging(
            context: Context,
            conversationId: String = "",
            callId: String = "",
            peer: String = "",
            mode: String = "audio",
            alert: Boolean = true,
        ) {
            onMain {
                if (conversationId.isNotEmpty()) {
                    CallController.restoreIncoming(context, conversationId, callId, mode, peer)
                }
                val service = instance
                if (service != null) {
                    service.presentIncoming(alert)
                } else {
                    launch(
                        context,
                        "ringing",
                        peer = peer,
                        camera = mode == "video",
                        alert = alert,
                        conversationId = conversationId,
                        callId = callId,
                        modeKind = mode,
                    )
                }
            }
        }

        fun showJoining(context: Context) {
            onMain {
                val service = instance
                if (service != null) service.presentJoining() else launch(context, "joining")
            }
        }

        fun dismissIncoming(context: Context) {
            context.applicationContext.getSystemService(NotificationManager::class.java).cancel(INCOMING_ALERT_ID)
        }

        fun showInCall(context: Context, peer: String, video: Boolean, camera: Boolean = video) {
            onMain {
                if (CallController.snapshot.value.phase == CallPhase.Idle) return@onMain
                launch(context, if (video) "video" else "audio", peer, camera)
            }
        }

        fun showIdle(context: Context) {
            launch(context, "idle")
        }

        private fun launch(
            context: Context,
            mode: String?,
            peer: String = "",
            camera: Boolean = false,
            alert: Boolean = true,
            conversationId: String = "",
            callId: String = "",
            modeKind: String = "",
        ) {
            val intent = Intent(context, AirdConnectionService::class.java).apply {
                if (mode != null) putExtra(EXTRA_MODE, mode)
                if (peer.isNotEmpty()) putExtra(EXTRA_PEER, peer)
                if (conversationId.isNotEmpty()) putExtra(EXTRA_CONVERSATION, conversationId)
                if (callId.isNotEmpty()) putExtra(EXTRA_CALL_ID, callId)
                if (modeKind.isNotEmpty()) putExtra(EXTRA_MODE_KIND, modeKind)
                putExtra(EXTRA_CAMERA, camera)
                putExtra(EXTRA_ALERT, alert)
            }
            val app = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(intent)
            else app.startService(intent)
        }

        private fun onMain(block: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
        }
    }
}
