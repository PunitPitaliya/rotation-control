package com.rotationcontrol.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.rotationcontrol.app.R
import com.rotationcontrol.app.data.RotationMode
import com.rotationcontrol.app.data.RotationPrefs
import com.rotationcontrol.app.util.PermissionHelper
import kotlin.math.abs

/**
 * Manages two independent TYPE_APPLICATION_OVERLAY windows:
 * 1) A 0×0 transparent, non-touchable orientation anchor that forces any
 *    ActivityInfo.SCREEN_ORIENTATION_* (including REVERSE_PORTRAIT and FULL_SENSOR)
 *    globally across apps while Guard Mode is enabled.
 * 2) An optional draggable floating mini-control bubble for quick one-tap switching.
 */
class OverlayController(
    private val context: Context,
    private val prefs: RotationPrefs,
    private val onModeSelected: (RotationMode) -> Unit,
    private val onGuardToggled: () -> Unit
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var orientationView: View? = null
    private var orientationParams: WindowManager.LayoutParams? = null

    private var bubbleRoot: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var isBubbleExpanded = false

    fun applyOrientationOverlay(
        enabled: Boolean,
        mode: RotationMode,
        lockedSurfaceRotation: Int
    ): Boolean {
        if (!enabled || !PermissionHelper.canDrawOverlays(context)) {
            removeOrientationOverlay()
            return false
        }

        val targetOrientation = mode.resolveActivityOrientation(lockedSurfaceRotation)
        val existingView = orientationView
        val existingParams = orientationParams

        if (existingView != null && existingParams != null) {
            if (existingParams.screenOrientation != targetOrientation) {
                existingParams.screenOrientation = targetOrientation
                try {
                    windowManager.updateViewLayout(existingView, existingParams)
                } catch (_: Exception) {
                    removeOrientationOverlay()
                    return attachOrientationOverlay(targetOrientation)
                }
            }
            return true
        }
        return attachOrientationOverlay(targetOrientation)
    }

    private fun attachOrientationOverlay(targetOrientation: Int): Boolean {
        val view = View(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            visibility = View.VISIBLE
        }
        val params = WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            screenOrientation = targetOrientation
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
        }

        return try {
            windowManager.addView(view, params)
            orientationView = view
            orientationParams = params
            true
        } catch (_: Exception) {
            orientationView = null
            orientationParams = null
            false
        }
    }

    fun removeOrientationOverlay() {
        val view = orientationView ?: return
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
                // Already detached.
            }
        } finally {
            orientationView = null
            orientationParams = null
        }
    }

    fun updateFloatingBubble(
        show: Boolean,
        currentMode: RotationMode,
        guardEnabled: Boolean
    ) {
        if (!show || !PermissionHelper.canDrawOverlays(context)) {
            removeFloatingBubble()
            return
        }

        if (bubbleRoot == null) {
            attachFloatingBubble(currentMode, guardEnabled)
        } else {
            refreshFloatingBubbleState(currentMode, guardEnabled)
            clampBubblePosition()
        }
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun attachFloatingBubble(currentMode: RotationMode, guardEnabled: Boolean) {
        val inflater = LayoutInflater.from(context)
        val root = inflater.inflate(R.layout.overlay_floating_bubble, null)

        val (screenW, screenH) = getScreenSize()
        val initialX = if (prefs.floatingBubbleX >= 0) prefs.floatingBubbleX else screenW - dpToPx(56)
        val initialY = if (prefs.floatingBubbleY >= 0) prefs.floatingBubbleY else (screenH * 0.35f).toInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX.coerceIn(0, (screenW - dpToPx(48)).coerceAtLeast(0))
            y = initialY.coerceIn(dpToPx(48), (screenH - dpToPx(96)).coerceAtLeast(dpToPx(48)))
        }

        val handle = root.findViewById<ImageView>(R.id.bubble_handle)
        val panel = root.findViewById<LinearLayout>(R.id.bubble_panel)

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false

        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val (w, h) = getScreenSize()
                        params.x = (startX + dx).coerceIn(0, (w - root.width).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn(dpToPx(24), (h - root.height - dpToPx(24)).coerceAtLeast(dpToPx(24)))
                        try {
                            windowManager.updateViewLayout(root, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        val (w, _) = getScreenSize()
                        val viewWidth = root.width.takeIf { it > 0 } ?: dpToPx(48)
                        params.x = if (params.x + viewWidth / 2 < w / 2) {
                            dpToPx(8)
                        } else {
                            (w - viewWidth - dpToPx(8)).coerceAtLeast(dpToPx(8))
                        }
                        prefs.floatingBubbleX = params.x
                        prefs.floatingBubbleY = params.y
                        try {
                            windowManager.updateViewLayout(root, params)
                        } catch (_: Exception) {
                        }
                    } else {
                        isBubbleExpanded = !isBubbleExpanded
                        panel.visibility = if (isBubbleExpanded) View.VISIBLE else View.GONE
                        clampBubblePosition()
                    }
                    true
                }

                else -> false
            }
        }

        val quickButtons = listOf(
            R.id.bubble_btn_auto to RotationMode.AUTO_FULL,
            R.id.bubble_btn_portrait to RotationMode.PORTRAIT,
            R.id.bubble_btn_reverse_portrait to RotationMode.REVERSE_PORTRAIT,
            R.id.bubble_btn_landscape to RotationMode.LANDSCAPE,
            R.id.bubble_btn_reverse_landscape to RotationMode.REVERSE_LANDSCAPE
        )
        quickButtons.forEach { (id, mode) ->
            root.findViewById<ImageView>(id).setOnClickListener {
                onModeSelected(mode)
                isBubbleExpanded = false
                panel.visibility = View.GONE
            }
        }

        root.findViewById<ImageView>(R.id.bubble_btn_guard).setOnClickListener {
            onGuardToggled()
        }

        try {
            windowManager.addView(root, params)
            bubbleRoot = root
            bubbleParams = params
            isBubbleExpanded = false
            panel.visibility = View.GONE
            refreshFloatingBubbleState(currentMode, guardEnabled)
        } catch (_: Exception) {
            bubbleRoot = null
            bubbleParams = null
        }
    }

    private fun refreshFloatingBubbleState(currentMode: RotationMode, guardEnabled: Boolean) {
        val root = bubbleRoot ?: return
        val handle = root.findViewById<ImageView>(R.id.bubble_handle)
        handle.setImageResource(currentMode.iconRes)

        val activeTint = ContextCompat.getColor(context, R.color.accent_primary)
        val idleTint = ContextCompat.getColor(context, R.color.bubble_icon_idle)

        val mapping = listOf(
            R.id.bubble_btn_auto to RotationMode.AUTO_FULL,
            R.id.bubble_btn_portrait to RotationMode.PORTRAIT,
            R.id.bubble_btn_reverse_portrait to RotationMode.REVERSE_PORTRAIT,
            R.id.bubble_btn_landscape to RotationMode.LANDSCAPE,
            R.id.bubble_btn_reverse_landscape to RotationMode.REVERSE_LANDSCAPE
        )
        mapping.forEach { (id, mode) ->
            val btn = root.findViewById<ImageView>(id)
            val isActive = mode == currentMode
            btn.setColorFilter(if (isActive) Color.WHITE else idleTint)
            btn.setBackgroundResource(
                if (isActive) R.drawable.bg_notif_btn_active else R.drawable.bg_bubble_btn_idle
            )
        }

        val guardBtn = root.findViewById<ImageView>(R.id.bubble_btn_guard)
        guardBtn.setImageResource(
            if (guardEnabled) R.drawable.ic_guard_on else R.drawable.ic_guard_off
        )
        guardBtn.setColorFilter(if (guardEnabled) Color.WHITE else idleTint)
        guardBtn.setBackgroundResource(
            if (guardEnabled) R.drawable.bg_notif_btn_guard_active else R.drawable.bg_bubble_btn_idle
        )
        handle.setColorFilter(if (guardEnabled) activeTint else idleTint)
    }

    fun clampBubblePosition() {
        val root = bubbleRoot ?: return
        val params = bubbleParams ?: return
        val (w, h) = getScreenSize()
        val (safeLeft, safeTop, safeRight, safeBottom) = getSafeInsets()
        val estWidth = if (isBubbleExpanded) dpToPx(296) else dpToPx(48)
        val estHeight = dpToPx(52)
        val minX = safeLeft + dpToPx(6)
        val maxX = (w - safeRight - estWidth - dpToPx(6)).coerceAtLeast(minX)
        val minY = safeTop + dpToPx(8)
        val maxY = (h - safeBottom - estHeight - dpToPx(8)).coerceAtLeast(minY)
        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(minY, maxY)
        try {
            windowManager.updateViewLayout(root, params)
        } catch (_: Exception) {
        }
    }

    fun removeFloatingBubble() {
        val root = bubbleRoot ?: return
        try {
            windowManager.removeViewImmediate(root)
        } catch (_: Exception) {
            try {
                windowManager.removeView(root)
            } catch (_: Exception) {
            }
        } finally {
            bubbleRoot = null
            bubbleParams = null
            isBubbleExpanded = false
        }
    }

    fun removeAll() {
        removeOrientationOverlay()
        removeFloatingBubble()
    }

    @Suppress("DEPRECATION")
    private fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = DisplayMetrics()
            windowManager.defaultDisplay.getMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    private data class SafeInsets(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun getSafeInsets(): SafeInsets {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            SafeInsets(insets.left, insets.top, insets.right, insets.bottom)
        } else {
            SafeInsets(0, dpToPx(24), 0, dpToPx(48))
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
