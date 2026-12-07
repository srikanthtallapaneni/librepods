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

package me.kavishdevar.librepods.utils

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Plays a soft two-note chime when the AirPods connect (rising) and disconnect (falling).
 *
 * The tones are synthesized at runtime, so no audio assets ship with the app. The chime follows
 * the AACP link, not ear detection, so taking a bud out or putting it in the case is silent while
 * the link stays up. Flaps are absorbed: a disconnect only chimes once the link has stayed down for
 * [DISCONNECT_GRACE_MS], and a connect never chimes twice in a row.
 */
class ConnectionChime(
    private val context: Context,
    private val prefs: SharedPreferences
) {
    private enum class Announced { NONE, CONNECTED, DISCONNECTED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private var lastAnnounced = Announced.NONE
    private var pending: Job? = null

    private val enabled get() = prefs.getBoolean(PREF_KEY, true)

    /**
     * The AirPods were already connected when the service started (app opened, service restarted):
     * remember it without chiming, so the connect that follows stays silent.
     */
    @Synchronized
    fun markAlreadyConnected() {
        pending?.cancel()
        lastAnnounced = Announced.CONNECTED
    }

    /** The AACP link is up and the handshake has been sent. */
    @Synchronized
    fun onConnected() {
        // A reconnect inside the grace period: the disconnect chime never played, so stay quiet.
        pending?.cancel()
        if (lastAnnounced == Announced.CONNECTED) return
        pending = scope.launch {
            // Give A2DP a moment to come up so the chime plays in the AirPods, not the phone.
            var waited = 0L
            while (!bluetoothOutputActive() && waited < CONNECT_ROUTE_WAIT_MS) {
                delay(250)
                waited += 250
            }
            delay(CONNECT_SETTLE_MS)
            synchronized(this@ConnectionChime) {
                lastAnnounced = Announced.CONNECTED
            }
            if (enabled && canPlay(onPhoneSpeaker = !bluetoothOutputActive())) play(rising = true)
        }
    }

    /** The AACP link went down. Called once or more per disconnect; repeats are ignored. */
    @Synchronized
    fun onDisconnected() {
        // Never chimed for this connection (or already chimed the disconnect): nothing to undo.
        if (lastAnnounced != Announced.CONNECTED) {
            pending?.cancel()
            return
        }
        if (pending?.isActive == true) return
        pending = scope.launch {
            delay(DISCONNECT_GRACE_MS)
            synchronized(this@ConnectionChime) {
                lastAnnounced = Announced.DISCONNECTED
            }
            // The AirPods are gone, so this plays on the phone: respect silent and vibrate.
            if (enabled && canPlay(onPhoneSpeaker = !bluetoothOutputActive())) play(rising = false)
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun bluetoothOutputActive(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }

    private fun canPlay(onPhoneSpeaker: Boolean): Boolean {
        // Never chime over a call or a ringing phone.
        if (audioManager.mode != AudioManager.MODE_NORMAL) return false
        if (onPhoneSpeaker && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        return true
    }

    private fun play(rising: Boolean) {
        val pcm = synthesize(rising)
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            track.write(pcm, 0, pcm.size)
            track.setNotificationMarkerPosition(pcm.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) = t.release()
                override fun onPeriodicNotification(t: AudioTrack) {}
            })
            track.play()
            // Backstop in case the marker callback never fires.
            scope.launch {
                delay(CHIME_MS + 1500L)
                try { track.release() } catch (_: Exception) {}
            }
            Log.d(TAG, "Played ${if (rising) "connect" else "disconnect"} chime")
        } catch (e: Exception) {
            Log.w(TAG, "Could not play chime: ${e.message}")
        }
    }

    /** Two overlapping bell-like notes, a fifth apart: up for connect, down for disconnect. */
    private fun synthesize(rising: Boolean): ShortArray {
        val low = 587.33  // D5
        val high = 880.0  // A5
        val notes = if (rising) listOf(low, high) else listOf(high, low)
        val total = SAMPLE_RATE * CHIME_MS / 1000
        val out = DoubleArray(total)
        notes.forEachIndexed { i, freq ->
            val start = SAMPLE_RATE * NOTE_OFFSET_MS * i / 1000
            for (n in 0 until total - start) {
                val t = n.toDouble() / SAMPLE_RATE
                val attack = min(1.0, t / ATTACK_S)
                val env = attack * exp(-t / DECAY_S)
                val tone = sin(2 * PI * freq * t) + 0.25 * sin(2 * PI * freq * 2 * t)
                out[start + n] += env * tone
            }
        }
        // Short fade at the very end so nothing clicks.
        val fade = SAMPLE_RATE * 20 / 1000
        for (n in 0 until fade) out[total - 1 - n] *= n.toDouble() / fade
        return ShortArray(total) { (out[it] * PEAK * Short.MAX_VALUE).toInt().toShort() }
    }

    companion object {
        private const val TAG = "ConnectionChime"
        const val PREF_KEY = "connection_sounds"

        private const val SAMPLE_RATE = 44100
        private const val CHIME_MS = 700
        private const val NOTE_OFFSET_MS = 130
        private const val ATTACK_S = 0.006
        private const val DECAY_S = 0.12
        // Quiet on purpose: well under half scale even where the two notes overlap.
        private const val PEAK = 0.22

        private const val CONNECT_ROUTE_WAIT_MS = 3000L
        private const val CONNECT_SETTLE_MS = 300L
        private const val DISCONNECT_GRACE_MS = 3000L
    }
}
