package com.david.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class OrbePuntos(contexto: Context) : View(contexto) {

    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    private var colorActual = Color.parseColor("#4FC3F7")
    private var fase = 0f
    private var intensidad = 1f

    fun poner(hex: String) {
        colorActual = Color.parseColor(hex)
        invalidate()
    }

    fun fuerza(valor: Float) {
        intensidad = valor
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radio = minOf(width, height) / 2f - 12f
        fase += 0.012f
        val pulso = 1f + 0.04f * sin(fase * 6f) * intensidad

        pincel.color = colorActual
        val anillos = listOf(1.0f to 48, 0.84f to 40, 0.68f to 32, 0.52f to 24, 0.36f to 16, 0.2f to 8)
        for ((indice, par) in anillos.withIndex()) {
            val escala = par.first
            val cantidad = par.second
            val giro = if (indice % 2 == 0) fase else -fase
            for (i in 0 until cantidad) {
                val angulo = (2.0 * PI * i / cantidad) + giro
                val r = radio * escala * pulso
                val x = cx + (r * cos(angulo)).toFloat()
                val y = cy + (r * sin(angulo)).toFloat()
                pincel.alpha = if (indice == 0) 255 else (230 - indice * 25)
                canvas.drawCircle(x, y, if (indice == 0) 4.5f else 3.5f, pincel)
            }
        }
        pincel.alpha = 255
        canvas.drawCircle(cx, cy, 4f, pincel)
        postInvalidateOnAnimation()
    }
}
