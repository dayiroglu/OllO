package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import java.util.Locale

/** OllO's own voice commands: listens once, shows what it heard and runs it. */
class VoiceDialog(private val activity: Activity, private val meaning: (String) -> Outcome?) {
    /**
     * [label] is shown with a check mark before [action] runs, [hold] milliseconds later.
     * An [answer] is read aloud and stays long enough to be read.
     */
    class Outcome(val label: String, val answer: Boolean = false, val hold: Long = 800, val action: () -> Unit)
    private var voice: TextToSpeech? = null

    private val dialog = Dialog(activity)
    private var recognizer: SpeechRecognizer? = null
    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focus = AudioManager.OnAudioFocusChangeListener {}
    private var station: Station? = null
    private var music = false

    fun show() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION)
            return
        }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_voice)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        val accent = Accent.color(activity)
        dialog.findViewById<ImageView>(R.id.voice_mic).background = Accent.shape(activity, accent, 999f)
        dialog.findViewById<View>(R.id.voice_again).background = Accent.shape(activity, accent, 22f)
        dialog.findViewById<View>(R.id.voice_again).setOnClickListener { listen() }
        dialog.findViewById<View>(R.id.voice_close).setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { end() }
        quiet()
        dialog.show()
        listen()
    }

    /** OllO's own sound stops while the microphone is open. */
    private fun quiet() {
        station = RadioPlayer.station.takeIf { RadioPlayer.on }
        music = LocalPlayer.playing
        if (station != null) RadioPlayer.stop()
        if (music) LocalPlayer.pause()
        @Suppress("DEPRECATION")
        audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
    }

    private var restored = false

    private fun restore() {
        if (restored) return
        restored = true
        @Suppress("DEPRECATION")
        audio.abandonAudioFocus(focus)
        station?.let { RadioPlayer.play(activity, it) }
        if (music) LocalPlayer.resume()
    }

    private fun end() {
        recognizer?.destroy()
        recognizer = null
        voice?.shutdown()
        voice = null
        restore()
    }

    /**
     * Reads an answer aloud where the device can; the words stay on screen either way. [started]
     * and [done] tell how far the reading is.
     */
    private fun say(words: String, started: () -> Unit, done: () -> Unit) {
        voice?.shutdown()
        voice = TextToSpeech(activity) { status ->
            val speech = voice
            if (status != TextToSpeech.SUCCESS || speech == null) return@TextToSpeech
            speech.language = Locale.forLanguageTag(activity.getString(R.string.voice_language))
            speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = started()
                override fun onDone(id: String?) = done()

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) = Unit
            })
            speech.speak(words, TextToSpeech.QUEUE_FLUSH, null, "ollo")
        }
    }

    private fun text(id: Int, value: CharSequence) {
        dialog.findViewById<TextView>(id).text = value
    }

    private fun failed(title: Int, detail: String) {
        text(R.id.voice_title, activity.getString(title))
        text(R.id.voice_detail, detail)
        dialog.findViewById<View>(R.id.voice_again).visibility = View.VISIBLE
    }

    private fun listen() {
        dialog.findViewById<View>(R.id.voice_again).visibility = View.GONE
        text(R.id.voice_title, activity.getString(R.string.voice_listening))
        text(R.id.voice_detail, activity.getString(R.string.voice_examples))
        recognizer?.destroy()
        recognizer = null
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            failed(R.string.voice_missing, activity.getString(R.string.voice_missing_hint))
            return
        }
        val speech = SpeechRecognizer.createSpeechRecognizer(activity)
        recognizer = speech
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle) {
                val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                understood(heard)
            }

            override fun onPartialResults(partial: Bundle) {
                val heard = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!heard.isNullOrBlank()) text(R.id.voice_detail, heard)
            }

            override fun onError(error: Int) = failed(
                R.string.voice_unknown,
                when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        activity.getString(R.string.net_error)
                    else -> activity.getString(R.string.voice_examples)
                }
            )

            override fun onRmsChanged(level: Float) {
                val scale = 1f + level.coerceIn(0f, 10f) / 50f
                dialog.findViewById<View>(R.id.voice_mic).apply {
                    scaleX = scale
                    scaleY = scale
                }
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(type: Int, params: Bundle?) {}
        })
        val language = activity.getString(R.string.voice_language)
        speech.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        )
    }

    /** Takes the first of the recognizer's guesses that means something. */
    private fun understood(heard: List<String>) {
        var outcome: Outcome? = null
        val said = heard.firstOrNull { meaning(it)?.also { found -> outcome = found } != null }
        val found = outcome
        if (said == null || found == null) {
            failed(R.string.voice_unknown, heard.firstOrNull()?.let { "“$it”" } ?: activity.getString(R.string.voice_examples))
            return
        }
        text(R.id.voice_title, "“$said”")
        if (found.answer) {
            text(R.id.voice_detail, found.label)
        } else text(R.id.voice_detail, "✓  " + found.label)
        val view = dialog.findViewById<View>(R.id.voice_mic)
        var finished = false
        val finish = Runnable {
            if (finished || !dialog.isShowing) return@Runnable
            finished = true
            // The old sound comes back first, so the command has the last word.
            restore()
            dialog.dismiss()
            found.action()
        }
        if (!found.answer) {
            view.postDelayed(finish, found.hold)
            return
        }
        // Long enough to be read, for a device that cannot speak. While it speaks the window
        // stays until the last word is said.
        view.postDelayed(finish, (3000 + found.label.length * 90L).coerceAtMost(20_000))
        say(found.label, started = {
            view.post {
                view.removeCallbacks(finish)
                view.postDelayed(finish, 90_000)
            }
        }, done = {
            view.post {
                view.removeCallbacks(finish)
                view.postDelayed(finish, 900)
            }
        })
    }

    companion object {
        const val PERMISSION = 3
    }
}
