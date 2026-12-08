package com.david.jarvis

import android.content.Context
import org.json.JSONArray

class Memoria(contexto: Context) {

    private val prefs = contexto.getSharedPreferences("jarvis_memoria", Context.MODE_PRIVATE)

    var nombre: String
        get() = prefs.getString("nombre", "David") ?: "David"
        set(valor) { prefs.edit().putString("nombre", valor).apply() }

    var tratamiento: String
        get() = prefs.getString("tratamiento", "señor") ?: "señor"
        set(valor) { prefs.edit().putString("tratamiento", valor).apply() }

    fun recuerdos(): List<String> {
        val texto = prefs.getString("recuerdos", "[]") ?: "[]"
        val arreglo = JSONArray(texto)
        val lista = mutableListOf<String>()
        for (i in 0 until arreglo.length()) lista.add(arreglo.getString(i))
        return lista
    }

    fun agregar(recuerdo: String) {
        val limpio = recuerdo.trim()
        if (limpio.isEmpty()) return
        val lista = recuerdos().toMutableList()
        if (lista.contains(limpio)) return
        lista.add(limpio)
        while (lista.size > 60) lista.removeAt(0)
        prefs.edit().putString("recuerdos", JSONArray(lista).toString()).apply()
    }

    fun olvidar(indice: Int) {
        val lista = recuerdos().toMutableList()
        if (indice in lista.indices) {
            lista.removeAt(indice)
            prefs.edit().putString("recuerdos", JSONArray(lista).toString()).apply()
        }
    }

    fun resumen(): String {
        val lista = recuerdos()
        if (lista.isEmpty()) return "Todavía no sabes nada especial del señor."
        return "Cosas que sabes del señor: " + lista.joinToString("; ") + "."
    }
}
