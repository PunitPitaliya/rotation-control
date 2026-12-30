package com.rotationcontrol.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.rotationcontrol.app.R
import kotlin.math.min

/**
 * Animated miniature phone preview illustrating the target orientation angle
 * (0° Portrait, 90° Landscape, 180° Reverse Portrait, 270° Reverse Landscape).
 */
class PhoneOrientationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var currentAngle = 0f
    private var badgeText = "4D"
    private var isActive = false
    private var animator: ValueAnimator? = null

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val screenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val notchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val rect = RectF()

    fun setState(targetAngle: Float, label: String, active: Boolean) {
        badgeText = label
        isActive = active

        var delta = (targetAngle - currentAngle) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        val destination = currentAngle + delta

        animator?.cancel()
        animator = ValueAnimator.ofFloat(currentAngle, destination).apply {
            duration = 280L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                currentAngle = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        val size = min(w, h)
        val cx = w / 2f
        val cy = h / 2f

        val strokeWidth = size * 0.032f
        ringPaint.strokeWidth = strokeWidth
        ringPaint.color = ContextCompat.getColor(
            context,
            if (isActive) R.color.accent_primary else R.color.stroke_subtle
        )
        ringPaint.alpha = if (isActive) 85 else 180
        canvas.drawCircle(cx, cy, size * 0.45f, ringPaint)

        val phoneW = size * 0.36f
        val phoneH = size * 0.64f
        val corner = phoneW * 0.22f
        val bezel = phoneW * 0.085f

        canvas.save()
        canvas.rotate(currentAngle, cx, cy)

        // Phone outer body
        bodyPaint.color = ContextCompat.getColor(context, R.color.phone_body)
        rect.set(cx - phoneW / 2f, cy - phoneH / 2f, cx + phoneW / 2f, cy + phoneH / 2f)
        canvas.drawRoundRect(rect, corner, corner, bodyPaint)

        // Inner screen
        screenPaint.color = ContextCompat.getColor(
            context,
            if (isActive) R.color.phone_screen_active else R.color.phone_screen
        )
        rect.set(
            cx - phoneW / 2f + bezel,
            cy - phoneH / 2f + bezel,
            cx + phoneW / 2f - bezel,
            cy + phoneH / 2f - bezel
        )
        canvas.drawRoundRect(rect, corner * 0.72f, corner * 0.72f, screenPaint)

        // Top speaker/camera notch bar (rotates visibly to bottom in 180° Reverse Portrait!)
        notchPaint.color = ContextCompat.getColor(
            context,
            if (isActive) R.color.phone_notch else R.color.text_tertiary
        )
        val notchW = phoneW * 0.36f
        val notchH = phoneH * 0.05f
        val notchTop = cy - phoneH / 2f + bezel * 1.9f
        rect.set(cx - notchW / 2f, notchTop, cx + notchW / 2f, notchTop + notchH)
        canvas.drawRoundRect(rect, notchH / 2f, notchH / 2f, notchPaint)

        // Bottom gesture pill
        val pillW = phoneW * 0.32f
        val pillH = phoneH * 0.032f
        val pillBottom = cy + phoneH / 2f - bezel * 1.9f
        rect.set(cx - pillW / 2f, pillBottom - pillH, cx + pillW / 2f, pillBottom)
        notchPaint.alpha = 150
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, notchPaint)
        notchPaint.alpha = 255

        // Upright-relative text label on the screen
        labelPaint.color = ContextCompat.getColor(
            context,
            if (isActive) R.color.phone_accent else R.color.text_secondary
        )
        labelPaint.textSize = phoneW * 0.34f
        val textOffset = (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(badgeText, cx, cy - textOffset, labelPaint)

        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
