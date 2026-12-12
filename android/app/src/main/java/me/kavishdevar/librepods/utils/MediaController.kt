/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

@file:OptIn(ExperimentalEncodingApi::class)

package me.kavishdevar.librepods.utils

import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.RequiresApi
import me.kavishdevar.librepods.services.ServiceManager
import kotlin.io.encoding.ExperimentalEncodingApi

object MediaController {
    private var initialVolume: Int? = null
    private lateinit var audioManager: AudioManager
    var iPausedTheMedia = false
    var userPlayedTheMedia = false
    private lateinit var sharedPreferences: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var preferenceChangeListener: SharedPreferences.OnSharedPreferenceChangeListener

    var pausedWhileTakingOver = false
    var pausedForOtherDevice = false

    private var lastSelfActionAt: Long = 0L
    private const val SELF_ACTION_IGNORE_MS = 800L
    private const val PLAYBACK_DEBOUNCE_MS = 300L
    private var lastPlaybackCallbackAt: Long = 0L
    private var lastKnownIsMusicActive: Boolean? = null

    private const val PAUSED_FOR_OTHER_DEVICE_CLEAR_MS = 500L
    private val clearPausedForOtherDeviceRunnable = Runnable {
        pausedForOtherDevice = false
        Log.d("MediaController", "Cleared pausedForOtherDevice after timeout, resuming normal playback monitoring")
    }

    private var relativeVolume: Boolean = false
    private var conversationAwarenessVolume: Int = 2
    private var conversationAwarenessPauseMusic: Boolean = false

    var recentlyLostOwnership: Boolean = false

    private var lastPlayWithReplay: Boolean = false
    private var lastPlayTime: Long = 0L

