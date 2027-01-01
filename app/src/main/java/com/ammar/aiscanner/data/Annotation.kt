package com.ammar.aiscanner.data

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/**
 * One edit on a page. Coordinates are fractions (0..1) of the page width/height,
 * and sizes are fractions of the page width, so the same op renders identically
 * on the on-screen preview and on the full-resolution image.
 */
sealed class AnnotationOp {
    data class Stroke(
        val points: List<Pair<Float, Float>>,
        val color: Int,
        val width: Float,
        val highlighter: Boolean
    ) : AnnotationOp()

    data class Text(
        val x: Float,
        val y: Float,
        val text: String,
        val color: Int,
        val size: Float
    ) : AnnotationOp()

    /** Opaque white box, for covering mistakes before writing over them. */
    data class Whiteout(val left: Float, val top: Float, val right: Float, val bottom: Float) : AnnotationOp()
}

object AnnotationRenderer {

    fun draw(canvas: Canvas, w: Float, h: Float, ops: List<AnnotationOp>) {
        ops.forEach { op ->
            when (op) {
                is AnnotationOp.Stroke -> {
                    if (op.points.isEmpty()) return@forEach
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        color = op.color
                        strokeWidth = op.width * w
                        strokeCap = if (op.highlighter) Paint.Cap.SQUARE else Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        if (op.highlighter) alpha = 100
                    }
                    val path = Path()
                    op.points.forEachIndexed { i, (x, y) ->
                        if (i == 0) path.moveTo(x * w, y * h) else path.lineTo(x * w, y * h)
                    }
                    if (op.points.size == 1) path.lineTo(op.points[0].first * w + 0.5f, op.points[0].second * h)
                    canvas.drawPath(path, paint)
                }
                is AnnotationOp.Text -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = op.color
                        textSize = op.size * w
                    }
                    // y is the top of the first line.
                    var baseline = op.y * h - paint.ascent()
                    op.text.lines().forEach { line ->
                        canvas.drawText(line, op.x * w, baseline, paint)
                        baseline += paint.fontSpacing
                    }
                }
                is AnnotationOp.Whiteout -> {
                    val paint = Paint().apply { color = android.graphics.Color.WHITE }
                    canvas.drawRect(
                        minOf(op.left, op.right) * w, minOf(op.top, op.bottom) * h,
                        maxOf(op.left, op.right) * w, maxOf(op.top, op.bottom) * h, paint
                    )
                }
            }
        }
    }
}
