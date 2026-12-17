package com.aird.call

import com.aird.model.Picture
import com.aird.model.PictureMode
import io.livekit.android.room.Room
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoCaptureParameter
import livekit.org.webrtc.RtpParameters
import livekit.org.webrtc.RtpSender

/**
 * Picture rungs from the website call ladder. Auto steps this list. Saver and Clear are fixed.
 */
internal object PictureControl {
    data class Rung(val height: Int, val fps: Int, val bitrate: Int)

    val rungs = listOf(
        Rung(720, 24, 1_100_000),
        Rung(540, 18, 600_000),
        Rung(360, 15, 320_000),
        Rung(270, 12, 180_000),
        Rung(180, 8, 90_000),
    )

    fun ceilingIndex(metered: Boolean): Int = if (metered) 1 else 0

    fun start(metered: Boolean): Picture = Picture(mode = PictureMode.Auto, rung = ceilingIndex(metered))

    data class Profile(val width: Int, val height: Int, val fps: Int, val bitrate: Int, val ceiling: Int)

    fun profile(picture: Picture, metered: Boolean): Profile {
        val ceiling = if (metered) 540 else 720
        return when (picture.mode) {
            PictureMode.Saver -> Profile(640, 360, 12, 280_000, ceiling)
            PictureMode.Clear -> Profile(960, 540, 20, 700_000, ceiling)
            PictureMode.Auto -> {
                val rung = rungs[picture.rung.coerceIn(0, rungs.lastIndex)]
                val height = minOf(rung.height, ceiling)
                Profile(height * 16 / 9, height, rung.fps, rung.bitrate, ceiling)
            }
        }
    }

    fun capture(picture: Picture, metered: Boolean): VideoCaptureParameter {
        val profile = profile(picture, metered)
        return VideoCaptureParameter(profile.width, profile.height, profile.fps)
    }

    fun write(room: Room, picture: Picture, metered: Boolean) {
        val publication = room.localParticipant.getTrackPublication(Track.Source.CAMERA) ?: return
        val track = publication.track as? LocalVideoTrack ?: return
        val profile = profile(picture, metered)
        val next = track.options.copy(captureParams = VideoCaptureParameter(profile.width, profile.height, profile.fps))
        if (track.options.captureParams.width != next.captureParams.width ||
            track.options.captureParams.height != next.captureParams.height ||
            track.options.captureParams.maxFps != next.captureParams.maxFps
        ) {
            try {
                track.restartTrack(next)
            } catch (_: Exception) {
            }
        }
        val sender = sender(track) ?: return
        val params = sender.parameters ?: return
        val encodings = params.encodings ?: return
        if (encodings.isEmpty()) return
        // Capture is already the rung size. The full simulcast layer is the one
        // scaled down the least; encodings[0] is the low layer when simulcast is on.
        val full = encodings.minBy { it.scaleResolutionDownBy ?: 1.0 }
        full.maxBitrateBps = profile.bitrate
        full.maxFramerate = profile.fps
        full.scaleResolutionDownBy = 1.0
        encodings.forEach { layer ->
            if (layer === full) return@forEach
            val down = (layer.scaleResolutionDownBy ?: 2.0).coerceAtLeast(1.0)
            val budget = (profile.bitrate / (down * down)).toInt().coerceAtLeast(20_000)
            val current = layer.maxBitrateBps
            if (current == null || current > budget) layer.maxBitrateBps = budget
            val fps = layer.maxFramerate
            if (fps == null || fps > profile.fps) layer.maxFramerate = profile.fps
        }
        params.degradationPreference = if (profile.height <= 360) {
            RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
        } else {
            RtpParameters.DegradationPreference.BALANCED
        }
        try {
            sender.parameters = params
        } catch (_: Exception) {
        }
    }

    /** LiveKit publishes this as an internal getter, so the JVM name is not getSender. */
    private fun sender(track: LocalVideoTrack): RtpSender? {
        val method = track.javaClass.methods.firstOrNull { candidate ->
            candidate.parameterCount == 0 && RtpSender::class.java.isAssignableFrom(candidate.returnType)
        } ?: return null
        return try {
            method.invoke(track) as? RtpSender
        } catch (_: Exception) {
            null
        }
    }
}
