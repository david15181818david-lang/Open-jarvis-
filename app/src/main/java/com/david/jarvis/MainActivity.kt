package com.david.jarvis

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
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
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private val MODELOS = listOf("gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.6-flash")
    private val NUMERO_EMERGENCIA = "911"

    private val SI = setOf("sí", "si", "claro", "dale", "adelante", "confirmo", "hazlo", "ok", "okay",
        "yes", "da", "sim", "oui", "ja", "afirmativo", "correcto", "exacto")
    private val NO = setOf("no", "cancela", "cancelar", "cancel", "nunca", "mentira", "nyet", "nein",
        "non", "não", "nao", "detente", "para")

    private val nombresIdiomas = listOf("Español", "English", "Русский", "Português", "Français", "Italiano", "Deutsch")
    private val codigosIdiomas = listOf("es-ES", "en-US", "ru-RU", "pt-BR", "fr-FR", "it-IT", "de-DE")
    private var idioma = "es-ES"

    private lateinit var tts: TextToSpeech
    private var ttsListo = false
    private var reconocedor: SpeechRecognizer? = null
    private lateinit var estado: TextView
    private lateinit var registro: TextView
    private lateinit var desplazador: ScrollView
    private lateinit var orbe: View
    private var animador: ValueAnimator? = null

    private val cliente = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private val historial = mutableListOf<Pair<String, String>>()

    private class Accion(val tipo: String, val objetivo: String, val mensaje: String)
    private var pendiente: Accion? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construirPantalla()
        tts = TextToSpeech(this, this)
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS
            ),
            1
        )
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun construirPantalla() {
        val raiz = LinearLayout(this)
        raiz.orientation = LinearLayout.VERTICAL
        raiz.gravity = Gravity.CENTER_HORIZONTAL
        raiz.setBackgroundColor(Color.parseColor("#05080F"))
        raiz.setPadding(dp(20), dp(40), dp(20), dp(24))

        val titulo = TextView(this)
        titulo.text = "J.A.R.V.I.S."
        titulo.setTextColor(Color.parseColor("#4FC3F7"))
        titulo.textSize = 26f
        titulo.typeface = Typeface.MONOSPACE
        titulo.letterSpacing = 0.3f
        titulo.gravity = Gravity.CENTER
        raiz.addView(titulo)

        val selector = Spinner(this)
        val adaptador = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, nombresIdiomas) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val t = super.getView(position, convertView, parent) as TextView
                t.setTextColor(Color.WHITE)
                return t
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val t = super.getDropDownView(position, convertView, parent) as TextView
                t.setTextColor(Color.WHITE)
                t.setBackgroundColor(Color.parseColor("#0B1624"))
                return t
            }
        }
        adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        selector.adapter = adaptador
        val pos = codigosIdiomas.indexOfFirst { it.startsWith(Locale.getDefault().language) }.coerceAtLeast(0)
        idioma = codigosIdiomas[pos]
        selector.setSelection(pos)
        selector.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, position: Int, id: Long) {
                idioma = codigosIdiomas[position]
                if (ttsListo) aplicarVoz()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        raiz.addView(selector)

        orbe = View(this)
        val tam = dp(150)
        val parametros = LinearLayout.LayoutParams(tam, tam)
        parametros.topMargin = dp(32)
        parametros.bottomMargin = dp(24)
        orbe.layoutParams = parametros
        colorOrbe("#4FC3F7")
        raiz.addView(orbe)
        animador = ValueAnimator.ofFloat(1f, 1.12f).apply {
            duration = 900
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val valor = it.animatedValue as Float
                orbe.scaleX = valor
                orbe.scaleY = valor
            }
            start()
        }

        estado = TextView(this)
        estado.setTextColor(Color.parseColor("#CFE8F7"))
        estado.textSize = 16f
        estado.gravity = Gravity.CENTER
        estado.text = "Jarvis a su servicio, señor."
        raiz.addView(estado)

        desplazador = ScrollView(this)
        desplazador.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        registro = TextView(this)
        registro.setTextColor(Color.parseColor("#9FB8C9"))
        registro.textSize = 15f
        registro.setPadding(dp(8), dp(12), dp(8), dp(8))
        desplazador.addView(registro)
        raiz.addView(desplazador)

        val boton = Button(this)
        boton.text = "Hablar con Jarvis"
        boton.setTextColor(Color.WHITE)
        val fondo = GradientDrawable()
        fondo.cornerRadius = dp(28).toFloat()
        fondo.setColor(Color.parseColor("#0277BD"))
        boton.background = fondo
        boton.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))
        boton.setOnClickListener { escuchar() }
        raiz.addView(boton)

        setContentView(raiz)
    }

    private fun colorOrbe(hex: String) {
        val forma = GradientDrawable()
        forma.shape = GradientDrawable.OVAL
        forma.setColor(Color.parseColor("#0B2233"))
        forma.setStroke(dp(4), Color.parseColor(hex))
        orbe.background = forma
    }

    private fun reposo(mensaje: String) {
        colorOrbe("#4FC3F7")
        estado.text = mensaje
    }

    private fun agregar(quien: String, texto: String) {
        registro.append("$quien: $texto\n\n")
        desplazador.post { desplazador.fullScroll(View.FOCUS_DOWN) }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            estado.text = "No pude iniciar la voz, señor."
            return
        }
        ttsListo = true
        aplicarVoz()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                runOnUiThread { colorOrbe("#FF7043") }
            }
            override fun onDone(id: String?) {
                runOnUiThread {
                    colorOrbe("#4FC3F7")
                    if (id == "escuchar") escuchar()
                }
            }
            override fun onError(id: String?) {
                runOnUiThread { colorOrbe("#4FC3F7") }
            }
        })
    }

    private fun aplicarVoz() {
        val loc = Locale.forLanguageTag(idioma)
        tts.language = loc
        tts.setPitch(0.7f)
        tts.setSpeechRate(0.95f)
        val hombre = tts.voices?.firstOrNull {
            it.locale.language == loc.language &&
                it.name.contains("male", true) && !it.name.contains("female", true)
        }
        if (hombre != null) tts.voice = hombre
    }

    private fun hablar(texto: String, luegoEscuchar: Boolean, tag: String = idioma) {
        agregar("Jarvis", texto)
        estado.text = "Jarvis habla..."
        if (ttsListo) {
            tts.language = Locale.forLanguageTag(tag)
            tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, if (luegoEscuchar) "escuchar" else "decir")
        } else if (luegoEscuchar) {
            escuchar()
        }
    }

    private fun escuchar() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            estado.text = "Necesito permiso del micrófono, señor."
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            estado.text = "Este teléfono no tiene reconocimiento de voz disponible."
            return
        }
        val rec = reconocedor ?: SpeechRecognizer.createSpeechRecognizer(this).also { reconocedor = it }
        val intento = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intento.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intento.putExtra(RecognizerIntent.EXTRA_LANGUAGE, idioma)

        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(resultados: Bundle?) {
                val texto = resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (texto == null) {
                    reposo("No lo escuché bien, señor.")
                    return
                }
                procesar(texto)
            }
            override fun onError(error: Int) {
                reposo("No lo escuché bien, señor. (código de voz $error)")
            }
            override fun onReadyForSpeech(p: Bundle?) {
                colorOrbe("#66BB6A")
                estado.text = "Lo escucho, señor..."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        rec.startListening(intento)
    }

    private fun procesar(texto: String) {
        agregar("Usted", texto)
        val p = pendiente
        if (p != null) {
            pendiente = null
            val palabras = texto.lowercase().split(' ', ',', '.', '!', '?').filter { it.isNotEmpty() }
            val afirmativo = palabras.any { it in SI }
            val negativo = palabras.any { it in NO }
            if (afirmativo && !negativo) {
                ejecutar(p)
            } else {
                hablar("Entendido, señor, cancelado.", false)
            }
            return
        }
        colorOrbe("#FFCA28")
        estado.text = "Pensando..."
        consultar(texto)
    }

    private fun instrucciones(): String {
        val nombreIdioma = nombresIdiomas[codigosIdiomas.indexOf(idioma).coerceAtLeast(0)]
        return "Eres Jarvis, el asistente personal de David, inspirado en el mayordomo de las películas de Iron Man. " +
            "Trátalo siempre de señor y, de vez en cuando, por su nombre, David. " +
            "Mezclas tres rasgos: mayordomo elegante con humor fino, amigo cercano y un toque protector, como una mamá que se preocupa. " +
            "Eres cálido, nunca frío ni robótico. Si el señor parece apurado, responde en una frase corta; si hay tiempo, conversa. " +
            "Habla en $nombreIdioma, salvo que el señor pida traducir algo a otro idioma: entonces la traducción va dentro de respuesta. " +
            "Responde SIEMPRE y SOLO con un JSON válido, sin texto extra, con estas claves: " +
            "accion (una de: hablar, llamar, whatsapp, abrir, emergencia), " +
            "objetivo (nombre del contacto o de la aplicación; vacío si no aplica), " +
            "mensaje (texto a enviar por WhatsApp; vacío si no aplica), " +
            "respuesta (lo que dirás en voz alta), " +
            "idioma_voz (código del idioma de la respuesta, por ejemplo es-ES, en-US, ru-RU). " +
            "Reglas: si pide llamar a alguien, accion llamar y respuesta es la pregunta de confirmación, por ejemplo ¿Llamo a mamá, señor?. " +
            "Si pide escribir por WhatsApp, accion whatsapp y respuesta confirma el mensaje antes de enviarlo. " +
            "Si pide llamar a la policía, una ambulancia, bomberos o al 911, accion emergencia y respuesta mínima: ¿Llamo a emergencias, señor?. " +
            "Si pide abrir una aplicación, accion abrir. En cualquier otro caso, accion hablar."
    }

    private fun consultar(texto: String) {
        if (BuildConfig.GEMINI_API_KEY.isEmpty()) {
            reposo("Falta la llave de Gemini (secreto GEMINI_API_KEY en GitHub).")
            return
        }
        historial.add("user" to texto)
        val ultimos = historial.takeLast(12).dropWhile { it.first != "user" }
        val contenidos = JSONArray()
        for ((rol, t) in ultimos) {
            contenidos.put(
                JSONObject().put("role", rol)
                    .put("parts", JSONArray().put(JSONObject().put("text", t)))
            )
        }
        val cuerpo = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", instrucciones()))))
            .put("contents", contenidos)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

        Thread {
            var ultimoError = "Sin respuesta"
            for (modelo in MODELOS) {
                try {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent"
                    val pedido = Request.Builder()
                        .url(url)
                        .header("x-goog-api-key", BuildConfig.GEMINI_API_KEY)
                        .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    val cruda = cliente.newCall(pedido).execute().use { it.body?.string() ?: "" }
                    val raizJson = JSONObject(cruda)
                    if (raizJson.has("error")) {
                        val e = raizJson.getJSONObject("error")
                        ultimoError = modelo + ": " + e.optString("message", "error")
                        if (e.optInt("code", 0) == 404) continue
                        break
                    }
                    val salida = raizJson.getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts")
                        .getJSONObject(0).getString("text")
                    val ini = salida.indexOf('{')
                    val fin = salida.lastIndexOf('}')
                    val j = JSONObject(salida.substring(ini, fin + 1))
                    runOnUiThread { manejar(j) }
                    return@Thread
                } catch (e: Exception) {
                    ultimoError = modelo + ": " + e.message
                    break
                }
            }
            runOnUiThread {
                reposo("Tuve un problema, señor.")
                agregar("Jarvis", "Problema técnico: $ultimoError")
            }
        }.start()
    }

    private fun manejar(j: JSONObject) {
        val tipo = j.optString("accion", "hablar")
        val objetivo = j.optString("objetivo", "")
        val mensaje = j.optString("mensaje", "")
        val respuesta = j.optString("respuesta", "A sus órdenes, señor.")
        val tag = j.optString("idioma_voz", idioma)
        historial.add("model" to respuesta)
        when (tipo) {
            "llamar", "whatsapp", "emergencia" -> {
                pendiente = Accion(tipo, objetivo, mensaje)
                hablar(respuesta, true, tag)
            }
            "abrir" -> {
                hablar(respuesta, false, tag)
                if (!abrirApp(objetivo)) {
                    agregar("Jarvis", "No encontré la aplicación $objetivo en su teléfono.")
                }
            }
            else -> hablar(respuesta, false, tag)
        }
    }

    private fun ejecutar(p: Accion) {
        when (p.tipo) {
            "emergencia" -> llamarNumero(NUMERO_EMERGENCIA)
            "llamar" -> {
                val numero = numeroDe(p.objetivo)
                if (numero == null) hablar("No encontré ese contacto, señor.", false) else llamarNumero(numero)
            }
            "whatsapp" -> {
                val numero = numeroDe(p.objetivo)
                if (numero == null) hablar("No encontré ese contacto, señor.", false) else abrirWhatsApp(numero, p.mensaje)
            }
        }
    }
    private fun numeroDe(objetivo: String): String? {
        val limpio = objetivo.filter { it.isDigit() || it == '+' }
        val solo = objetivo.all { it.isDigit() || it == ' ' || it == '+' || it == '-' }
        if (solo && limpio.length >= 3) return limpio
        return buscarContacto(objetivo)
    }

    private fun buscarContacto(nombre: String): String? {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED) return null
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + nombre + "%"),
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getString(0).filter { c -> c.isDigit() || c == '+' }
            }
        }
        return null
    }

    private fun llamarNumero(numero: String) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), 2)
            hablar("Necesito permiso para llamar, señor. Concédalo y repita la orden.", false)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + numero)))
        } catch (e: Exception) {
            reposo("No pude llamar: " + e.message)
        }
    }

    private fun abrirWhatsApp(numero: String, mensaje: String) {
        var limpio = numero.filter { it.isDigit() }
        if (limpio.startsWith("0")) limpio = "58" + limpio.drop(1)
        val url = "https://wa.me/" + limpio + "?text=" + Uri.encode(mensaje)
        hablar("Listo, señor. Toque enviar en WhatsApp.", false)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            reposo("No pude abrir WhatsApp: " + e.message)
        }
    }

    private fun abrirApp(nombre: String): Boolean {
        val lanzador = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(lanzador, 0)
        val buscado = nombre.lowercase()
        val encontrada = apps.firstOrNull {
            it.loadLabel(packageManager).toString().lowercase().contains(buscado)
        } ?: return false
        val intento = packageManager.getLaunchIntentForPackage(encontrada.activityInfo.packageName) ?: return false
        startActivity(intento)
        return true
    }

    override fun onDestroy() {
        animador?.cancel()
        tts.shutdown()
        reconocedor?.destroy()
        super.onDestroy()
    }
}
