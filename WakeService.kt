CANAL_FONDO)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis activo")
            .setContentText(texto)
            .setContentIntent(pendienteAbrir)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Apagar", pendienteDetener)
            .setOngoing(true)
            .build()
    }

    private fun actualizarNotificacion(texto: String) {
        getSystemService(NotificationManager::class.java).notify(ID_FONDO, notificacionFondo(texto))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        activo = false
        manejador.removeCallbacksAndMessages(null)
        detenerEscucha()
        modelo?.close()
        try {
            unregisterReceiver(receptor)
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
