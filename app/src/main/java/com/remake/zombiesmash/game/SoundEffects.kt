package com.remake.zombiesmash.game

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator

class SoundEffects(context: Context) {
    private val toneGen: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 55)
    } catch (_: Exception) {
        null
    }

    private var bgmPlayer: MediaPlayer? = null

    init {
        try {
            val afd = context.assets.openFd("bgm.ogg")
            bgmPlayer = MediaPlayer().apply {
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                isLooping = true
                setVolume(0.45f, 0.45f)
                prepare()
            }
        } catch (_: Exception) {
            // Optional bgm.ogg not bundled; runs silently without error
        }
    }

    fun startMusic() {
        try {
            if (bgmPlayer?.isPlaying == false) bgmPlayer?.start()
        } catch (_: Exception) {}
    }

    fun pauseMusic() {
        try {
            if (bgmPlayer?.isPlaying == true) bgmPlayer?.pause()
        } catch (_: Exception) {}
    }

    fun playSmash() {
        toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 45)
    }

    fun playFreeze() {
        toneGen?.startTone(ToneGenerator.TONE_CDMA_HIGH_L, 120)
    }

    fun playHouseHit() {
        toneGen?.startTone(ToneGenerator.TONE_PROP_NACK, 80)
    }

    fun playUpgrade() {
        toneGen?.startTone(ToneGenerator.TONE_PROP_ACK, 90)
    }

    fun release() {
        bgmPlayer?.release()
        bgmPlayer = null
        toneGen?.release()
    }
}
