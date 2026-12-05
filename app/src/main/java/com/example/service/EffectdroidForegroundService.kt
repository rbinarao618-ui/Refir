package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.EffectdroidCoordinator

/**
 * MediaPlayback foreground service providing an always-accessible notification toggle
 * (Enable/Bypass FX & Next Preset) while the user listens to music or podcasts in other apps.
 */
class EffectdroidForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "effectdroid_fx_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START_OR_SYNC = "com.example.effectdroid.START_OR_SYNC"
        const val ACTION_TOGGLE_MASTER = "com.example.effectdroid.TOGGLE_MASTER"
        const val ACTION_NEXT_PRESET = "com.example.effectdroid.NEXT_PRESET"

        fun syncNotification(context: Context) {
            val coordinator = EffectdroidCoordinator.getInstance(context)
            if (!coordinator.effectState.value.persistentToggleNotification) return
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(context, mgr)
            mgr.notify(NOTIFICATION_ID, buildNotification(context))
        }

        private fun ensureChannel(context: Context, mgr: NotificationManager) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val existing = mgr.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.notification_channel_name),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = context.getString(R.string.notification_channel_desc)
                        setShowBadge(false)
                    }
                    mgr.createNotificationChannel(channel)
                }
            }
        }

        fun buildNotification(context: Context): Notification {
            val coordinator = EffectdroidCoordinator.getInstance(context)
            val state = coordinator.effectState.value

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                1,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val toggleIntent = Intent(context, EffectdroidForegroundService::class.java).apply {
                action = ACTION_TOGGLE_MASTER
            }
            val togglePending = PendingIntent.getService(
                context,
                2,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val presetIntent = Intent(context, EffectdroidForegroundService::class.java).apply {
                action = ACTION_NEXT_PRESET
            }
            val presetPending = PendingIntent.getService(
                context,
                3,
                presetIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (state.masterEnabled) {
                context.getString(R.string.notification_title_active)
            } else {
                context.getString(R.string.notification_title_bypassed)
            }
            val toggleLabel = if (state.masterEnabled) {
                context.getString(R.string.notification_action_toggle_off)
            } else {
                context.getString(R.string.notification_action_toggle_on)
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_qs_fx_tile)
                .setContentTitle(title)
                .setContentText(state.activeSummary())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openPending)
                .addAction(0, toggleLabel, togglePending)
                .addAction(0, context.getString(R.string.notification_action_next_preset), presetPending)
                .build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(this, mgr)

        val coordinator = EffectdroidCoordinator.getInstance(this)
        when (intent?.action) {
            ACTION_TOGGLE_MASTER -> coordinator.toggleMasterEnabled()
            ACTION_NEXT_PRESET -> coordinator.cycleNextPreset()
        }

        val notification = buildNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }
}
