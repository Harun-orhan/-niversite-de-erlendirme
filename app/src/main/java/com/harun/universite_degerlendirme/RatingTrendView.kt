package com.harun.universite_degerlendirme

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale

class RatingTrendView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var points: List<Pair<String, Float>> = emptyList()
    private val linePath = Path()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary_green)
        strokeWidth = 3f * resources.displayMetrics.density
        style = Paint.Style.STROKE
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.primary_green) }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_mint)
        strokeWidth = resources.displayMetrics.density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.register_title)
        textAlign = Paint.Align.CENTER
        textSize = 11f * resources.displayMetrics.scaledDensity
    }

    fun submit(values: List<Pair<String, Float>>) {
        points = values.takeLast(8)
        contentDescription = points.joinToString(", ") {
            "${it.first}: ${String.format(Locale.getDefault(), "%.1f", it.second)}"
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val left = paddingLeft + 30f * density
        val right = width - paddingRight - 18f * density
        val top = paddingTop + 22f * density
        val bottom = height - paddingBottom - 46f * density
        for (rating in 1..5) {
            val y = bottom - (bottom - top) * (rating - 1) / 4f
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(rating.toString(), left - 14f * density, y + 4f * density, textPaint)
        }
        if (points.isEmpty()) return
        val step = if (points.size == 1) 0f else (right - left) / (points.size - 1)
        linePath.reset()
        points.forEachIndexed { index, (label, average) ->
            val x = if (points.size == 1) (left + right) / 2f else left + index * step
            val y = bottom - (bottom - top) * ((average.coerceIn(1f, 5f) - 1f) / 4f)
            if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
            canvas.drawCircle(x, y, 5f * density, dotPaint)
            val shortLabel = if (label.length > 10) label.take(9) + "…" else label
            canvas.drawText(shortLabel, x, bottom + 25f * density, textPaint)
        }
        canvas.drawPath(linePath, linePaint)
    }
}
