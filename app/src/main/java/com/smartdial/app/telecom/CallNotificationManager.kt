package com.smartdial.app.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smartdial.app.CallActivity
import com.smartdial.app.MainActivity
import com.smartdial.app.R
import com.smartdial.app.data.photos.ContactPhotoCacheManager
import com.smartdial.app.domain.model.ActiveCallState
import com.smartdial.app.domain.model.CallPhase

/**
 * Manages the ongoing call notification shown in the Android notification panel
 * whenever a call is active (including when the user presses Home to leave the call screen).
 *
 * Provides quick-action buttons directly inside the notification:
 * - Speaker (toggle speakerphone)
 * - Mute (toggle microphone mute)
 * - End (disconnect / decline the call)
 */
object CallNotificationManager {

    const val NOTIFICATION_ID = 4201
    private const val CHANNEL_ONGOING = "smartdial_ongoing_call"

    const val ACTION_TOGGLE_SPEAKER = "com.smartdial.app.action.CALL_TOGGLE_SPEAKER"
    const val ACTION_TOGGLE_MUTE = "com.smartdial.app.action.CALL_TOGGLE_MUTE"
    const val ACTION_END_CALL = "com.smartdial.app.action.CALL_END"
    const val ACTION_ANSWER_CALL = "com.smartdial.app.action.CALL_ANSWER"

    private const val REQ_CONTENT = 100
    private const val REQ_SPEAKER = 101
    private const val REQ_MUTE = 102
    private const val REQ_END = 103
    private const val REQ_ANSWER = 104

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ONGOING) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ONGOING,
                    "Ongoing Calls",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Active call status with Speaker, Mute, and End controls"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun buildNotification(context: Context, state: ActiveCallState): Notification {
        ensureChannel(context)

        val openIntent = Intent(
            context,
            if (state.isSimulated) MainActivity::class.java else CallActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQ_CONTENT,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isIncoming = state.phase == CallPhase.INCOMING
        val isLive = state.phase == CallPhase.CONNECTED || state.phase == CallPhase.ON_HOLD

        val title = state.callerName.ifBlank { state.phoneNumber.ifBlank { "Active Call" } }
        val subtitle = buildString {
            when (state.phase) {
                CallPhase.INCOMING -> append(if (state.isSpamWarning) "Suspected Spam • Incoming call" else "Incoming call")
                CallPhase.ANSWERING, CallPhase.MORPHING, CallPhase.CONNECTING ->
                    append(if (state.isOutgoing) "Calling…" else "Connecting…")
                CallPhase.ON_HOLD -> append("On Hold")
                CallPhase.CONNECTED -> {
                    append("Ongoing call")
                    if (state.isSpeakerOn) append(" • Speaker")
                    if (state.isMuted) append(" • Muted")
                    if (state.isRecording) append(" • REC")
                }
                else -> append("Call ending…")
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notif_call)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText(state.label.takeIf { it.isNotBlank() && it != title })
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setColorized(false)
            .setContentIntent(contentPendingIntent)

        if (isLive) {
            builder.setUsesChronometer(true)
            builder.setWhen(System.currentTimeMillis() - state.durationSeconds * 1000L)
            builder.setShowWhen(true)
        } else {
            builder.setUsesChronometer(false)
            builder.setShowWhen(false)
        }

        loadLargeIcon(context, state)?.let { builder.setLargeIcon(it) }

        if (isIncoming) {
            builder.setFullScreenIntent(contentPendingIntent, true)
            builder.addAction(
                0,
                "Answer",
                actionPendingIntent(context, ACTION_ANSWER_CALL, REQ_ANSWER)
            )
            builder.addAction(
                0,
                "Decline",
                actionPendingIntent(context, ACTION_END_CALL, REQ_END)
            )
        } else {
            // Order requested by user: Speaker, Mute, and End buttons
            builder.addAction(
                0,
                if (state.isSpeakerOn) "Speaker On" else "Speaker",
                actionPendingIntent(context, ACTION_TOGGLE_SPEAKER, REQ_SPEAKER)
            )
            builder.addAction(
                0,
                if (state.isMuted) "Unmute" else "Mute",
                actionPendingIntent(context, ACTION_TOGGLE_MUTE, REQ_MUTE)
            )
            builder.addAction(
                0,
                "End",
                actionPendingIntent(context, ACTION_END_CALL, REQ_END)
            )
        }

        return builder.build()
    }

    fun showOrUpdate(
        context: Context,
        state: ActiveCallState,
        inCallService: SmartDialInCallService? = null
    ) {
        if (state.phase == CallPhase.IDLE || state.phase == CallPhase.ENDING) {
            cancel(context, inCallService)
            return
        }

        if (!canPostNotifications(context)) return

        val notification = buildNotification(context, state)

        if (inCallService != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    inCallService.startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                    )
                } else {
                    inCallService.startForeground(NOTIFICATION_ID, notification)
                }
            }.onFailure {
                runCatching {
                    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
                }
            }
        } else {
            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    fun cancel(context: Context, inCallService: SmartDialInCallService? = null) {
        if (inCallService != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    inCallService.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    inCallService.stopForeground(true)
                }
            }
        }
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    private fun actionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, CallNotificationActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun loadLargeIcon(context: Context, state: ActiveCallState): Bitmap? {
        return runCatching {
            val raw: Bitmap? = when {
                !state.photoCachePath.isNullOrBlank() -> BitmapFactory.decodeFile(state.photoCachePath)
                else -> ContactPhotoCacheManager.drawableForKey(state.avatarKey)?.let {
                    BitmapFactory.decodeResource(context.resources, it)
                }
            }
            raw?.let {
                val maxSide = 192
                if (it.width <= maxSide && it.height <= maxSide) it
                else {
                    val scale = maxSide.toFloat() / maxOf(it.width, it.height).toFloat()
                    Bitmap.createScaledBitmap(
                        it,
                        (it.width * scale).toInt().coerceAtLeast(1),
                        (it.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                }
            }
        }.getOrNull()
    }
}
