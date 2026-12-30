package com.rotationcontrol.app.data

import android.content.Context
import android.content.SharedPreferences
import android.view.Surface

class RotationPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var serviceEnabled: Boolean
        get() = prefs.getBoolean(KEY_SERVICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE_ENABLED, value).apply()

    var guardEnabled: Boolean
        get() = prefs.getBoolean(KEY_GUARD_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_GUARD_ENABLED, value).apply()

    var selectedMode: RotationMode
        get() = RotationMode.fromId(prefs.getString(KEY_SELECTED_MODE, RotationMode.AUTO_FULL.id))
        set(value) = prefs.edit().putString(KEY_SELECTED_MODE, value.id).apply()

    var lockedSurfaceRotation: Int
        get() = prefs.getInt(KEY_LOCKED_ROTATION, Surface.ROTATION_0)
        set(value) = prefs.edit().putInt(KEY_LOCKED_ROTATION, value).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean(KEY_START_ON_BOOT, true)
        set(value) = prefs.edit().putBoolean(KEY_START_ON_BOOT, value).apply()

    var syncSystemSettings: Boolean
        get() = prefs.getBoolean(KEY_SYNC_SYSTEM_SETTINGS, true)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_SYSTEM_SETTINGS, value).apply()

    var restoreSystemOnStop: Boolean
        get() = prefs.getBoolean(KEY_RESTORE_ON_STOP, true)
        set(value) = prefs.edit().putBoolean(KEY_RESTORE_ON_STOP, value).apply()

    var showNotificationControls: Boolean
        get() = prefs.getBoolean(KEY_SHOW_NOTIFICATION_CONTROLS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_NOTIFICATION_CONTROLS, value).apply()

    var showFloatingBubble: Boolean
        get() = prefs.getBoolean(KEY_SHOW_FLOATING_BUBBLE, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_FLOATING_BUBBLE, value).apply()

    var floatingBubbleX: Int
        get() = prefs.getInt(KEY_BUBBLE_X, -1)
        set(value) = prefs.edit().putInt(KEY_BUBBLE_X, value).apply()

    var floatingBubbleY: Int
        get() = prefs.getInt(KEY_BUBBLE_Y, -1)
        set(value) = prefs.edit().putInt(KEY_BUBBLE_Y, value).apply()

    var hasPromptedPermissionSetup: Boolean
        get() = prefs.getBoolean(KEY_HAS_PROMPTED_PERMISSION_SETUP, false)
        set(value) = prefs.edit().putBoolean(KEY_HAS_PROMPTED_PERMISSION_SETUP, value).apply()

    var hasSavedSystemState: Boolean
        get() = prefs.getBoolean(KEY_HAS_SAVED_SYSTEM_STATE, false)
        private set(value) = prefs.edit().putBoolean(KEY_HAS_SAVED_SYSTEM_STATE, value).apply()

    var savedSystemAutoRotate: Int
        get() = prefs.getInt(KEY_SAVED_AUTO_ROTATE, 1)
        private set(value) = prefs.edit().putInt(KEY_SAVED_AUTO_ROTATE, value).apply()

    var savedSystemUserRotation: Int
        get() = prefs.getInt(KEY_SAVED_USER_ROTATION, Surface.ROTATION_0)
        private set(value) = prefs.edit().putInt(KEY_SAVED_USER_ROTATION, value).apply()

    fun saveSystemStateIfNeeded(autoRotate: Int, userRotation: Int) {
        if (!hasSavedSystemState) {
            prefs.edit()
                .putBoolean(KEY_HAS_SAVED_SYSTEM_STATE, true)
                .putInt(KEY_SAVED_AUTO_ROTATE, autoRotate)
                .putInt(KEY_SAVED_USER_ROTATION, userRotation)
                .apply()
        }
    }

    fun clearSavedSystemState() {
        prefs.edit().putBoolean(KEY_HAS_SAVED_SYSTEM_STATE, false).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "rotation_control_prefs"
        const val KEY_SERVICE_ENABLED = "service_enabled"
        const val KEY_GUARD_ENABLED = "guard_enabled"
        const val KEY_SELECTED_MODE = "selected_mode"
        const val KEY_LOCKED_ROTATION = "locked_rotation"
        const val KEY_START_ON_BOOT = "start_on_boot"
        const val KEY_SYNC_SYSTEM_SETTINGS = "sync_system_settings"
        const val KEY_RESTORE_ON_STOP = "restore_on_stop"
        const val KEY_SHOW_NOTIFICATION_CONTROLS = "show_notification_controls"
        const val KEY_SHOW_FLOATING_BUBBLE = "show_floating_bubble"
        const val KEY_BUBBLE_X = "bubble_x"
        const val KEY_BUBBLE_Y = "bubble_y"
        private const val KEY_HAS_PROMPTED_PERMISSION_SETUP = "has_prompted_permission_setup"
        private const val KEY_HAS_SAVED_SYSTEM_STATE = "has_saved_system_state"
        private const val KEY_SAVED_AUTO_ROTATE = "saved_auto_rotate"
        private const val KEY_SAVED_USER_ROTATION = "saved_user_rotation"
    }
}
