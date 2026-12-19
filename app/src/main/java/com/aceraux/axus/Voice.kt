package com.aceraux.axus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

object V {
    private var tts: TextToSpeech? = null
    private var sr: SpeechRecognizer? = null
    private val h = Handler(Looper.getMainLooper())

    fun init(c: Context) {
        tts = TextToSpeech(c.applicationContext) { if (it == TextToSpeech.SUCCESS) tts?.language = Locale.FRENCH }
    }

    fun speak(t: String, fin: () -> Unit = {}) {
        val tt = tts
        if (tt == null) { fin(); return }
        tt.setSpeechRate(S.vitesse)
        tt.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { h.post { fin() } }
            override fun onError(id: String?) { h.post { fin() } }
        })
        val b = Bundle()
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, S.volume)
        tt.speak(t, TextToSpeech.QUEUE_FLUSH, b, "axus")
    }

    fun stop() {
        tts?.stop()
        sr?.destroy(); sr = null
        h.removeCallbacksAndMessages(null)
    }

    fun delayed(ms: Long, f: () -> Unit) { h.postDelayed({ f() }, ms) }

    fun listen(c: Context, partiel: (String) -> Unit, ok: (String) -> Unit, err: (Int) -> Unit) {
        sr?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(c.applicationContext)
        sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) { err(e) }
            override fun onResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrBlank()) err(SpeechRecognizer.ERROR_NO_MATCH) else ok(t)
            }
            override fun onPartialResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!t.isNullOrBlank()) partiel(t)
            }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        r.startListening(i)
    }
}