    // Time for a player to act on the pause key before falling back to audio focus.
    private const val PAUSE_KEY_CHECK_MS = 500L
    private val mediaAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }
    // Non-null while we hold audio focus to keep an app paused.
    private var pauseFocusRequest: AudioFocusRequest? = null
    private val pauseWithFocusIfStillPlaying = Runnable { takeFocusIfStillPlaying() }
    private val delayedResume = Runnable { resumeForEarDetection() }
    private var earPauseAt = 0L
    // Media players running before the pause key, to tell whether the key stopped one.
    private var playersBeforePause = 0
    // What the last playback callback saw, to spot one caused only by a notification sound.
    private var lastMediaPlayers = -1
    private var lastIsActiveSeen: Boolean? = null
    private var lastOtherSounds: Set<Int>? = null

    fun initialize(audioManager: AudioManager, sharedPreferences: SharedPreferences) {
        if (this::audioManager.isInitialized) {
            return
        }
        this.audioManager = audioManager
        this.sharedPreferences = sharedPreferences
        Log.d("MediaController", "Initializing MediaController")
        relativeVolume = sharedPreferences.getBoolean("relative_conversation_awareness_volume", false)
        conversationAwarenessVolume = sharedPreferences.getInt("conversation_awareness_volume", (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 0.4).toInt())
        conversationAwarenessPauseMusic = sharedPreferences.getBoolean("conversation_awareness_pause_music", false)

        preferenceChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                "relative_conversation_awareness_volume" -> {
                    relativeVolume = sharedPreferences.getBoolean("relative_conversation_awareness_volume", false)
                }
                "conversation_awareness_volume" -> {
                    conversationAwarenessVolume = sharedPreferences.getInt("conversation_awareness_volume", (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * 0.4).toInt())
                }
                "conversation_awareness_pause_music" -> {
                    conversationAwarenessPauseMusic = sharedPreferences.getBoolean("conversation_awareness_pause_music", false)
                }
            }
        }

        sharedPreferences.registerOnSharedPreferenceChangeListener(preferenceChangeListener)

        audioManager.registerAudioPlaybackCallback(cb, null)
    }

    val cb = object : AudioManager.AudioPlaybackCallback() {
        @RequiresApi(Build.VERSION_CODES.R)
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            super.onPlaybackConfigChanged(configs)
            val now = SystemClock.uptimeMillis()
            val isActive = audioManager.isMusicActive
            // A notification or message tone (WhatsApp's sent sound, for example) starting or
            // stopping over music changes nothing for the media players, so leave it alone. Only
            // skipped when a non-media sound came or went, so a pause or play is never missed.
            val mediaPlayers = configs?.count { isMediaPlayer(it) } ?: mediaPlayerCount()
            val otherSounds = configs?.filterNot { isMediaPlayer(it) }?.map { it.hashCode() }?.toSet()
            val onlyOtherSoundsChanged = otherSounds != null && otherSounds != lastOtherSounds &&
                mediaPlayers == lastMediaPlayers && isActive == lastIsActiveSeen
            lastMediaPlayers = mediaPlayers
            lastIsActiveSeen = isActive
            lastOtherSounds = otherSounds
            if (onlyOtherSoundsChanged) {
                Log.d("MediaController", "Ignoring playback change from a notification or system sound")
                return
            }
            Log.d("MediaController", "Playback config changed, iPausedTheMedia: $iPausedTheMedia, isActive: $isActive, pausedForOtherDevice: $pausedForOtherDevice, lastKnownIsMusicActive: $lastKnownIsMusicActive")

            if (!isActive && lastPlayWithReplay && now - lastPlayTime < 2500L) {
                Log.d("MediaController", "Music paused shortly after play with replay; retrying play")
                lastPlayWithReplay = false
                sendPlay()
                lastKnownIsMusicActive = true
                return
            }

            if (now - lastPlaybackCallbackAt < PLAYBACK_DEBOUNCE_MS) {
                Log.d("MediaController", "Ignoring playback callback due to debounce (${now - lastPlaybackCallbackAt}ms)")
                lastPlaybackCallbackAt = now
                return
            }
            lastPlaybackCallbackAt = now

            if (now - lastSelfActionAt < SELF_ACTION_IGNORE_MS) {
                Log.d("MediaController", "Ignoring playback callback because it's likely caused by our own action (${now - lastSelfActionAt}ms since last self-action)")
                lastKnownIsMusicActive = isActive
                return
            }

            Log.d("MediaController", "Configs received: ${configs?.size ?: 0} configurations")
            val currentActiveContentTypes = configs?.flatMap { config ->
                Log.d("MediaController", "Processing config: ${config}, audioAttributes: ${config.audioAttributes}")
                config.audioAttributes?.let { attrs ->
                    val contentType = attrs.contentType
                    Log.d("MediaController", "Config content type: $contentType")
                    listOf(contentType)
                } ?: run {
                    Log.d("MediaController", "Config has no audioAttributes")
                    emptyList()
                }
            }?.toSet() ?: emptySet()

            Log.d("MediaController", "Current active content types: $currentActiveContentTypes")

            val hasNewMusicOrMovie = currentActiveContentTypes.any { contentType ->
                contentType == android.media.AudioAttributes.CONTENT_TYPE_MUSIC ||
                contentType == android.media.AudioAttributes.CONTENT_TYPE_MOVIE
            }

            Log.d("MediaController", "Has new music or movie: $hasNewMusicOrMovie")

            if (pausedForOtherDevice) {
                handler.removeCallbacks(clearPausedForOtherDeviceRunnable)
                handler.postDelayed(clearPausedForOtherDeviceRunnable, PAUSED_FOR_OTHER_DEVICE_CLEAR_MS)

                if (isActive) {
                    Log.d("MediaController", "Detected play while pausedForOtherDevice; attempting to take over")
                    if (!recentlyLostOwnership && hasNewMusicOrMovie) {
                        pausedForOtherDevice = false
                        userPlayedTheMedia = true
                        if (!pausedWhileTakingOver) {
                            ServiceManager.getService()?.takeOver("music")
                        }
                    } else {
                        Log.d("MediaController", "Skipping take-over due to recent ownership loss or no new music/movie")
                    }
                } else {
                    Log.d("MediaController", "Still not active while pausedForOtherDevice; will clear state after timeout")
                }

                lastKnownIsMusicActive = isActive
                return
            }

            if (configs != null && !iPausedTheMedia) {
                val localMac = ServiceManager.getService()?.localMac ?: return
                if (localMac == "") return
                ServiceManager.getService()?.aacpManager?.sendMediaInformataion(
                    localMac,
                    isActive
                )
                Log.d("MediaController", "User changed media state themselves; will wait for ear detection pause before auto-play")
                handler.postDelayed({
                    userPlayedTheMedia = audioManager.isMusicActive
                    if (audioManager.isMusicActive) {
                        pausedForOtherDevice = false
                    }
                }, 7)
            }

            Log.d("MediaController", "pausedWhileTakingOver: $pausedWhileTakingOver")
            if (!pausedWhileTakingOver && isActive && hasNewMusicOrMovie) {
                if (lastKnownIsMusicActive != true) {
                    if (!recentlyLostOwnership) {
                        Log.d("MediaController", "Music/movie is active and not pausedWhileTakingOver; requesting takeOver")
                        ServiceManager.getService()?.takeOver("music")
                    } else {
                        Log.d("MediaController", "Skipping take-over due to recent ownership loss")
                    }
                }
            }

            lastKnownIsMusicActive = hasNewMusicOrMovie && isActive
        }
    }

    @Synchronized
    fun getMusicActive(): Boolean {
        return audioManager.isMusicActive
    }

    @Synchronized
    fun sendPlayPause() {
        if (audioManager.isMusicActive) {
            Log.d("MediaController", "Sending pause because music is active")
            sendPause()
        } else {
            Log.d("MediaController", "Sending play because music is not active")
            sendPlay()
        }
    }

    @Synchronized
    fun sendPreviousTrack() {
        Log.d("MediaController", "Sending previous track")
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(
                KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_MEDIA_PREVIOUS
            )
        )
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(
                KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_MEDIA_PREVIOUS
            )
        )
        lastSelfActionAt = SystemClock.uptimeMillis()
    }

    @Synchronized
    fun sendNextTrack() {
        Log.d("MediaController", "Sending next track")
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(
                KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_MEDIA_NEXT
            )
        )
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(
                KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_MEDIA_NEXT
            )
        )
        lastSelfActionAt = SystemClock.uptimeMillis()
    }

    @Synchronized
    fun sendPause(force: Boolean = false) {
        Log.d("MediaController", "Sending pause with iPausedTheMedia: $iPausedTheMedia, userPlayedTheMedia: $userPlayedTheMedia, isMusicActive: ${audioManager.isMusicActive}, force: $force")
        if ((audioManager.isMusicActive) && (!userPlayedTheMedia || force)) {
            iPausedTheMedia = if (force) audioManager.isMusicActive else true
            userPlayedTheMedia = false
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(
                    KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PAUSE
                )
            )
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(
                    KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PAUSE
                )
            )
            lastSelfActionAt = SystemClock.uptimeMillis()
        }
    }

    @Synchronized
    fun sendPlay(replayWhenPaused: Boolean = false, force: Boolean = false) {
        Log.d("MediaController", "Sending play with iPausedTheMedia: $iPausedTheMedia, replayWhenPaused: $replayWhenPaused, force: $force")
        pauseFocusRequest?.let { request ->
            // Paused by taking audio focus: a play key could start a different app instead.
            Log.d("MediaController", "Giving audio focus back so the paused app resumes")
            pauseFocusRequest = null
            iPausedTheMedia = false
            pausedWhileTakingOver = false
            lastSelfActionAt = SystemClock.uptimeMillis()
            audioManager.abandonAudioFocusRequest(request)
            return
        }
        if (replayWhenPaused) {
            lastPlayWithReplay = true
            lastPlayTime = SystemClock.uptimeMillis()
        }
        if (iPausedTheMedia || force) { // very creative, ik. thanks.
            Log.d("MediaController", "Sending play and setting userPlayedTheMedia to false")
            userPlayedTheMedia = false
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(
                    KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PLAY
                )
            )
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(
                    KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PLAY
                )
            )
            lastSelfActionAt = SystemClock.uptimeMillis()
        }
        if (!audioManager.isMusicActive) {
            Log.d("MediaController", "Setting iPausedTheMedia to false")
            iPausedTheMedia = false
        }
        if (pausedWhileTakingOver) {
            Log.d("MediaController", "Setting pausedWhileTakingOver to false")
            pausedWhileTakingOver = false
        }
    }

    /**
     * Pauses media because an AirPod left the ear. Media keys only reach apps with a media session,
     * so apps without one (Facebook videos, for example) are paused by taking audio focus instead.
     */
    @Synchronized
    fun pauseForEarDetection(force: Boolean = false) {
        handler.removeCallbacks(delayedResume)
        handler.removeCallbacks(pauseWithFocusIfStillPlaying)
        val players = mediaPlayerCount()
        // Keep the first count when the second AirPod comes out of an already paused session.
        if (!iPausedTheMedia || players > playersBeforePause) playersBeforePause = players
        sendPause(force)
        if (iPausedTheMedia) {
            earPauseAt = SystemClock.uptimeMillis()
            handler.postDelayed(pauseWithFocusIfStillPlaying, PAUSE_KEY_CHECK_MS)
        }
    }

    /** Resumes what [pauseForEarDetection] paused, the same way it was paused. */
    @Synchronized
    fun resumeForEarDetection() {
        handler.removeCallbacks(delayedResume)
        handler.removeCallbacks(pauseWithFocusIfStillPlaying)
        val sincePause = SystemClock.uptimeMillis() - earPauseAt
        if (iPausedTheMedia && pauseFocusRequest == null && sincePause < PAUSE_KEY_CHECK_MS) {
            // The player may still be acting on the pause key, so it's too early to tell if it paused.
            handler.postDelayed(delayedResume, PAUSE_KEY_CHECK_MS - sincePause)
            return
        }
        if (pauseFocusRequest == null && playersBeforePause > 0 && mediaPlayerCount() >= playersBeforePause) {
            // A play key could start a different app on top of what is already playing.
            Log.d("MediaController", "Media is already playing, not sending play")
            pausedWhileTakingOver = false
        } else {
            sendPlay()
        }
        iPausedTheMedia = false
    }

    /**
     * Forgets an ear detection pause (AirPods disconnected, or the setting was turned off) without
     * the paused app resuming, which could be on the phone speaker.
     */
    @Synchronized
    fun dropEarDetectionPause() {
        handler.removeCallbacks(delayedResume)
        handler.removeCallbacks(pauseWithFocusIfStillPlaying)
        val held = pauseFocusRequest ?: return
        // A permanent gain turns the app's transient loss into a permanent one, so it stays paused.
        val permanent = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(mediaAttributes)
            .setOnAudioFocusChangeListener({ }, handler)
            .build()
        if (audioManager.requestAudioFocus(permanent) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            // Refused during a call. Keep holding, or the app would resume when the call ends.
            Log.w("MediaController", "Couldn't make the pause permanent, keeping audio focus")
            return
        }
        pauseFocusRequest = null
        iPausedTheMedia = false
        audioManager.abandonAudioFocusRequest(held)
        audioManager.abandonAudioFocusRequest(permanent)
    }

    @Synchronized
    private fun takeFocusIfStillPlaying() {
        if (!iPausedTheMedia || pauseFocusRequest != null) return
        val players = mediaPlayerCount()
        // Fewer players than before means the pause key worked.
        if (players == 0 || players < playersBeforePause) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(mediaAttributes)
            .setOnAudioFocusChangeListener(::onPauseFocusChanged, handler)
            .build()
        lastSelfActionAt = SystemClock.uptimeMillis()
        val result = audioManager.requestAudioFocus(request)
        Log.d("MediaController", "Media ignored the pause key, requested audio focus: $result")
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) pauseFocusRequest = request
    }

    @Synchronized
    private fun onPauseFocusChanged(change: Int) {
        // Only a permanent loss means the user started something else; don't resume over it.
        if (change != AudioManager.AUDIOFOCUS_LOSS) return
        val request = pauseFocusRequest ?: return
        Log.d("MediaController", "Another app took audio focus, nothing to resume")
        pauseFocusRequest = null
        iPausedTheMedia = false
        audioManager.abandonAudioFocusRequest(request)
    }

    // Unlike isMusicActive, which stays true for a few seconds after a pause, this updates at once.
    private fun mediaPlayerCount(): Int = audioManager.activePlaybackConfigurations.count { isMediaPlayer(it) }

    private fun isMediaPlayer(config: AudioPlaybackConfiguration): Boolean =
        when (config.audioAttributes.usage) {
            AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME, AudioAttributes.USAGE_UNKNOWN -> true
            else -> false
        }

    @Synchronized
    fun startSpeaking() {
        Log.d("MediaController", "Starting speaking max vol: ${audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}, current vol: ${audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)}, conversationAwarenessVolume: $conversationAwarenessVolume, relativeVolume: $relativeVolume")

        if (initialVolume == null) {
            initialVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            Log.d("MediaController", "Initial Volume: $initialVolume")
            val targetVolume = if (relativeVolume) {
                (initialVolume!! * conversationAwarenessVolume / 100)
            } else if (initialVolume!! > (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * conversationAwarenessVolume / 100)) {
                (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * conversationAwarenessVolume / 100)
            } else {
                initialVolume!!
            }
            smoothVolumeTransition(initialVolume!!, targetVolume)
            if (conversationAwarenessPauseMusic) {
                sendPause(force = true)
            }
        }
        Log.d("MediaController", "Initial Volume: $initialVolume")
    }

    @Synchronized
    fun stopSpeaking() {
        Log.d("MediaController", "Stopping speaking, initialVolume: $initialVolume")
        if (initialVolume != null) {
            smoothVolumeTransition(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC), initialVolume!!)
            if (conversationAwarenessPauseMusic) {
                sendPlay()
            }
            initialVolume = null
        }
    }

    private fun smoothVolumeTransition(fromVolume: Int, toVolume: Int) {
        Log.d("MediaController", "Smooth volume transition from $fromVolume to $toVolume")
        val step = if (fromVolume < toVolume) 1 else -1
        val delay = 50L
        var currentVolume = fromVolume

        handler.post(object : Runnable {
            override fun run() {
                if (currentVolume != toVolume) {
                    currentVolume += step
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, currentVolume, 0)
                    handler.postDelayed(this, delay)
                }
            }
        })
    }
}
