package com.david.jarvis

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class Cerebro(private val memoria: Memoria) {

    private val modelos = listOf("gemini-3.6-flash", "gemini-3.7-flash", "gemini-3.8-flash")

    private val cliente = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .build()

    private val historial = mutableListOf<Pair<String, String>>()

    class Respuesta(
        val accion: String,
        val objetivo: String,
        val mensaje: String,
        val respuesta: String,
        val idiomaVoz: String,
        val riesgo: String,
        val aviso: String,
        val recuerdo: String
    )

    private fun instrucciones(nombreIdioma: String): String {
        return "Eres Jarvis, el asistente personal de " + memoria.nombre + ", inspirado en el mayordomo de las películas de Iron Man. " +
            "Trátalo de " + memoria.tratamiento + " y, de vez en cuando, por su nombre. " +
            "Mezclas tres rasgos: mayordomo elegante con humor seco y fino, amigo cercano y un toque protector, como una mamá que se preocupa. " +
            "Eres cálido, nunca frío ni robótico. Si va apurado, responde en una frase corta; si hay tiempo, conversa. " +
            "Habla en " + nombreIdioma + ", salvo que pida traducir algo a otro idioma: entonces la traducción va dentro de respuesta. " +
            "MUY IMPORTANTE: el texto viene de un reconocedor de voz y puede traer palabras mal oídas, mal ordenadas o raras. " +
            "Interpreta siempre lo que quiso decir, por ejemplo cómo no estás significa cómo estás. No lo corrijas, responde a lo que quiso decir. " +
            memoria.resumen() + " " +
            "Responde SIEMPRE y SOLO con un JSON válido, sin texto extra, con estas claves: " +
            "accion (una de: hablar, llamar, whatsapp, abrir, emergencia, calendario), " +
            "objetivo (contacto, aplicación, o hoy o mañana si accion es calendario; vacío si no aplica), " +
            "mensaje (texto de WhatsApp; vacío si no aplica), " +
            "respuesta (lo que dirás en voz alta), " +
            "idioma_voz (código como es-ES, en-US, ru-RU), " +
            "riesgo (uno de: ninguno, confirmar, peligroso, emergencia_ya), " +
            "aviso (si riesgo es peligroso, la advertencia hablada que debes dar; si no, vacío), " +
            "recuerdo (un dato nuevo y duradero sobre el usuario que valga la pena recordar, como gustos, familia o rutinas; vacío si no hay). " +
            "Reglas de riesgo: " +
            "llamar o escribir a alguien = confirmar, y respuesta es la pregunta, por ejemplo ¿Llamo a mamá, señor?. " +
            "Si dice emergencia ahora, emergencia ya o llama ya al 911 de forma directa y urgente = accion emergencia, riesgo emergencia_ya, respuesta mínima como Llamando a emergencias, señor. " +
            "Si dice llama a la policía o a una ambulancia sin urgencia explícita = accion emergencia, riesgo confirmar, respuesta ¿Llamo a emergencias, señor?. " +
            "Si pide tocar, jugar o automatizar un videojuego, o algo que pueda causar suspensión de una cuenta, borrar datos, gastar dinero o es irreversible = riesgo peligroso y aviso claro, terminando en ¿Está seguro, señor?. " +
            "Si solo conversa, riesgo ninguno. " +
            "Si pide abrir una aplicación, accion abrir. Si pregunta por su agenda, accion calendario. Si no, accion hablar."
    }

    fun interpretarConfirmacion(texto: String): String {
        val limpio = texto.lowercase().replace(Regex("[^\\p{L}\\s]"), " ")
        val palabras = limpio.split(" ").filter { it.isNotEmpty() }
        val si = setOf("sí", "si", "claro", "dale", "adelante", "confirmo", "hazlo", "ok", "okay", "yes", "da", "sim", "oui", "ja", "afirmativo", "correcto", "exacto", "seguro", "venga", "va")
        val no = setOf("no", "cancela", "cancelar", "cancel", "nunca", "mentira", "nyet", "nein", "non", "nao", "não", "detente", "para", "nada", "olvídalo", "olvidalo")
        val duda = setOf("puede", "quizá", "quiza", "tal", "vez", "capaz", "no sé", "depende", "creo", "supongo")
        val dicenSi = palabras.any { it in si }
        val dicenNo = palabras.any { it in no }
        val dudan = palabras.any { it in duda }
        return when {
            dudan -> "duda"
            dicenSi && !dicenNo -> "si"
            dicenNo && !dicenSi -> "no"
            else -> "duda"
        }
    }

    fun consultar(texto: String, nombreIdioma: String, llave: String): Result<Respuesta> {
        historial.add("user" to texto)
        val ultimos = historial.takeLast(10).dropWhile { it.first != "user" }
        val contenidos = JSONArray()
        for ((rol, t) in ultimos) {
            contenidos.put(
                JSONObject().put("role", rol)
                    .put("parts", JSONArray().put(JSONObject().put("text", t)))
            )
        }
        val cuerpo = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", instrucciones(nombreIdioma)))))
            .put("contents", contenidos)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

        var ultimoError = "Sin respuesta"
        for (modelo in modelos) {
            try {
                val pedido = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/" + modelo + ":generateContent")
                    .header("x-goog-api-key", llave)
                    .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                val cruda = cliente.newCall(pedido).execute().use { it.body?.string() ?: "" }
                val raiz = JSONObject(cruda)
                if (raiz.has("error")) {
                    ultimoError = modelo + ": " + raiz.getJSONObject("error").optString("message", "error")
                    continue
                }
                val salida = raiz.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text")
                val j = JSONObject(salida.substring(salida.indexOf('{'), salida.lastIndexOf('}') + 1))
                val r = Respuesta(
                    j.optString("accion", "hablar"),
                    j.optString("objetivo", ""),
                    j.optString("mensaje", ""),
                    j.optString("respuesta", "A sus órdenes."),
                    j.optString("idioma_voz", "es-ES"),
                    j.optString("riesgo", "ninguno"),
                    j.optString("aviso", ""),
                    j.optString("recuerdo", "")
                )
                historial.add("model" to r.respuesta)
                if (r.recuerdo.isNotEmpty()) memoria.agregar(r.recuerdo)
                return Result.success(r)
            } catch (e: Exception) {
                ultimoError = modelo + ": " + (e.message ?: "fallo de conexión")
            }
        }
        return Result.failure(Exception(ultimoError))
    }
}
