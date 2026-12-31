package com.rotationcontrol.app.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.view.OrientationEventListener
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rotationcontrol.app.R
import com.rotationcontrol.app.data.RotationMode
import com.rotationcontrol.app.data.RotationPrefs
import com.rotationcontrol.app.databinding.ActivityMainBinding
import com.rotationcontrol.app.databinding.ItemRotationModeBinding
import com.rotationcontrol.app.service.RotationService
import com.rotationcontrol.app.service.RotationTileService
import com.rotationcontrol.app.util.PermissionHelper
import com.rotationcontrol.app.util.PermissionHelper.PermissionStep
import com.rotationcontrol.app.util.SystemRotationHelper

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: RotationPrefs
    private lateinit var modeCards: Map<RotationMode, ItemRotationModeBinding>

    private var orientationListener: OrientationEventListener? = null
    private var suppressSwitchCallbacks = false
    private var lastSensorLabelUpdate = 0L

    // Guided sequential permission setup state
    private var isRunningPermissionSetup = false
    private var waitingForSettingsReturn = false
    private var autoStartServiceAfterSetup = false
    private val attemptedSteps = mutableSetOf<PermissionStep>()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread { renderState() }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        renderPermissions()
        if (granted) {
            RotationService.refreshIfRunning(this)
        }
        if (isRunningPermissionSetup) {
            binding.root.post { advancePermissionSetup() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(
                left = insets.left,
                top = insets.top,
                right = insets.right,
                bottom = insets.bottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.root)

        prefs = RotationPrefs(this)
        modeCards = mapOf(
            RotationMode.AUTO_FULL to binding.cardAutoFull,
            RotationMode.LOCKED to binding.cardLocked,
            RotationMode.PORTRAIT to binding.cardPortrait,
            RotationMode.REVERSE_PORTRAIT to binding.cardReversePortrait,
            RotationMode.LANDSCAPE to binding.cardLandscape,
            RotationMode.REVERSE_LANDSCAPE to binding.cardReverseLandscape,
            RotationMode.SENSOR_PORTRAIT to binding.cardSensorPortrait,
            RotationMode.SENSOR_LANDSCAPE to binding.cardSensorLandscape
        )

        setupModeCards()
        setupListeners()
        setupSensorDiagnostics()
        renderPermissions()
        renderState()
        maybeShowFirstLaunchPermissionPrompt()
    }

    override fun onResume() {
        super.onResume()
        prefs.registerListener(prefsListener)
        renderPermissions()
        renderState()
        updateDisplayRotationLabel()
        orientationListener?.enable()

        if (isRunningPermissionSetup && waitingForSettingsReturn) {
            waitingForSettingsReturn = false
            binding.root.post { advancePermissionSetup() }
        }
    }

    override fun onPause() {
        prefs.unregisterListener(prefsListener)
        orientationListener?.disable()
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ViewCompat.requestApplyInsets(binding.root)
        updateDisplayRotationLabel()
        renderState()
    }

    private fun setupModeCards() {
        modeCards.forEach { (mode, cardBinding) ->
            cardBinding.modeIcon.setImageResource(mode.iconRes)
            cardBinding.modeTitle.setText(mode.titleRes)
            cardBinding.modeSubtitle.setText(mode.subtitleRes)
            cardBinding.modeCard.setOnClickListener {
                selectMode(mode)
            }
        }
    }

    private fun setupListeners() {
        binding.masterSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            if (isChecked) {
                if (!PermissionHelper.canDrawOverlays(this)) {
                    startPermissionSetupFlow(autoStartAfter = true)
                    return@setOnCheckedChangeListener
                }
                RotationService.start(this)
            } else {
                RotationService.stop(this)
            }
            renderState()
        }

        binding.guardChipBtn.setOnClickListener {
            val newGuard = !prefs.guardEnabled
            prefs.guardEnabled = newGuard
            if (prefs.serviceEnabled) {
                RotationService.refreshIfRunning(this)
            }
            renderState()
        }

        binding.switchGuard.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.guardEnabled = isChecked
            if (prefs.serviceEnabled) {
                RotationService.refreshIfRunning(this)
            }
            renderState()
        }

        binding.switchNotifControls.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.showNotificationControls = isChecked
            RotationService.refreshIfRunning(this)
        }

        binding.switchFloatingBubble.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            if (isChecked && !PermissionHelper.canDrawOverlays(this)) {
                Toast.makeText(
                    this,
                    "Allow \"Display over other apps\" to show the floating bubble",
                    Toast.LENGTH_SHORT
                ).show()
                PermissionHelper.openOverlayPermissionSettings(this)
                suppressSwitchCallbacks = true
                binding.switchFloatingBubble.isChecked = false
                suppressSwitchCallbacks = false
                return@setOnCheckedChangeListener
            }
            RotationService.setBubbleEnabled(this, isChecked)
        }

        binding.switchBoot.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.startOnBoot = isChecked
        }

        binding.switchSyncSystem.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.syncSystemSettings = isChecked
            if (isChecked && !PermissionHelper.canWriteSettings(this)) {
                PermissionHelper.openWriteSettingsPermission(this)
            }
            RotationService.refreshIfRunning(this)
        }

        binding.switchRestoreOnStop.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.restoreSystemOnStop = isChecked
        }

        // Permission buttons
        binding.btnPermOverlay.setOnClickListener {
            PermissionHelper.openOverlayPermissionSettings(this)
        }
        binding.btnPermWrite.setOnClickListener {
            PermissionHelper.openWriteSettingsPermission(this)
        }
        binding.btnPermNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PermissionHelper.openNotificationSettings(this)
            }
        }
        binding.btnPermBattery.setOnClickListener {
            PermissionHelper.requestIgnoreBatteryOptimizations(this)
        }
        binding.btnEnableAllPerms.setOnClickListener {
            startPermissionSetupFlow(autoStartAfter = prefs.serviceEnabled)
        }

        // Quick Settings tile request (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            binding.btnAddQsTile.visibility = View.VISIBLE
            binding.btnAddQsTile.setOnClickListener {
                requestAddQuickSettingsTile()
            }
        } else {
            binding.btnAddQsTile.visibility = View.GONE
        }

        // Quick test actions
        binding.btnTestReverse.setOnClickListener {
            selectMode(RotationMode.REVERSE_PORTRAIT)
        }
        binding.btnResetAuto.setOnClickListener {
            selectMode(RotationMode.AUTO_FULL)
        }
    }

    private fun maybeShowFirstLaunchPermissionPrompt() {
        if (prefs.hasPromptedPermissionSetup) return
        val missing = PermissionHelper.getMissingSteps(this)
        if (missing.isEmpty()) {
            prefs.hasPromptedPermissionSetup = true
            return
        }
        prefs.hasPromptedPermissionSetup = true
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.perm_setup_title)
            .setMessage(R.string.perm_setup_message)
            .setCancelable(true)
            .setPositiveButton(R.string.perm_setup_start) { _, _ ->
                startPermissionSetupFlow(autoStartAfter = true)
            }
            .setNegativeButton(R.string.perm_setup_later, null)
            .show()
    }

    private fun startPermissionSetupFlow(autoStartAfter: Boolean) {
        val missing = PermissionHelper.getMissingSteps(this)
        if (missing.isEmpty()) {
            Toast.makeText(this, R.string.perm_setup_done_all, Toast.LENGTH_SHORT).show()
            if (autoStartAfter) {
                RotationService.start(this)
            }
            return
        }
        isRunningPermissionSetup = true
        waitingForSettingsReturn = false
        autoStartServiceAfterSetup = autoStartAfter
        attemptedSteps.clear()
        advancePermissionSetup()
    }

    private fun advancePermissionSetup() {
        if (!isRunningPermissionSetup) return
        val nextStep = PermissionHelper.getMissingSteps(this)
            .firstOrNull { it !in attemptedSteps }

        if (nextStep == null) {
            isRunningPermissionSetup = false
            waitingForSettingsReturn = false
            val allGranted = PermissionHelper.hasAllPermissions(this)
            Toast.makeText(
                this,
                if (allGranted) R.string.perm_setup_done_all else R.string.perm_setup_done_partial,
                Toast.LENGTH_LONG
            ).show()
            if (autoStartServiceAfterSetup &&
                (PermissionHelper.canDrawOverlays(this) || PermissionHelper.canWriteSettings(this))
            ) {
                RotationService.start(this)
            }
            autoStartServiceAfterSetup = false
            renderPermissions()
            renderState()
            return
        }

        attemptedSteps.add(nextStep)
        when (nextStep) {
            PermissionStep.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    advancePermissionSetup()
                }
            }

            PermissionStep.OVERLAY -> {
                Toast.makeText(
                    this,
                    "Enable \"Display over other apps\" then press Back",
                    Toast.LENGTH_SHORT
                ).show()
                waitingForSettingsReturn = true
                PermissionHelper.openOverlayPermissionSettings(this)
            }

            PermissionStep.WRITE_SETTINGS -> {
                Toast.makeText(
                    this,
                    "Enable \"Modify system settings\" then press Back",
                    Toast.LENGTH_SHORT
                ).show()
                waitingForSettingsReturn = true
                PermissionHelper.openWriteSettingsPermission(this)
            }

            PermissionStep.BATTERY -> {
                waitingForSettingsReturn = true
                PermissionHelper.requestIgnoreBatteryOptimizations(this)
            }
        }
    }

    private fun selectMode(mode: RotationMode) {
        if (mode == RotationMode.LOCKED) {
            prefs.lockedSurfaceRotation = SystemRotationHelper.getCurrentSurfaceRotation(this)
        }
        prefs.selectedMode = mode
        if (!PermissionHelper.canDrawOverlays(this)) {
            startPermissionSetupFlow(autoStartAfter = true)
            renderState()
            return
        }
        prefs.serviceEnabled = true
        RotationService.setMode(this, mode)
        renderState()
    }

    private fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = getSystemService(StatusBarManager::class.java)
            statusBarManager?.requestAddTileService(
                ComponentName(this, RotationTileService::class.java),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_tile_rotate),
                mainExecutor
            ) { resultCode ->
                val message = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "Quick Settings tile added"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "Quick Settings tile is already added"
                    else -> "You can add \"Rotation\" from your Quick Settings edit menu"
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupSensorDiagnostics() {
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                val now = System.currentTimeMillis()
                if (now - lastSensorLabelUpdate < 180L) return
                lastSensorLabelUpdate = now
                binding.tvSensorAngle.text =
                    "Physical sensor: ${SystemRotationHelper.describeSensorAngle(orientation)}"
            }
        }
    }

    private fun updateDisplayRotationLabel() {
        val current = SystemRotationHelper.getCurrentSurfaceRotation(this)
        binding.tvDisplayRotation.text =
            "Display: ${RotationMode.labelForSurfaceRotation(current)}"
    }

    private fun renderPermissions() {
        val overlayOk = PermissionHelper.canDrawOverlays(this)
        val writeOk = PermissionHelper.canWriteSettings(this)
        val notifOk = PermissionHelper.hasNotificationPermission(this)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(this)

        stylePermissionButton(binding.btnPermOverlay, overlayOk)
        stylePermissionButton(binding.btnPermWrite, writeOk)
        stylePermissionButton(binding.btnPermNotif, notifOk)
        stylePermissionButton(binding.btnPermBattery, batteryOk)

        val showNotifRow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || !notifOk
        binding.rowPermNotif.visibility = if (showNotifRow) View.VISIBLE else View.GONE
        binding.dividerNotifPerm.visibility = if (showNotifRow) View.VISIBLE else View.GONE

        val missingAny = PermissionHelper.getMissingSteps(this).isNotEmpty()
        binding.btnEnableAllPerms.visibility = if (missingAny) View.VISIBLE else View.GONE
    }

    private fun stylePermissionButton(
        button: com.google.android.material.button.MaterialButton,
        granted: Boolean
    ) {
        if (granted) {
            button.setText(R.string.btn_granted)
            button.setIconResource(R.drawable.ic_check)
            button.iconSize = (14 * resources.displayMetrics.density).toInt()
            button.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.guard_active_container)
            )
            button.setTextColor(ContextCompat.getColor(this, R.color.guard_on_container))
            button.iconTint = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.guard_on_container)
            )
        } else {
            button.setText(R.string.btn_grant)
            button.icon = null
            button.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.status_warning_container)
            )
            button.setTextColor(ContextCompat.getColor(this, R.color.status_warning_text))
        }
    }

    private fun renderState() {
        val serviceEnabled = prefs.serviceEnabled
        val guardEnabled = prefs.guardEnabled
        val selectedMode = prefs.selectedMode

        suppressSwitchCallbacks = true
        binding.masterSwitch.isChecked = serviceEnabled
        binding.switchGuard.isChecked = guardEnabled
        binding.switchNotifControls.isChecked = prefs.showNotificationControls
        binding.switchFloatingBubble.isChecked = prefs.showFloatingBubble
        binding.switchBoot.isChecked = prefs.startOnBoot
        binding.switchSyncSystem.isChecked = prefs.syncSystemSettings
        binding.switchRestoreOnStop.isChecked = prefs.restoreSystemOnStop
        suppressSwitchCallbacks = false

        // Status badge
        if (serviceEnabled) {
            binding.statusBadge.setText(R.string.service_active)
            binding.statusBadge.setBackgroundResource(R.drawable.bg_notif_btn_guard_active)
            binding.statusBadge.setTextColor(ContextCompat.getColor(this, R.color.white))
        } else {
            binding.statusBadge.setText(R.string.service_paused)
            binding.statusBadge.setBackgroundResource(R.drawable.bg_notif_btn_idle)
            binding.statusBadge.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }

        // Guard chip button
        binding.guardChipBtn.setText(
            if (guardEnabled) R.string.guard_on_short else R.string.guard_off_short
        )
        binding.guardChipBtn.setIconResource(
            if (guardEnabled) R.drawable.ic_guard_on else R.drawable.ic_guard_off
        )
        if (guardEnabled) {
            binding.guardChipBtn.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.guard_active_container)
            )
            val fg = ContextCompat.getColor(this, R.color.guard_on_container)
            binding.guardChipBtn.setTextColor(fg)
            binding.guardChipBtn.iconTint = ColorStateList.valueOf(fg)
        } else {
            binding.guardChipBtn.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.notif_btn_idle_bg)
            )
            val fg = ContextCompat.getColor(this, R.color.text_secondary)
            binding.guardChipBtn.setTextColor(fg)
            binding.guardChipBtn.iconTint = ColorStateList.valueOf(fg)
        }

        // Active mode summary & animated preview
        binding.activeModeTitle.setText(selectedMode.titleRes)
        binding.activeModeDesc.setText(selectedMode.subtitleRes)

        val currentSurface = SystemRotationHelper.getCurrentSurfaceRotation(this)
        val previewAngle = when (selectedMode) {
            RotationMode.LOCKED -> RotationMode.degreesForSurfaceRotation(prefs.lockedSurfaceRotation)
            RotationMode.AUTO_FULL, RotationMode.SENSOR_PORTRAIT, RotationMode.SENSOR_LANDSCAPE ->
                RotationMode.degreesForSurfaceRotation(currentSurface)
            else -> selectedMode.previewDegrees
        }
        val previewBadge = when (selectedMode) {
            RotationMode.AUTO_FULL -> "4D"
            RotationMode.LOCKED -> "LOCK"
            RotationMode.PORTRAIT -> "0°"
            RotationMode.REVERSE_PORTRAIT -> "180°"
            RotationMode.LANDSCAPE -> "90°"
            RotationMode.REVERSE_LANDSCAPE -> "270°"
            RotationMode.SENSOR_PORTRAIT -> "⇅"
            RotationMode.SENSOR_LANDSCAPE -> "⇄"
        }
        binding.phonePreview.setState(previewAngle, previewBadge, serviceEnabled)

        // Update 2x4 mode cards
        val selectedBg = ContextCompat.getColor(this, R.color.bg_card_selected)
        val normalBg = ContextCompat.getColor(this, R.color.bg_card)
        val selectedStroke = ContextCompat.getColor(this, R.color.stroke_selected)
        val normalStroke = ContextCompat.getColor(this, R.color.stroke_subtle)
        val idleIconTint = ContextCompat.getColor(this, R.color.text_secondary)
        val white = ContextCompat.getColor(this, R.color.white)
        val strokeSelectedWidth = (2 * resources.displayMetrics.density).toInt()
        val strokeNormalWidth = (1 * resources.displayMetrics.density).toInt()

        modeCards.forEach { (mode, card) ->
            val isSelected = mode == selectedMode
            card.modeCard.setCardBackgroundColor(if (isSelected) selectedBg else normalBg)
            card.modeCard.strokeColor = if (isSelected) selectedStroke else normalStroke
            card.modeCard.strokeWidth = if (isSelected) strokeSelectedWidth else strokeNormalWidth
            card.modeIconContainer.setBackgroundResource(
                if (isSelected) R.drawable.bg_notif_btn_active else R.drawable.bg_bubble_btn_idle
            )
            card.modeIcon.setColorFilter(if (isSelected) white else idleIconTint)
            card.modeCheck.visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
        }
    }
}
