package com.david.jarvis

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class Voz(private val contexto: Context, private val llave: String) : TextToSpeech.OnInitListener {

    private val principal = Handler(Looper.getMainLooper())
    private val audio = contexto.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var foco: AudioFocusRequest? = null
    private var reconocedor: SpeechRecognizer? = null
    private var pista: AudioTrack? = null
    private var tts: TextToSpeech = TextToSpeech(contexto, this)
    private var ttsListo = false
    private var hablando = false

    private val cliente = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    var alEmpezarAHablar: () -> Unit = {}
    var alTerminarDeHablar: () -> Unit = {}
    var alEscuchar: () -> Unit = {}

    override fun onInit(status: Int) {
        ttsListo = status == TextToSpeech.SUCCESS
        if (ttsListo) {
            tts.setPitch(0.7f)
            tts.setSpeechRate(0.95f)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    principal.post { terminarHabla() }
                }
                override fun onError(id: String?) {
                    principal.post { terminarHabla() }
                }
            })
        }
    }

    private fun terminarHabla() {
        hablando = false
        alTerminarDeHablar()
    }

    fun hablar(texto: String, idioma: String) {
        hablando = true
        alEmpezarAHablar()
        if (llave.isEmpty()) {
            conTelefono(texto, idioma)
            return
        }
        Thread {
            val pcm = generar(texto)
            principal.post {
                if (pcm == null) conTelefono(texto, idioma) else reproducir(pcm)
            }
        }.start()
    }

    fun callar() {
        try { pista?.stop() } catch (e: Exception) {}
        try { tts.stop() } catch (e: Exception) {}
        hablando = false
    }

    private fun conTelefono(texto: String, idioma: String) {
        if (!ttsListo) {
            terminarHabla()
            return
        }
        tts.language = Locale.forLanguageTag(idioma)
        tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    private fun generar(texto: String): ByteArray? {
        return try {
            val contenido = JSONObject().put("type", "text").put("text", texto)
                .put("annotations", JSONArray().put(JSONObject().put("type", "speech_metadata")
                    .put("style", "warm, calm and elegant British butler, kind and slightly witty")))
            val cuerpo = JSONObject()
                .put("model", "gemini-3.8-flash-tts")
                .put("input", JSONArray().put(JSONObject().put("type", "user_input").put("content", JSONArray().put(contenido))))
                .put("response_format", JSONObject().put("type", "audio").put("mime_type", "audio/l16").put("sample_rate", 24000))
                .put("generation_config", JSONObject().put("speech_config", JSONArray().put(JSONObject().put("voice", "Charon"))))
            val pedido = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/interactions")
                .header("x-goog-api-key", llave)
                .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val cruda = cliente.newCall(pedido).execute().use { it.body?.string() ?: "" }
            val raiz = JSONObject(cruda)
            if (raiz.has("error")) return null
            val pasos = raiz.getJSONArray("steps")
            var datos: String? = null
            for (i in 0 until pasos.length()) {
                val paso = pasos.getJSONObject(i)
                if (paso.optString("type") != "model_output") continue
                val partes = paso.optJSONArray("content") ?: continue
                for (k in 0 until partes.length()) {
                    val parte = partes.getJSONObject(k)
                    if (parte.optString("type") == "audio") datos = parte.optString("data")
                }
            }
            if (datos.isNullOrEmpty()) null else Base64.decode(datos, Base64.DEFAULT)
        } catch (e: Exception) {
            null
        }
    }

    private fun reproducir(pcm: ByteArray) {
        Thread {
            try {
                pista?.release()
                val minimo = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val nueva = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(24000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(minimo, pcm.size))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                pista = nueva
                nueva.write(pcm, 0, pcm.size)
                nueva.play()
                Thread.sleep(pcm.size / 2 * 1000L / 24000L + 300)
                nueva.stop()
            } catch (e: Exception) {
            }
            principal.post { terminarHabla() }
        }.start()
    }

    private fun bajarMusica() {
        val atributos = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val pedido = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(atributos).build()
        foco = pedido
        audio.requestAudioFocus(pedido)
    }

    private fun subirMusica() {
        foco?.let { audio.abandonAudioFocusRequest(it) }
        foco = null
    }

    fun escuchar(idioma: String, alResultado: (String) -> Unit, alFallar: (Int) -> Unit) {
        escucharIntento(idioma, alResultado, alFallar, true)
    }

    private fun escucharIntento(idioma: String, alResultado: (String) -> Unit, alFallar: (Int) -> Unit, reintentar: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(contexto)) {
            alFallar(-1)
            return
        }
        bajarMusica()
        reconocedor?.destroy()
        val rec = SpeechRecognizer.createSpeechRecognizer(contexto)
        reconocedor = rec
        val intento = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intento.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intento.putExtra(RecognizerIntent.EXTRA_LANGUAGE, idioma)
        intento.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        intento.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        intento.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        intento.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        intento.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
        intento.putExtra("android.speech.extra.AUDIO_SOURCE", 7)

        var ultimoParcial = ""
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(resultados: Bundle?) {
                subirMusica()
                val lista = resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val texto = lista?.firstOrNull() ?: ultimoParcial
                if (texto.isBlank()) {
                    alFallar(0)
                } else {
                    alResultado(texto)
                }
            }
            override fun onPartialResults(parcial: Bundle?) {
                val lista = parcial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val texto = lista?.firstOrNull()
                if (!texto.isNullOrBlank()) ultimoParcial = texto
            }
            override fun onError(error: Int) {
                subirMusica()
                if (ultimoParcial.isNotBlank()) {
                    alResultado(ultimoParcial)
                } else if (reintentar && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    escucharIntento(idioma, alResultado, alFallar, false)
                } else {
                    alFallar(error)
                }
            }
            override fun onReadyForSpeech(p: Bundle?) { alEscuchar() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        rec.startListening(intento)
    }

    fun parar() {
        subirMusica()
        try { reconocedor?.cancel() } catch (e: Exception) {}
    }

    fun liberar() {
        subirMusica()
        try { pista?.release() } catch (e: Exception) {}
        try { reconocedor?.destroy() } catch (e: Exception) {}
        try { tts.shutdown() } catch (e: Exception) {}
    }
}
