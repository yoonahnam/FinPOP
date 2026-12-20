package com.finpop.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.*

internal val LocalGameAudio = staticCompositionLocalOf<GameAudio> { error("Missing GameAudio") }

internal class GameAudio(private val context: Context) {
    private val prefs = context.getSharedPreferences("game_audio", Context.MODE_PRIVATE)
    // Earlier builds saved 85% even when the slider was never touched.
    init {
        if (!prefs.getBoolean("updatedEffectsDefault", false)) {
            val update = prefs.edit().putBoolean("updatedEffectsDefault", true)
            if (prefs.getFloat("effects", 1f) == .85f) update.remove("effects")
            update.apply()
        }
    }

    var music by mutableFloatStateOf(prefs.getFloat("music", .70f))
        private set
    var effects by mutableFloatStateOf(prefs.getFloat("effects", 1f))
        private set
    var musicMuted by mutableStateOf(prefs.getBoolean("musicMuted", false))
        private set
    var effectsMuted by mutableStateOf(prefs.getBoolean("effectsMuted", false))
        private set

    private fun attributes(type: Int) = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(type).build()
    private var pool: SoundPool? = null
    private var chime = 0
    private var resumeAt = 0
    private var fade = 1f
    private val fadeIn = object : Runnable {
        override fun run() {
            if (!foreground || !ready) return
            fade = (fade + .1f).coerceAtMost(1f)
            sync()
            if (fade < 1f && ready) handler.postDelayed(this, 30L)
        }
    }
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var retries = 0
    private val retry = Runnable {
        if (foreground && track != 0 && player == null) prepareTrack()
    }
    private var track = 0
    private var ready = false
    private var foreground = false

    fun roll() {
        if (foreground && !effectsMuted && effects > 0f) pool?.play(chime, effects, effects, 1, 0, 1f)
    }

    fun volume(bgm: Boolean, value: Float) {
        if (bgm) {
            music = value
            musicMuted = false
            sync()
        } else {
            effects = value
            effectsMuted = false
        }
    }

    fun toggle(bgm: Boolean) {
        if (bgm) {
            if (music == 0f) volume(true, .70f) else musicMuted = !musicMuted
            sync()
        } else {
            if (effects == 0f) volume(false, 1f) else effectsMuted = !effectsMuted
        }
        save()
    }

    fun save() {
        prefs.edit().putFloat("music", music).putFloat("effects", effects)
            .putBoolean("musicMuted", musicMuted).putBoolean("effectsMuted", effectsMuted).apply()
    }

    fun setForeground(active: Boolean) {
        if (active == foreground) return
        foreground = active
        handler.removeCallbacks(retry)
        if (!active) {
            save()
            if (ready) resumeAt = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
            releaseMusic()
            releaseEffects()
            return
        }
        pool = SoundPool.Builder().setMaxStreams(1)
            .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_SONIFICATION)).build().also {
                chime = it.load(context, R.raw.dice_chime, 1)
            }
        retries = 0
        if (track != 0) prepareTrack()
    }

    private fun releaseEffects() {
        pool?.release()
        pool = null
        chime = 0
    }

    fun select(inMatch: Boolean) {
        val res = if (inMatch) R.raw.trip_trap_trouble else R.raw.at_the_sky_bar
        if (track == res && player != null) return
        handler.removeCallbacks(retry)
        releaseMusic()
        if (track != res) resumeAt = 0
        track = res
        retries = 0
        if (foreground) prepareTrack()
    }

    private fun recover() {
        releaseMusic()
        handler.removeCallbacks(retry)
        if (foreground && retries < 2) {
            retries++
            handler.postDelayed(retry, 500L * retries)
        }
    }

    private fun prepareTrack() {
        val res = track
        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_MUSIC))
            context.resources.openRawResourceFd(res).use {
                next.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            next.setOnPreparedListener {
                if (player === it) {
                    it.isLooping = true
                    if (resumeAt > 0) {
                        it.setOnSeekCompleteListener { resumed ->
                            if (player === resumed && !ready) beginPlayback()
                        }
                        it.seekTo(resumeAt)
                    } else beginPlayback()
                }
            }
            next.setOnErrorListener { failed, what, extra ->
                if (player === failed) {
                    Log.w("GameAudio", "Playback error: track=$res what=$what extra=$extra")
                    recover()
                }
                true
            }
            next.prepareAsync()
        } catch (e: Exception) {
            Log.w("GameAudio", "Unable to load music", e)
            recover()
        }
    }

    private fun beginPlayback() {
        resumeAt = 0
        ready = true
        fade = 0f
        sync()
        if (ready) handler.postDelayed(fadeIn, 30L)
    }

    private fun sync() {
        val current = player ?: return
        if (!ready) return
        try {
            current.setVolume(music * fade, music * fade)
            if (foreground && !musicMuted && music > 0f) {
                if (!current.isPlaying) current.start()
            } else if (current.isPlaying) current.pause()
        } catch (e: IllegalStateException) {
            Log.w("GameAudio", "Player state lost", e)
            recover()
        }
    }

    private fun releaseMusic() {
        handler.removeCallbacks(fadeIn)
        ready = false
        player?.release()
        player = null
    }

    fun release() {
        handler.removeCallbacks(retry)
        track = 0
        releaseMusic()
        releaseEffects()
    }
}
