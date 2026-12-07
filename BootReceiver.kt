package com.david.jarvis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("jarvis_inicio", "Inicio de Jarvis", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val abrir = Intent(context, MainActivity::class.java)
        abrir.putExtra("activar", true)
        val pendiente = PendingIntent.getActivity(
            context, 5, abrir, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val aviso = NotificationCompat.Builder(context, "jarvis_inicio")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis")
            .setContentText("Buenos días, señor. Toque aquí para activarme.")
            .setContentIntent(pendiente)
            .setAutoCancel(true)
            .build()
        nm.notify(9, aviso)
    }
}
