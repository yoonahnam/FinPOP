package com.finpop.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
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
    private val pool = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_SONIFICATION)).build()
    private val chime = pool.load(context, R.raw.dice_chime, 1)
    private var player: MediaPlayer? = null
    private var track = 0
    private var ready = false
    private var foreground = false

    fun roll() {
        if (foreground && !effectsMuted && effects > 0f) pool.play(chime, effects, effects, 1, 0, 1f)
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
        foreground = active
        if (!active) save()
        sync()
    }

    fun select(inMatch: Boolean) {
        val res = if (inMatch) R.raw.trip_trap_trouble else R.raw.at_the_sky_bar
        if (track == res && player != null) return
        player?.release()
        ready = false
        track = res
        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_MUSIC))
            context.resources.openRawResourceFd(res).use {
                next.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            next.setOnPreparedListener {
                if (player === it) {
                    ready = true
                    it.isLooping = true
                    sync()
                }
            }
            next.setOnErrorListener { failed, _, _ ->
                if (player === failed) releaseMusic()
                true
            }
            next.prepareAsync()
        } catch (e: Exception) {
            android.util.Log.w("GameAudio", "Unable to load music", e)
            releaseMusic()
        }
    }

    private fun sync() {
        val current = player ?: return
        if (!ready) return
        current.setVolume(music, music)
        if (foreground && !musicMuted && music > 0f) {
            if (!current.isPlaying) current.start()
        } else if (current.isPlaying) current.pause()
    }

    private fun releaseMusic() {
        ready = false
        player?.release()
        player = null
    }

    fun release() {
        releaseMusic()
        pool.release()
    }
}
