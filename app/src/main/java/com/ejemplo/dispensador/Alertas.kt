package com.ejemplo.dispensador

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Alertas locales: sólo se generan a partir de eventos observados por la app abierta. */
class Alertas(private val context: Context) {
    companion object {
        const val CRITICAS = "blendiot_criticas"
        const val AVISOS = "blendiot_avisos"
    }

    fun configurar() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val audio = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        val sonido = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        manager.createNotificationChannels(listOf(
            NotificationChannel(CRITICAS, "Alarmas del dispensador", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pérdida de conexión, cancelación y rechazos críticos"
                enableVibration(true)
                setSound(sonido, audio)
            },
            NotificationChannel(AVISOS, "Avisos de preparación", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Finalización de la bebida y otros avisos"
                setSound(sonido, audio)
            }
        ))
    }

    fun habilitadas(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun notificar(titulo: String, mensaje: String, critica: Boolean) {
        if (!habilitadas()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val aviso = NotificationCompat.Builder(context, if (critica) CRITICAS else AVISOS)
            .setSmallIcon(if (critica) android.R.drawable.ic_dialog_alert else android.R.drawable.ic_dialog_info)
            .setContentTitle(titulo)
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(if (critica) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            // Un ID por categoría limita acumulaciones; no se solicita ninguna orden al dispositivo.
            NotificationManagerCompat.from(context).notify(if (critica) 202 else 201, aviso)
        } catch (_: SecurityException) {
            // La autorización puede revocarse entre la comprobación y notify; sigue visible el aviso en pantalla.
        }
    }
}
