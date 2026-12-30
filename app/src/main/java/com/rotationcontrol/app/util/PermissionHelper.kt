package com.rotationcontrol.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object PermissionHelper {

    enum class PermissionStep {
        NOTIFICATIONS,
        OVERLAY,
        WRITE_SETTINGS,
        BATTERY
    }

    /**
     * Returns missing permissions in optimal user-prompt order:
     * in-app runtime dialog first, then required overlay toggle, then companion toggles.
     */
    fun getMissingSteps(
        hasNotifications: Boolean,
        canDrawOverlays: Boolean,
        canWriteSettings: Boolean,
        ignoringBattery: Boolean,
        needsRuntimeNotificationPrompt: Boolean
    ): List<PermissionStep> = buildList {
        if (needsRuntimeNotificationPrompt && !hasNotifications) add(PermissionStep.NOTIFICATIONS)
        if (!canDrawOverlays) add(PermissionStep.OVERLAY)
        if (!canWriteSettings) add(PermissionStep.WRITE_SETTINGS)
        if (!ignoringBattery) add(PermissionStep.BATTERY)
    }

    fun getMissingSteps(context: Context): List<PermissionStep> {
        return getMissingSteps(
            hasNotifications = hasNotificationPermission(context),
            canDrawOverlays = canDrawOverlays(context),
            canWriteSettings = canWriteSettings(context),
            ignoringBattery = isIgnoringBatteryOptimizations(context),
            needsRuntimeNotificationPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
    }

    fun hasAllPermissions(context: Context): Boolean = getMissingSteps(context).isEmpty()

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun canWriteSettings(context: Context): Boolean {
        return Settings.System.canWrite(context)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startSafe(context, intent) {
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openWriteSettingsPermission(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startSafe(context, intent) {
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafe(context, intent) {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(activity: Activity) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${activity.packageName}")
        }
        startSafe(activity, intent) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    }

    private fun startSafe(context: Context, intent: Intent, fallback: () -> Intent) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(fallback())
            } catch (_: Exception) {
                // Ignore if device firmware lacks this settings activity.
            }
        }
    }
}
