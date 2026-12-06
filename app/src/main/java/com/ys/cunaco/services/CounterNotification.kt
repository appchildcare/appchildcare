package com.ys.cunaco.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yas.cunaco.R
import com.yas.cunaco.ui.main.MainActivity

// import your own: R, MainActivity

/**
 * Ongoing notification with a native chronometer. The system draws and updates the
 * time by itself, so no service or foreground permission is needed.
 * Each counter uses its own notification id, so both can run at the same time.
 */
object CounterNotification {
    const val ID_LACTATION = 1001
    const val ID_NAP = 1002
    const val ID_CONTRACTION = 1003

    private const val CHANNEL_ID = "counter_timer"

    @SuppressLint("MissingPermission") // permission is checked below
    fun show(context: Context, startTimeMs: Long, notificationId: Int, title: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return // the timer works without the notification

        createChannel(context)

        val openApp = PendingIntent.getActivity(
            context,
            notificationId, // distinct request code per counter
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.icono_app_gota) // ideally a monochrome status-bar icon
            .setContentTitle(title)
            .setUsesChronometer(true)
            .setWhen(startTimeMs)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun cancel(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Temporizador",
            NotificationManager.IMPORTANCE_LOW // silent
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
