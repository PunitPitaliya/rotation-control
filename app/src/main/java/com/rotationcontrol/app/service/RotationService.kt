package com.rotationcontrol.app.service

import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rotationcontrol.app.data.RotationMode
import com.rotationcontrol.app.data.RotationPrefs
import com.rotationcontrol.app.util.PermissionHelper
import com.rotationcontrol.app.util.SystemRotationHelper

class RotationService : Service() {

    private lateinit var prefs: RotationPrefs
    private lateinit var overlayController: OverlayController
    private var isForegroundStarted = false

    override fun onCreate() {
        super.onCreate()
        prefs = RotationPrefs(this)
        overlayController = OverlayController(
            context = this,
            prefs = prefs,
            onModeSelected = { mode -> applyMode(mode) },
            onGuardToggled = { toggleGuard() }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRotationService()
                return START_NOT_STICKY
            }

            ACTION_SET_MODE -> {
                val modeId = intent.getStringExtra(EXTRA_MODE)
                val mode = RotationMode.fromId(modeId)
                if (mode == RotationMode.LOCKED) {
                    prefs.lockedSurfaceRotation = SystemRotationHelper.getCurrentSurfaceRotation(this)
                }
                prefs.selectedMode = mode
                prefs.serviceEnabled = true
            }

            ACTION_TOGGLE_GUARD -> {
                prefs.guardEnabled = !prefs.guardEnabled
                prefs.serviceEnabled = true
            }

            ACTION_TOGGLE_BUBBLE -> {
                prefs.showFloatingBubble = intent.getBooleanExtra(EXTRA_BUBBLE_ENABLED, prefs.showFloatingBubble)
            }

            ACTION_START -> {
                prefs.serviceEnabled = true
            }

            ACTION_REFRESH, null -> {
                if (!prefs.serviceEnabled) {
                    stopRotationService()
                    return START_NOT_STICKY
                }
            }
        }

        // Save system rotation state once before overriding so Stop can restore it.
        if (PermissionHelper.canWriteSettings(this)) {
            prefs.saveSystemStateIfNeeded(
                autoRotate = SystemRotationHelper.getSystemAutoRotate(this),
                userRotation = SystemRotationHelper.getSystemUserRotation(this)
            )
        }

        applyCurrentState()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (prefs.serviceEnabled && prefs.showFloatingBubble) {
            overlayController.clampBubblePosition()
        }
    }

    override fun onDestroy() {
        overlayController.removeAll()
        requestTileUpdate(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun applyMode(mode: RotationMode) {
        if (mode == RotationMode.LOCKED) {
            prefs.lockedSurfaceRotation = SystemRotationHelper.getCurrentSurfaceRotation(this)
        }
        prefs.selectedMode = mode
        prefs.serviceEnabled = true
        applyCurrentState()
    }

    private fun toggleGuard() {
        prefs.guardEnabled = !prefs.guardEnabled
        applyCurrentState()
    }

    private fun applyCurrentState() {
        val mode = prefs.selectedMode
        val guardEnabled = prefs.guardEnabled
        val lockedRotation = prefs.lockedSurfaceRotation

        if (prefs.syncSystemSettings) {
            SystemRotationHelper.applySystemSettings(this, mode, lockedRotation)
        }

        val overlayActive = overlayController.applyOrientationOverlay(
            enabled = guardEnabled,
            mode = mode,
            lockedSurfaceRotation = lockedRotation
        )

        overlayController.updateFloatingBubble(
            show = prefs.showFloatingBubble,
            currentMode = mode,
            guardEnabled = guardEnabled
        )

        val notification = NotificationHelper.buildNotification(
            context = this,
            currentMode = mode,
            guardEnabled = guardEnabled,
            showControls = prefs.showNotificationControls,
            overlayActive = overlayActive
        )

        if (!isForegroundStarted) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            try {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.NOTIFICATION_ID,
                    notification,
                    fgsType
                )
                isForegroundStarted = true
            } catch (_: Exception) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NotificationHelper.NOTIFICATION_ID, notification)
            }
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NotificationHelper.NOTIFICATION_ID, notification)
        }

        requestTileUpdate(this)
    }

    private fun stopRotationService() {
        prefs.serviceEnabled = false
        overlayController.removeAll()

        if (prefs.restoreSystemOnStop && prefs.hasSavedSystemState) {
            SystemRotationHelper.restoreSystemSettings(
                context = this,
                autoRotate = prefs.savedSystemAutoRotate,
                userRotation = prefs.savedSystemUserRotation
            )
            prefs.clearSavedSystemState()
        }

        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NotificationHelper.NOTIFICATION_ID)
        isForegroundStarted = false
        requestTileUpdate(this)
        stopSelf()
    }

    companion object {
        const val ACTION_START = "com.rotationcontrol.app.action.START"
        const val ACTION_STOP = "com.rotationcontrol.app.action.STOP"
        const val ACTION_SET_MODE = "com.rotationcontrol.app.action.SET_MODE"
        const val ACTION_TOGGLE_GUARD = "com.rotationcontrol.app.action.TOGGLE_GUARD"
        const val ACTION_TOGGLE_BUBBLE = "com.rotationcontrol.app.action.TOGGLE_BUBBLE"
        const val ACTION_REFRESH = "com.rotationcontrol.app.action.REFRESH"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_BUBBLE_ENABLED = "extra_bubble_enabled"

        fun start(context: Context) {
            sendAction(context, ACTION_START)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RotationService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                RotationPrefs(context).serviceEnabled = false
                requestTileUpdate(context)
            }
        }

        fun setMode(context: Context, mode: RotationMode) {
            val intent = Intent(context, RotationService::class.java).apply {
                action = ACTION_SET_MODE
                putExtra(EXTRA_MODE, mode.id)
            }
            startForegroundSafe(context, intent)
        }

        fun toggleGuard(context: Context) {
            sendAction(context, ACTION_TOGGLE_GUARD)
        }

        fun setBubbleEnabled(context: Context, enabled: Boolean) {
            val prefs = RotationPrefs(context)
            prefs.showFloatingBubble = enabled
            if (!prefs.serviceEnabled) return
            val intent = Intent(context, RotationService::class.java).apply {
                action = ACTION_TOGGLE_BUBBLE
                putExtra(EXTRA_BUBBLE_ENABLED, enabled)
            }
            startForegroundSafe(context, intent)
        }

        fun refreshIfRunning(context: Context) {
            if (!RotationPrefs(context).serviceEnabled) return
            sendAction(context, ACTION_REFRESH)
        }

        private fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RotationService::class.java).apply {
                this.action = action
            }
            startForegroundSafe(context, intent)
        }

        private fun startForegroundSafe(context: Context, intent: Intent) {
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                } catch (_: Exception) {
                }
            }
        }

        fun requestTileUpdate(context: Context) {
            try {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, RotationTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }
}
