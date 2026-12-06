package com.david.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var recognizer: SpeechRecognizer
    private lateinit var estado: TextView
    private val cliente = OkHttpClient()

    private val personalidad = "Eres Jarvis, el asistente personal de David. " +
        "Trátalo de señor. Eres un mayordomo elegante con humor, un amigo cercano " +
        "y un poco protector como una mamá. Eres cálido, nunca frío ni robótico. " +
        "Habla en español. Si el señor va apurado, responde corto; si hay tiempo, conversa."

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val capa = LinearLayout(this)
        capa.orientation = LinearLayout.VERTICAL
        capa.gravity = Gravity.CENTER
        capa.setPadding(48, 48, 48, 48)

        estado = TextView(this)
        estado.textSize = 20f
        estado.gravity = Gravity.CENTER
        estado.text = "Jarvis a su servicio, señor."

        val boton = Button(this)
        boton.text = "Hablar con Jarvis"
        boton.setOnClickListener { escuchar() }

        capa.addView(estado)
        capa.addView(boton)
        setContentView(capa)

        tts = TextToSpeech(this, this)
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)

        ActivityCompat.requestPermissions(
            this, arrayOf(Manifest.permission.RECORD_AUDIO), 1
        )
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("es", "ES")
            tts.setPitch(0.75f)
            tts.setSpeechRate(0.95f)
        }
    }

    private fun escuchar() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            estado.text = "Necesito permiso del micrófono, señor."
            return
        }
        val intento = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intento.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intento.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(resultados: Bundle?) {
                val lista = resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val texto = lista?.firstOrNull() ?: return
                estado.text = "Usted dijo: $texto"
                preguntarAGemini(texto)
            }
            override fun onError(error: Int) { estado.text = "No lo escuché bien, señor." }
            override fun onReadyForSpeech(p: Bundle?) { estado.text = "Lo escucho, señor..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer.startListening(intento)
    }

    private fun preguntarAGemini(pregunta: String) {
        val cuerpo = JSONObject().apply {
            put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", personalidad))))
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", pregunta)))))
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${BuildConfig.GEMINI_API_KEY}"
        val pedido = Request.Builder()
            .url(url)
            .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
            .build()

        Thread {
            try {
                val respuesta = cliente.newCall(pedido).execute().body?.string() ?: ""
                val texto = JSONObject(respuesta)
                    .getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text")
                runOnUiThread {
                    estado.text = texto
                    tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
                }
            } catch (e: Exception) {
                runOnUiThread { estado.text = "Tuve un problema de conexión, señor." }
            }
        }.start()
    }

    override fun onDestroy() {
        tts.shutdown()
        recognizer.destroy()
        super.onDestroy()
    }
}
