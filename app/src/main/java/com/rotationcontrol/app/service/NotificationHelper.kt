package com.rotationcontrol.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rotationcontrol.app.R
import com.rotationcontrol.app.data.RotationMode
import com.rotationcontrol.app.ui.MainActivity

object NotificationHelper {

    const val CHANNEL_ID = "rotation_control_channel"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(
        context: Context,
        currentMode: RotationMode,
        guardEnabled: Boolean,
        showControls: Boolean,
        overlayActive: Boolean
    ): Notification {
        ensureChannel(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            pendingIntentFlags()
        )

        val modeTitle = context.getString(currentMode.titleRes)
        val statusText = when {
            overlayActive && guardEnabled -> "$modeTitle • Guard ON"
            guardEnabled -> "$modeTitle • Overlay permission needed"
            else -> "$modeTitle • Guard OFF"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_rotate)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (showControls) {
            val collapsed = buildCollapsedRemoteViews(context, currentMode, guardEnabled)
            val expanded = buildExpandedRemoteViews(context, currentMode, guardEnabled, statusText)
            builder
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsed)
                .setCustomBigContentView(expanded)
        } else {
            builder.addAction(
                R.drawable.ic_power_stop,
                context.getString(R.string.action_stop),
                servicePendingIntent(context, RotationService.ACTION_STOP, requestCode = 99)
            )
        }

        return builder.build()
    }

    private fun buildCollapsedRemoteViews(
        context: Context,
        currentMode: RotationMode,
        guardEnabled: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_controls_collapsed)

        val activeIcon = ContextCompat.getColor(context, R.color.white)
        val idleIcon = ContextCompat.getColor(context, R.color.notif_icon_idle)

        // Guard toggle
        views.setImageViewResource(
            R.id.notif_btn_guard,
            if (guardEnabled) R.drawable.ic_guard_on else R.drawable.ic_guard_off
        )
        views.setInt(
            R.id.notif_btn_guard,
            "setBackgroundResource",
            if (guardEnabled) R.drawable.bg_notif_btn_guard_active else R.drawable.bg_notif_btn_idle
        )
        views.setInt(R.id.notif_btn_guard, "setColorFilter", if (guardEnabled) activeIcon else idleIcon)
        views.setOnClickPendingIntent(
            R.id.notif_btn_guard,
            servicePendingIntent(context, RotationService.ACTION_TOGGLE_GUARD, requestCode = 10)
        )

        // 5 core orientation buttons (including Reverse Portrait!)
        val modeBindings = listOf(
            Triple(R.id.notif_btn_auto, RotationMode.AUTO_FULL, 11),
            Triple(R.id.notif_btn_portrait, RotationMode.PORTRAIT, 12),
            Triple(R.id.notif_btn_reverse_portrait, RotationMode.REVERSE_PORTRAIT, 13),
            Triple(R.id.notif_btn_landscape, RotationMode.LANDSCAPE, 14),
            Triple(R.id.notif_btn_reverse_landscape, RotationMode.REVERSE_LANDSCAPE, 15)
        )

        modeBindings.forEach { (id, mode, reqCode) ->
            val isActive = currentMode == mode
            views.setInt(
                id,
                "setBackgroundResource",
                if (isActive) R.drawable.bg_notif_btn_active else R.drawable.bg_notif_btn_idle
            )
            views.setInt(id, "setColorFilter", if (isActive) activeIcon else idleIcon)
            views.setOnClickPendingIntent(
                id,
                modePendingIntent(context, mode, reqCode)
            )
        }

        // Stop button
        views.setInt(R.id.notif_btn_stop, "setColorFilter", ContextCompat.getColor(context, R.color.status_error))
        views.setOnClickPendingIntent(
            R.id.notif_btn_stop,
            servicePendingIntent(context, RotationService.ACTION_STOP, requestCode = 16)
        )

        return views
    }

    private fun buildExpandedRemoteViews(
        context: Context,
        currentMode: RotationMode,
        guardEnabled: Boolean,
        statusText: String
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_controls_expanded)
        views.setTextViewText(R.id.notif_expanded_status, statusText)

        val activeIcon = ContextCompat.getColor(context, R.color.white)
        val idleIcon = ContextCompat.getColor(context, R.color.notif_icon_idle)

        // Guard pill
        views.setViewVisibility(R.id.notif_exp_guard_chip, View.VISIBLE)
        views.setTextViewText(
            R.id.notif_exp_guard_chip,
            if (guardEnabled) context.getString(R.string.guard_on_short) else context.getString(R.string.guard_off_short)
        )
        views.setInt(
            R.id.notif_exp_guard_chip,
            "setBackgroundResource",
            if (guardEnabled) R.drawable.bg_notif_btn_guard_active else R.drawable.bg_notif_btn_idle
        )
        views.setTextColor(
            R.id.notif_exp_guard_chip,
            if (guardEnabled) activeIcon else idleIcon
        )
        views.setOnClickPendingIntent(
            R.id.notif_exp_guard_chip,
            servicePendingIntent(context, RotationService.ACTION_TOGGLE_GUARD, requestCode = 20)
        )

        views.setOnClickPendingIntent(
            R.id.notif_exp_stop_chip,
            servicePendingIntent(context, RotationService.ACTION_STOP, requestCode = 21)
        )

        val modeBindings = listOf(
            Triple(R.id.notif_exp_auto, RotationMode.AUTO_FULL, 31),
            Triple(R.id.notif_exp_lock, RotationMode.LOCKED, 32),
            Triple(R.id.notif_exp_portrait, RotationMode.PORTRAIT, 33),
            Triple(R.id.notif_exp_reverse_portrait, RotationMode.REVERSE_PORTRAIT, 34),
            Triple(R.id.notif_exp_sensor_portrait, RotationMode.SENSOR_PORTRAIT, 35),
            Triple(R.id.notif_exp_landscape, RotationMode.LANDSCAPE, 36),
            Triple(R.id.notif_exp_reverse_landscape, RotationMode.REVERSE_LANDSCAPE, 37),
            Triple(R.id.notif_exp_sensor_landscape, RotationMode.SENSOR_LANDSCAPE, 38)
        )

        modeBindings.forEach { (id, mode, reqCode) ->
            val isActive = currentMode == mode
            views.setInt(
                id,
                "setBackgroundResource",
                if (isActive) R.drawable.bg_notif_btn_active else R.drawable.bg_notif_btn_idle
            )
            views.setInt(id, "setColorFilter", if (isActive) activeIcon else idleIcon)
            views.setOnClickPendingIntent(id, modePendingIntent(context, mode, reqCode))
        }

        return views
    }

    private fun modePendingIntent(
        context: Context,
        mode: RotationMode,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, RotationService::class.java).apply {
            action = RotationService.ACTION_SET_MODE
            putExtra(RotationService.EXTRA_MODE, mode.id)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, requestCode, intent, pendingIntentFlags())
        } else {
            PendingIntent.getService(context, requestCode, intent, pendingIntentFlags())
        }
    }

    private fun servicePendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, RotationService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(context, requestCode, intent, pendingIntentFlags())
    }

    private fun pendingIntentFlags(): Int {
        return PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
