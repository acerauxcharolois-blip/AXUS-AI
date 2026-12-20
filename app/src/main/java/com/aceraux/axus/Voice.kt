package com.aceraux.axus

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

object V {
    private var tts: TextToSpeech? = null
    private var app: Context? = null
    private val h = Handler(Looper.getMainLooper())
    private var epoch = 0
    private var vol0 = -1

    fun init(c: Context) {
        val a = c.applicationContext
        app = a
        tts = TextToSpeech(a) { if (it == TextToSpeech.SUCCESS) tts?.language = Locale.FRENCH }
    }

    fun speak(t: String, fin: () -> Unit) {
        val tt = tts
        if (tt == null) { fin(); return }
        val mon = ++epoch
        tt.setSpeechRate(S.vitesse)
        tt.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { h.post { if (mon == epoch) fin() } }
            override fun onError(id: String?) { h.post { if (mon == epoch) fin() } }
        })
        val b = Bundle()
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, S.volume)
        tt.speak(t.take(3900), TextToSpeech.QUEUE_FLUSH, b, "axus")
    }

    fun stop() {
        epoch++
        tts?.stop()
    }

    fun baisser() {
        val a = app?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        vol0 = a.getStreamVolume(AudioManager.STREAM_MUSIC)
        a.setStreamVolume(AudioManager.STREAM_MUSIC, maxOf(1, vol0 / 3), 0)
    }

    fun restaurer() {
        val a = app?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (vol0 >= 0) a.setStreamVolume(AudioManager.STREAM_MUSIC, vol0, 0)
        vol0 = -1
    }
}
