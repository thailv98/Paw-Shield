package com.pawshield.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.util.Log
import com.pawshield.game.R
import com.pawshield.game.settings.Settings
import java.io.IOException

enum class Sound(internal val resource: Int) {
    CLICK(R.raw.sfx_click),
    DENIED(R.raw.sfx_denied),
    DRAW(R.raw.sfx_draw),
    RELEASE(R.raw.sfx_release),
    IMPACT(R.raw.sfx_impact),
    BUMP(R.raw.sfx_bump),
    BUZZ(R.raw.sfx_buzz),
    STING(R.raw.sfx_sting),
    YELP(R.raw.sfx_yelp),
    BARK(R.raw.sfx_bark),
    SPLASH(R.raw.sfx_splash),
    POP(R.raw.sfx_pop),
    TICK(R.raw.sfx_tick),
    STAR(R.raw.sfx_star),
    WIN(R.raw.sfx_win),
    LOSE(R.raw.sfx_lose),
    COIN(R.raw.sfx_coin),
    REWARD(R.raw.sfx_reward),
}

enum class Music(internal val resource: Int) {
    MENU(R.raw.menu_music),
    GAME(R.raw.game_music),
}

/** Plays effects and one looping tune, each at its own volume. Belongs to one activity. */
class GameAudio(private val context: Context) {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(MAX_STREAMS).setAudioAttributes(attributes).build()
    private val samples = Sound.entries.associateWith { pool.load(context, it.resource, 1) }
    private val loops = mutableMapOf<Sound, Int>()

    private var soundVolume = 0f
    private var musicVolume = 0f

    private var wanted: Music? = null
    private var player: MediaPlayer? = null
    private var playing: Music? = null
    private var isPrepared = false
    private var isActive = false

    // region Settings and lifecycle

    fun apply(settings: Settings) {
        soundVolume = if (settings.muted) 0f else settings.soundVolume
        musicVolume = if (settings.muted) 0f else settings.musicVolume
        if (soundVolume == 0f) stopLoops()
        updateMusic()
    }

    fun resume() {
        isActive = true
        updateMusic()
    }

    /** Goes quiet, for when the game is no longer in front. */
    fun pause() {
        isActive = false
        stopLoops()
        updateMusic()
    }

    fun release() {
        isActive = false
        abandonFocus()
        releasePlayer()
        pool.release()
    }

    // endregion

    // region Effects

    /** [pitch] of 2 is an octave higher. */
    fun play(sound: Sound, volume: Float = 1f, pitch: Float = 1f) {
        val v = soundVolume * volume
        if (v > 0 && isActive) pool.play(samples.getValue(sound), v, v, 1, 0, pitch)
    }

    /** Keeps a sound going at the given volume; 0 ends it. Cheap enough to call every frame. */
    fun loop(sound: Sound, volume: Float) {
        val v = if (isActive) soundVolume * volume else 0f
        val stream = loops[sound]
        when {
            v <= 0.01f -> if (stream != null) {
                pool.stop(stream)
                loops -= sound
            }
            stream != null -> pool.setVolume(stream, v, v)
            else -> {
                val started = pool.play(samples.getValue(sound), v, v, 2, -1, 1f)
                // 0 means that the sample has not been loaded yet; the next call tries again.
                if (started != 0) loops[sound] = started
            }
        }
    }

    fun stopLoops() {
        loops.values.forEach(pool::stop)
        loops.clear()
    }

    // endregion

    // region Music

    fun music(music: Music?) {
        wanted = music
        updateMusic()
    }

    private fun updateMusic() {
        val music = wanted
        if (music == null || musicVolume == 0f || !isActive) {
            if (isPrepared && player?.isPlaying == true) player?.pause()
            abandonFocus()
            return
        }
        if (playing != music) load(music)
        player?.setVolume(musicVolume * MUSIC_LEVEL, musicVolume * MUSIC_LEVEL)
        if (isPrepared && player?.isPlaying == false && requestFocus()) player?.start()
    }

    private fun load(music: Music) {
        releasePlayer()
        playing = music
        val new = MediaPlayer()
        player = new
        new.setAudioAttributes(attributes)
        new.isLooping = true
        new.setOnPreparedListener {
            if (player === new) {
                isPrepared = true
                updateMusic()
            }
        }
        new.setOnErrorListener { _, what, extra ->
            Log.w(TAG, "Music failed: $what/$extra")
            if (player === new) releasePlayer()
            true
        }
        try {
            context.resources.openRawResourceFd(music.resource).use {
                new.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            new.prepareAsync()
        } catch (error: IOException) {
            Log.w(TAG, "Music is not available", error)
        }
    }

    private fun releasePlayer() {
        player?.release()
        player = null
        playing = null
        isPrepared = false
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var hasFocus = false
    private val onFocusChange = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (isActive && isPrepared && musicVolume > 0) player?.start()
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                if (isPrepared) player?.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (isPrepared) player?.pause()
        }
    }
    private val focusRequest by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(onFocusChange)
                .build()
        } else {
            null
        }
    }

    private fun requestFocus(): Boolean {
        if (hasFocus) return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.requestAudioFocus(focusRequest!!)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(onFocusChange, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasFocus
    }

    private fun abandonFocus() {
        if (!hasFocus) return
        hasFocus = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.abandonAudioFocusRequest(focusRequest!!)
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(onFocusChange)
        }
    }

    // endregion

    private companion object {
        const val TAG = "GameAudio"
        const val MAX_STREAMS = 8

        /** Music stays behind the effects at equal slider positions. */
        const val MUSIC_LEVEL = 0.55f
    }
}
