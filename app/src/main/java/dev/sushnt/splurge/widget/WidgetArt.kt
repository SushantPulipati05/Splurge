package dev.sushnt.splurge.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import dev.sushnt.splurge.data.Category

/** Colours shared by every widget, matching the app. */
object WColors {
    const val CARD = 0xFF141822.toInt()
    const val TEXT = 0xFFE1E2EA.toInt()
    const val SUB = 0xFFC3C6D4.toInt()
    const val FAINT = 0xFF8D909E.toInt()
    const val ACCENT = 0xFFAEC6FF.toInt()
    const val ACCENT_INK = 0xFF0B2A5C.toInt()
    const val POSITIVE = 0xFF6EE7B7.toInt()
    const val NEGATIVE = 0xFFFFB4AB.toInt()
    const val AMBER = 0xFFF5C26B.toInt()
    const val LILAC = 0xFFC9B6FF.toInt()
    const val SLATE = 0xFF7F8AA3.toInt()
    const val TILE = 0xFF1C2130.toInt()
    const val PAST = 0xFF2A3550.toInt()
    const val PAST_OVER = 0xFF3A2A2E.toInt()
    const val OUTLINE = 0xFF343A4A.toInt()
    const val BAR = 0xFF3A4566.toInt()

    private val ring = listOf(ACCENT, POSITIVE, AMBER, LILAC, SLATE)
    fun forIndex(i: Int) = ring[i % ring.size]
    fun forCategory(c: Category, i: Int) = if (c == Category.OTHER) SLATE else forIndex(i)
}

/**
 * Glance widgets can't draw shapes, so the ring, the month dots and the week bars are drawn
 * here as pictures, at the phone's real pixel density so they stay sharp.
 */
object WidgetArt {
    private fun px(context: Context, dp: Float) = dp * context.resources.displayMetrics.density

    private fun bitmap(context: Context, wDp: Float, hDp: Float): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(px(context, wDp).toInt().coerceAtLeast(1), px(context, hDp).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        return b to Canvas(b)
    }

    /** A ring split by how much each category took. */
    fun ring(context: Context, values: List<Long>, sizeDp: Float = 112f, strokeDp: Float = 12f): Bitmap {
        val (b, c) = bitmap(context, sizeDp, sizeDp)
        val stroke = px(context, strokeDp)
        val inset = stroke / 2 + px(context, 1f)
        val oval = RectF(inset, inset, b.width - inset, b.height - inset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        val total = values.sum()
        if (total <= 0) {
            paint.color = WColors.OUTLINE
            c.drawArc(oval, 0f, 360f, false, paint)
            return b
        }
        // Leave a small gap between segments; round caps fill part of it.
        val gapDeg = if (values.size > 1) 360f * (stroke / (Math.PI.toFloat() * oval.width())) + 4f else 0f
        var start = -90f
        values.forEachIndexed { i, v ->
            val sweep = 360f * v / total
            paint.color = WColors.forIndex(i)
            val drawn = (sweep - gapDeg).coerceAtLeast(0.5f)
            c.drawArc(oval, start + gapDeg / 2, drawn, false, paint)
            start += sweep
        }
        return b
    }

    /** A dot for every day: past days dim, today glowing, the rest outlined. */
    fun runwayDots(context: Context, days: Int, today: Int, over: Boolean, widthDp: Float = 128f): Bitmap {
        val cols = 11
        val dot = 8f
        val gap = (widthDp - cols * dot) / (cols - 1)
        val rows = (days + cols - 1) / cols
        val (b, c) = bitmap(context, widthDp, rows * dot + (rows - 1) * gap + 4f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px(context, 1f); color = WColors.OUTLINE }
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(px(context, 4f), BlurMaskFilter.Blur.NORMAL) }
        val r = px(context, dot / 2)
        for (d in 1..days) {
            val col = (d - 1) % cols
            val row = (d - 1) / cols
            val cx = px(context, col * (dot + gap) + dot / 2)
            val cy = px(context, row * (dot + gap) + dot / 2 + 2f)
            when {
                d < today -> { fill.color = if (over) WColors.PAST_OVER else WColors.PAST; c.drawCircle(cx, cy, r, fill) }
                d == today -> {
                    val color = if (over) WColors.NEGATIVE else WColors.ACCENT
                    glow.color = color; glow.alpha = 140; c.drawCircle(cx, cy, r * 1.6f, glow)
                    fill.color = color; c.drawCircle(cx, cy, r, fill)
                }
                else -> c.drawCircle(cx, cy, r - ring.strokeWidth / 2, ring)
            }
        }
        return b
    }

    /** Seven bars with a dashed daily-limit line. Bars over the line are coral; today is blue. */
    fun weekBars(context: Context, week: List<Pair<String, Long>>, limitPaise: Long, widthDp: Float = 300f, heightDp: Float = 84f): Bitmap {
        val (b, c) = bitmap(context, widthDp, heightDp)
        val labelH = px(context, 14f)
        val chartH = b.height - labelH - px(context, 4f)
        val n = week.size.coerceAtLeast(1)
        val gap = px(context, 8f)
        val barW = (b.width - gap * (n - 1)) / n
        val max = maxOf(week.maxOfOrNull { it.second } ?: 0L, limitPaise, 1L) * 1.15f
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = px(context, 10f); textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val radius = px(context, 6f)
        week.forEachIndexed { i, (label, v) ->
            val isToday = i == week.lastIndex
            val h = (chartH * v / max).coerceAtLeast(px(context, 4f))
            val left = i * (barW + gap)
            bar.color = when {
                limitPaise > 0 && v > limitPaise -> WColors.NEGATIVE
                isToday -> WColors.ACCENT
                else -> WColors.BAR
            }
            c.drawRoundRect(RectF(left, chartH - h, left + barW, chartH), radius, radius, bar)
            text.color = if (isToday) WColors.TEXT else WColors.FAINT
            c.drawText(label, left + barW / 2, b.height.toFloat() - px(context, 2f), text)
        }
        if (limitPaise > 0) {
            val y = chartH - chartH * limitPaise / max
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = WColors.NEGATIVE; alpha = 150; strokeWidth = px(context, 1f); style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(px(context, 4f), px(context, 3f)), 0f)
            }
            c.drawLine(0f, y, b.width.toFloat(), y, line)
        }
        return b
    }
}
