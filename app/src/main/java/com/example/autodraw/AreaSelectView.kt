package com.example.autodraw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen overlay. The user drags a rectangle; the picked image is previewed stretched
 * to exactly that rectangle. "Draw" confirms, "Cancel" aborts.
 */
class AreaSelectView(
    context: Context,
    private val bmp: Bitmap,
    private val onConfirm: (RectF) -> Unit,
    private val onCancel: () -> Unit
) : FrameLayout(context) {

    private var rect: RectF? = null
    private var sx = 0f
    private var sy = 0f

    private val dimPaint = Paint().apply { color = 0x88000000.toInt() }
    private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 180 }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = context.dp(2).toFloat()
        pathEffect = DashPathEffect(floatArrayOf(20f, 12f), 0f)
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = context.dp(16).toFloat()
        textAlign = Paint.Align.CENTER
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }
    private val drawBtn: Button

    init {
        setWillNotDraw(false)

        val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val cancelBtn = Button(context).apply {
            text = "Cancel"
            setOnClickListener { onCancel() }
        }
        drawBtn = Button(context).apply {
            text = "Draw"
            visibility = View.GONE
            setOnClickListener { screenRect()?.let(onConfirm) }
        }
        bar.addView(cancelBtn)
        bar.addView(drawBtn)

        val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = context.dp(64)
        }
        addView(bar, lp)
    }

    /** Selected area in real screen coordinates (what gestures need). */
    private fun screenRect(): RectF? {
        val r = rect ?: return null
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        return RectF(r).apply { offset(loc[0].toFloat(), loc[1].toFloat()) }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = rect
        if (r == null) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
            canvas.drawText("Drag kore area select koro", width / 2f, height * 0.12f, hintPaint)
            return
        }
        val dim = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            addRect(r, Path.Direction.CW)
        }
        canvas.drawPath(dim, dimPaint)
        canvas.drawBitmap(bmp, null, r, imgPaint) // stretched to the exact rectangle
        canvas.drawRect(r, borderPaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                sx = e.x
                sy = e.y
                rect = null
                drawBtn.visibility = View.GONE
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                rect = RectF(min(sx, e.x), min(sy, e.y), max(sx, e.x), max(sy, e.y))
                if (e.action == MotionEvent.ACTION_UP) {
                    val r = rect!!
                    val minSize = context.dp(40)
                    if (r.width() < minSize || r.height() < minSize) {
                        rect = null
                    } else {
                        drawBtn.visibility = View.VISIBLE
                    }
                }
            }
        }
        invalidate()
        return true
    }
}
