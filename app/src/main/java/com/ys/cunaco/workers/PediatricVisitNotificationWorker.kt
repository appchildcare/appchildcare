package com.yas.cunaco.workers

import android.Manifest
import android.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.yas.cunaco.ui.main.MainActivity


class PediatricVisitNotificationWorker(
    context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    companion object {
        const val CHANNEL_ID = "pediatrician_visit_reminder_channel"
        const val KEY_VISIT_ID = "visitId"
        const val KEY_NEXT_VISIT = "nextVisit"
    }

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    override fun doWork(): Result {
        val visitId = inputData.getString(KEY_VISIT_ID)
            ?: return Result.failure()

        val nextVisit = inputData.getString(KEY_NEXT_VISIT)
            ?: return Result.failure()

        return try {
            createNotificationChannel()
            showNotification(visitId, nextVisit)
            Result.success()
        } catch (e: Exception) {
            Result.failure()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pediatric Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for upcoming pediatrician visits"
                enableVibration(true)
                enableLights(true)
            }

            val notificationManager =
                applicationContext.getSystemService(
                    Context.NOTIFICATION_SERVICE
                ) as NotificationManager

            notificationManager.createNotificationChannel(channel)
        }
    }

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    private fun showNotification(
        visitId: String,
        nextVisit: String
    ) {
        val intent = Intent(
            applicationContext,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP

            putExtra(KEY_VISIT_ID, visitId)
        }

        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            visitId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(
            applicationContext,
            CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_notification_overlay)
            .setContentTitle("Próxima visita al pediatra")
            .setContentText("Tu próxima cita es: $nextVisit")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Recuerda que tienes una próxima visita al pediatra programada para: $nextVisit")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVibrate(longArrayOf(0, 500, 250, 500))
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify(visitId.hashCode(), notification)
    }
}
