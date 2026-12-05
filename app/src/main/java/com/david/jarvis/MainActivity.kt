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
