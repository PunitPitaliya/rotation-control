package com.rotationcontrol.app.util

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.Surface
import android.view.WindowManager
import com.rotationcontrol.app.data.RotationMode

object SystemRotationHelper {

    fun getCurrentSurfaceRotation(context: Context): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                @Suppress("UNNECESSARY_SAFE_CALL")
                val display = context.display
                display?.rotation ?: fallbackDisplayRotation(context)
            } else {
                fallbackDisplayRotation(context)
            }
        } catch (_: Exception) {
            fallbackDisplayRotation(context)
        }
    }

    @Suppress("DEPRECATION")
    private fun fallbackDisplayRotation(context: Context): Int {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return wm.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }

    fun getSystemAutoRotate(context: Context): Int {
        return try {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1
            )
        } catch (_: Exception) {
            1
        }
    }

    fun getSystemUserRotation(context: Context): Int {
        return try {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.USER_ROTATION,
                Surface.ROTATION_0
            )
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }

    /**
     * Synchronizes system rotation settings when WRITE_SETTINGS permission is granted.
     * Note: Android's default auto-rotate still ignores 180° on many phones, so the
     * overlay window in OverlayController is what truly forces reverse portrait across apps.
     */
    fun applySystemSettings(
        context: Context,
        mode: RotationMode,
        lockedSurfaceRotation: Int
    ): Boolean {
        if (!PermissionHelper.canWriteSettings(context)) return false
        return try {
            val cr = context.contentResolver
            if (mode.usesSensorAutoRotate) {
                Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1)
            } else {
                val targetRotation = mode.resolveTargetSurfaceRotation(lockedSurfaceRotation)
                    ?: Surface.ROTATION_0
                Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0)
                Settings.System.putInt(cr, Settings.System.USER_ROTATION, targetRotation)
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun restoreSystemSettings(context: Context, autoRotate: Int, userRotation: Int): Boolean {
        if (!PermissionHelper.canWriteSettings(context)) return false
        return try {
            val cr = context.contentResolver
            Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, autoRotate)
            Settings.System.putInt(cr, Settings.System.USER_ROTATION, userRotation)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Converts raw OrientationEventListener degrees (0..359) into the nearest
     * canonical display orientation label for live sensor diagnostics.
     */
    fun describeSensorAngle(degrees: Int): String {
        if (degrees == -1) return "Flat / unknown"
        return when (degrees) {
            in 315..359, in 0..44 -> "${degrees}° (Portrait)"
            in 45..134 -> "${degrees}° (Reverse Landscape)"
            in 135..224 -> "${degrees}° (Reverse Portrait)"
            else -> "${degrees}° (Landscape)"
        }
    }
}
