package com.chessvision.ai

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class BoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    var engine: ChessEngine = ChessEngine()
    var onSquareTapped: ((row: Int, col: Int) -> Unit)? = null
    private val light = Paint().apply { color = Color.parseColor("#EEEED2") }
    private val dark = Paint().apply { color = Color.parseColor("#769656") }
    private val selectedPaint = Paint().apply { color = Color.parseColor("#DCCB58"); style = Paint.Style.STROKE; strokeWidth = 8f }
    private val piecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 86f
    }
    var selectedRow = -1
    var selectedCol = -1
    var targetRow = -1
    var targetCol = -1

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        val square = size / 8f
        for (r in 0 until 8) for (c in 0 until 8) {
            val left = c * square
            val top = r * square
            canvas.drawRect(left, top, left + square, top + square, if ((r + c) % 2 == 0) light else dark)
            val p = engine.board[r][c]
            if (p != null) {
                piecePaint.textSize = square * 0.75f
                piecePaint.color = if (p.white) Color.WHITE else Color.BLACK
                piecePaint.setShadowLayer(3f, 2f, 2f, if (p.white) Color.BLACK else Color.WHITE)
                val glyph = glyph(p)
                val baseline = top + square * 0.78f
                canvas.drawText(glyph, left + square / 2f, baseline, piecePaint)
                piecePaint.clearShadowLayer()
            }
        }
        if (selectedRow >= 0) {
            val left = selectedCol * square
            val top = selectedRow * square
            canvas.drawRect(RectF(left + 4f, top + 4f, left + square - 4f, top + square - 4f), selectedPaint)
        }
        if (targetRow >= 0) {
            val left = targetCol * square
            val top = targetRow * square
            canvas.drawRect(RectF(left + 4f, top + 4f, left + square - 4f, top + square - 4f), selectedPaint)
        }
    }

    private fun glyph(p: Piece): String = when (p.type) {
        'k' -> if (p.white) "\u2654" else "\u265A"
        'q' -> if (p.white) "\u2655" else "\u265B"
        'r' -> if (p.white) "\u2656" else "\u265C"
        'b' -> if (p.white) "\u2657" else "\u265D"
        'n' -> if (p.white) "\u2658" else "\u265E"
        else -> if (p.white) "\u2659" else "\u265F"
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val square = minOf(width, height).toFloat() / 8f
            val c = (event.x / square).toInt().coerceIn(0, 7)
            val r = (event.y / square).toInt().coerceIn(0, 7)
            onSquareTapped?.invoke(r, c)
        }
        return true
    }
}
