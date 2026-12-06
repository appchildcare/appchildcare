package com.yas.cunaco.workers

import android.Manifest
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
import androidx.work.Worker
import androidx.work.WorkerParameters

class MedicineNotificationWorker(
    context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    companion object {
        const val CHANNEL_ID = "medicine_reminder_channel"
    }

    override fun doWork(): Result {
        val medicineId = inputData.getString("medicineId")
            ?: return Result.failure()

        val medicineName = inputData.getString("medicineName")
            ?: return Result.failure()

        val timeToTake = inputData.getString("timeToTake")
            ?: return Result.failure()

        createNotificationChannel()
        showNotification(medicineId, medicineName, timeToTake)

        return Result.success()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Medicine Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for medicine intake reminders"
                enableVibration(true)
                enableLights(true)
            }

            val notificationManager =
                applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
                        as NotificationManager

            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showNotification(
        medicineId: String,
        medicineName: String,
        timeToTake: String
    ) {
        // Android 13+ requires notification permission.
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)

        val pendingIntent = launchIntent?.let { intent ->
            intent.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP

                putExtra("medicineId", medicineId)
            }

            PendingIntent.getActivity(
                applicationContext,
                medicineId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification = NotificationCompat.Builder(
            applicationContext,
            CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Hora de tomar medicina")
            .setContentText("$medicineName - $timeToTake")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Es hora de tomar $medicineName. Hora programada: $timeToTake")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVibrate(longArrayOf(0, 500, 250, 500))
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify(medicineId.hashCode(), notification)
    }
}
