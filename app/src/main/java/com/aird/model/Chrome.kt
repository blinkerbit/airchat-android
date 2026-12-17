package com.aird.model

/** One step of in-app Authentik sign-in or passkey enrollment. */
sealed interface SignInStep {
    data object Identify : SignInStep
    data object Password : SignInStep
    data class Passkey(
        val requestJson: String,
        val create: Boolean = false,
        val allowCode: Boolean = false,
    ) : SignInStep
    data object Code : SignInStep
    data class Redirect(val code: String) : SignInStep
    data class Failed(val message: String) : SignInStep
}

enum class AccessKind { Notifications, FullScreen, Battery, Bubbles }

data class AccessItem(val kind: AccessKind, val granted: Boolean)

enum class PhotoGrant { None, Partial, All }

/** Reply and selection for the open thread. File selection uses the same shape with paths. */
data class ThreadChrome(
    val replyTo: String = "",
    val selected: Set<String> = emptySet(),
)

enum class CallChrome { Full, Float, SystemPip }

enum class AudioKind { Speaker, Earpiece, Bluetooth, Wired, Usb }

data class AudioRoute(
    val id: String,
    val kind: AudioKind,
    val name: String,
    val active: Boolean,
)

enum class PictureMode { Auto, Saver, Clear }

data class Picture(
    val mode: PictureMode = PictureMode.Auto,
    val rung: Int = 0,
    val noiseSuppression: Boolean = true,
)

data class Option(
    val id: String,
    val title: String,
    val detail: String = "",
    val selected: Boolean = false,
    val destructive: Boolean = false,
)
