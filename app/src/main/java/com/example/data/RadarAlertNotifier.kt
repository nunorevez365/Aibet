package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.quant.SportMode

/**
 * Fires immediate high-priority Android local notifications when a watched (marked) match
 * triggers a Live or Pre-Live Radar opportunity across Football, Basketball, or Tennis.
 * Tapping the notification opens the app directly onto that match's Matriz Quant & Betclic checker.
 */
class RadarAlertNotifier(private val context: Context) {

    private val appContext = context.applicationContext

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Radar Live & Pré-Live",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alertas imediatos de oportunidades Live e Pré-Live nos 7 desportos Betclic."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 220, 120, 260)
                }
                val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.createNotificationChannel(channel)
            }.onFailure {
                Log.w(TAG, "Failed to create radar notification channel: ${it.message}")
            }
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sendRadarAlert(
        title: String,
        body: String,
        sport: SportMode,
        matchId: String,
        alertKey: String
    ) {
        if (!hasNotificationPermission()) return
        ensureChannel()
        try {
            val tapIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_ALERT_SPORT, sport.name)
                putExtra(EXTRA_ALERT_MATCH_ID, matchId)
            }
            val reqCode = (alertKey.hashCode() and 0x7FFFFFFF)
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                reqCode,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(appContext).notify(reqCode, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission rejected: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to post radar notification: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "RadarAlertNotifier"
        const val CHANNEL_ID = "betquant_radar_alerts_v1"
        const val EXTRA_ALERT_SPORT = "extra_alert_sport"
        const val EXTRA_ALERT_MATCH_ID = "extra_alert_match_id"
    }
}
