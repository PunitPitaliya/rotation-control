package com.rotationcontrol.app

import android.content.pm.ActivityInfo
import android.view.Surface
import com.rotationcontrol.app.data.RotationMode
import com.rotationcontrol.app.util.PermissionHelper
import com.rotationcontrol.app.util.PermissionHelper.PermissionStep
import com.rotationcontrol.app.util.SystemRotationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RotationModeTest {

    @Test
    fun autoFullUsesFullSensorAndEnablesAutoRotate() {
        val mode = RotationMode.AUTO_FULL
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, mode.resolveActivityOrientation(Surface.ROTATION_0))
        assertTrue(mode.usesSensorAutoRotate)
        assertNull(mode.resolveTargetSurfaceRotation(Surface.ROTATION_0))
    }

    @Test
    fun reversePortraitMapsTo180DegreesAndRotation180() {
        val mode = RotationMode.REVERSE_PORTRAIT
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
            mode.resolveActivityOrientation(Surface.ROTATION_0)
        )
        assertFalse(mode.usesSensorAutoRotate)
        assertEquals(Surface.ROTATION_180, mode.resolveTargetSurfaceRotation(Surface.ROTATION_0))
        assertEquals(180f, mode.previewDegrees, 0.001f)
    }

    @Test
    fun lockedModePreservesCapturedSurfaceRotationIncludingReversePortrait() {
        val mode = RotationMode.LOCKED
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            mode.resolveActivityOrientation(Surface.ROTATION_0)
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            mode.resolveActivityOrientation(Surface.ROTATION_90)
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
            mode.resolveActivityOrientation(Surface.ROTATION_180)
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            mode.resolveActivityOrientation(Surface.ROTATION_270)
        )
        assertEquals(Surface.ROTATION_180, mode.resolveTargetSurfaceRotation(Surface.ROTATION_180))
    }

    @Test
    fun fromIdRoundTripsAllModesAndFallsBackToAutoFull() {
        RotationMode.entries.forEach { mode ->
            assertEquals(mode, RotationMode.fromId(mode.id))
        }
        assertEquals(RotationMode.AUTO_FULL, RotationMode.fromId("unknown_mode"))
        assertEquals(RotationMode.AUTO_FULL, RotationMode.fromId(null))
    }

    @Test
    fun sensorAnglesDescribeAllFourDirections() {
        assertEquals("0° (Portrait)", SystemRotationHelper.describeSensorAngle(0))
        assertEquals("350° (Portrait)", SystemRotationHelper.describeSensorAngle(350))
        assertEquals("90° (Reverse Landscape)", SystemRotationHelper.describeSensorAngle(90))
        assertEquals("180° (Reverse Portrait)", SystemRotationHelper.describeSensorAngle(180))
        assertEquals("270° (Landscape)", SystemRotationHelper.describeSensorAngle(270))
        assertEquals("Flat / unknown", SystemRotationHelper.describeSensorAngle(-1))
    }

    @Test
    fun missingPermissionQueueOrdersRuntimeDialogFirstAndSkipsGranted() {
        val allMissing = PermissionHelper.getMissingSteps(
            hasNotifications = false,
            canDrawOverlays = false,
            canWriteSettings = false,
            ignoringBattery = false,
            needsRuntimeNotificationPrompt = true
        )
        assertEquals(
            listOf(
                PermissionStep.NOTIFICATIONS,
                PermissionStep.OVERLAY,
                PermissionStep.WRITE_SETTINGS,
                PermissionStep.BATTERY
            ),
            allMissing
        )

        val partialPreAndroid13 = PermissionHelper.getMissingSteps(
            hasNotifications = false,
            canDrawOverlays = true,
            canWriteSettings = false,
            ignoringBattery = true,
            needsRuntimeNotificationPrompt = false
        )
        assertEquals(listOf(PermissionStep.WRITE_SETTINGS), partialPreAndroid13)

        val noneMissing = PermissionHelper.getMissingSteps(
            hasNotifications = true,
            canDrawOverlays = true,
            canWriteSettings = true,
            ignoringBattery = true,
            needsRuntimeNotificationPrompt = true
        )
        assertTrue(noneMissing.isEmpty())
    }
}
