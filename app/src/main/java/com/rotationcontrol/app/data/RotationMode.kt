package com.rotationcontrol.app.data

import android.content.pm.ActivityInfo
import android.view.Surface
import com.rotationcontrol.app.R

/**
 * Supported screen rotation modes modeled after Screen Rotation Control,
 * including full 4-way auto-rotation and forced reverse portrait (180°).
 */
enum class RotationMode(
    val id: String,
    val titleRes: Int,
    val subtitleRes: Int,
    val shortLabelRes: Int,
    val iconRes: Int,
    val activityOrientation: Int,
    val usesSensorAutoRotate: Boolean,
    val fixedSurfaceRotation: Int?,
    val previewDegrees: Float
) {
    AUTO_FULL(
        id = "auto_full",
        titleRes = R.string.mode_auto_full,
        subtitleRes = R.string.mode_auto_full_desc,
        shortLabelRes = R.string.mode_auto_full_short,
        iconRes = R.drawable.ic_mode_auto_full,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR,
        usesSensorAutoRotate = true,
        fixedSurfaceRotation = null,
        previewDegrees = 0f
    ),
    LOCKED(
        id = "locked",
        titleRes = R.string.mode_locked,
        subtitleRes = R.string.mode_locked_desc,
        shortLabelRes = R.string.mode_locked_short,
        iconRes = R.drawable.ic_mode_locked,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED,
        usesSensorAutoRotate = false,
        fixedSurfaceRotation = null,
        previewDegrees = 0f
    ),
    PORTRAIT(
        id = "portrait",
        titleRes = R.string.mode_portrait,
        subtitleRes = R.string.mode_portrait_desc,
        shortLabelRes = R.string.mode_portrait_short,
        iconRes = R.drawable.ic_mode_portrait,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
        usesSensorAutoRotate = false,
        fixedSurfaceRotation = Surface.ROTATION_0,
        previewDegrees = 0f
    ),
    REVERSE_PORTRAIT(
        id = "reverse_portrait",
        titleRes = R.string.mode_reverse_portrait,
        subtitleRes = R.string.mode_reverse_portrait_desc,
        shortLabelRes = R.string.mode_reverse_portrait_short,
        iconRes = R.drawable.ic_mode_reverse_portrait,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
        usesSensorAutoRotate = false,
        fixedSurfaceRotation = Surface.ROTATION_180,
        previewDegrees = 180f
    ),
    SENSOR_PORTRAIT(
        id = "sensor_portrait",
        titleRes = R.string.mode_sensor_portrait,
        subtitleRes = R.string.mode_sensor_portrait_desc,
        shortLabelRes = R.string.mode_sensor_portrait_short,
        iconRes = R.drawable.ic_mode_sensor_portrait,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
        usesSensorAutoRotate = true,
        fixedSurfaceRotation = null,
        previewDegrees = 0f
    ),
    LANDSCAPE(
        id = "landscape",
        titleRes = R.string.mode_landscape,
        subtitleRes = R.string.mode_landscape_desc,
        shortLabelRes = R.string.mode_landscape_short,
        iconRes = R.drawable.ic_mode_landscape,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
        usesSensorAutoRotate = false,
        fixedSurfaceRotation = Surface.ROTATION_90,
        previewDegrees = 90f
    ),
    REVERSE_LANDSCAPE(
        id = "reverse_landscape",
        titleRes = R.string.mode_reverse_landscape,
        subtitleRes = R.string.mode_reverse_landscape_desc,
        shortLabelRes = R.string.mode_reverse_landscape_short,
        iconRes = R.drawable.ic_mode_reverse_landscape,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
        usesSensorAutoRotate = false,
        fixedSurfaceRotation = Surface.ROTATION_270,
        previewDegrees = 270f
    ),
    SENSOR_LANDSCAPE(
        id = "sensor_landscape",
        titleRes = R.string.mode_sensor_landscape,
        subtitleRes = R.string.mode_sensor_landscape_desc,
        shortLabelRes = R.string.mode_sensor_landscape_short,
        iconRes = R.drawable.ic_mode_sensor_landscape,
        activityOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
        usesSensorAutoRotate = true,
        fixedSurfaceRotation = null,
        previewDegrees = 90f
    );

    /**
     * Resolves the exact ActivityInfo orientation constant to pass to WindowManager.LayoutParams.
     * For LOCKED mode, uses the captured surface rotation so the screen freezes strictly
     * at the exact direction (including 180° reverse portrait) when Guard is active.
     */
    fun resolveActivityOrientation(lockedSurfaceRotation: Int): Int {
        return if (this == LOCKED) {
            when (lockedSurfaceRotation) {
                Surface.ROTATION_0 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                Surface.ROTATION_90 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                Surface.ROTATION_180 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                Surface.ROTATION_270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            }
        } else {
            activityOrientation
        }
    }

    /**
     * Resolves the target Surface.ROTATION_* constant for Settings.System.USER_ROTATION,
     * or null when the mode relies on sensor auto-rotation.
     */
    fun resolveTargetSurfaceRotation(lockedSurfaceRotation: Int): Int? {
        return if (this == LOCKED) lockedSurfaceRotation else fixedSurfaceRotation
    }

    companion object {
        fun fromId(id: String?): RotationMode {
            return entries.firstOrNull { it.id == id } ?: AUTO_FULL
        }

        fun degreesForSurfaceRotation(rotation: Int): Float {
            return when (rotation) {
                Surface.ROTATION_90 -> 90f
                Surface.ROTATION_180 -> 180f
                Surface.ROTATION_270 -> 270f
                else -> 0f
            }
        }

        fun labelForSurfaceRotation(rotation: Int): String {
            return when (rotation) {
                Surface.ROTATION_0 -> "0° Portrait"
                Surface.ROTATION_90 -> "90° Landscape"
                Surface.ROTATION_180 -> "180° Reverse Portrait"
                Surface.ROTATION_270 -> "270° Reverse Landscape"
                else -> "0° Portrait"
            }
        }
    }
}
