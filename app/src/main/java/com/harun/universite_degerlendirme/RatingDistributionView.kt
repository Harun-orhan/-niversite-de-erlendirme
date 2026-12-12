package com.harun.universite_degerlendirme

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.max

class RatingDistributionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var counts = IntArray(5)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.primary_green) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.register_title)
        textAlign = Paint.Align.CENTER
        textSize = 13f * resources.displayMetrics.scaledDensity
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_mint)
        strokeWidth = resources.displayMetrics.density
    }

    fun submit(values: IntArray) {
        counts = values.copyOf(5)
        contentDescription = counts.mapIndexed { index, count -> "${index + 1} yıldız: $count" }.joinToString(", ")
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = paddingLeft + 18f * resources.displayMetrics.density
        val right = width - paddingRight - 12f * resources.displayMetrics.density
        val top = paddingTop + 24f * resources.displayMetrics.density
        val bottom = height - paddingBottom - 36f * resources.displayMetrics.density
        canvas.drawLine(left, bottom, right, bottom, gridPaint)
        val slot = (right - left) / 5f
        val maximum = max(1, counts.maxOrNull() ?: 1)
        counts.forEachIndexed { index, count ->
            val barHeight = (bottom - top) * count / maximum.toFloat()
            val x = left + slot * index + slot * 0.2f
            canvas.drawRoundRect(x, bottom - barHeight, x + slot * 0.6f, bottom, 8f, 8f, barPaint)
            canvas.drawText(count.toString(), x + slot * 0.3f, bottom - barHeight - 8f, textPaint)
            canvas.drawText("${index + 1}★", x + slot * 0.3f, bottom + 26f * resources.displayMetrics.density, textPaint)
        }
    }
}
