package com.example.myapplication

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class OverlayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val roiPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.YELLOW
        pathEffect = DashPathEffect(floatArrayOf(16f, 12f), 0f)
        isAntiAlias = true
    }

    private val boxPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.GREEN
        isAntiAlias = true
    }

    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 36f
        isAntiAlias = true
    }

    private var roiRect: Rect? = null
    private var frontBox: Rect? = null

    // === 新增：距離顯示狀態 ===
    private var distanceM: Float? = null
    private var warnThresholdM: Float = 12f

    /** 不改原本 API，新增距離設定函式 */
    fun setDistance(d: Float?, threshold: Float = warnThresholdM) {
        distanceM = d
        warnThresholdM = threshold
        postInvalidateOnAnimation()
    }

    fun update(roi: Rect?, box: Rect?) {
        roiRect = roi
        frontBox = box
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        roiRect?.let {
            canvas.drawRect(it, roiPaint)
            canvas.drawText("ROI", it.left + 12f, it.top + 40f, textPaint)
        }

        // 用 "fb"（frontBox）這個變數，不要用不存在的 "box"
        frontBox?.let { fb ->
            canvas.drawRect(fb, boxPaint)

            // 有距離才畫數字
            distanceM?.let { d ->
                val old = textPaint.color
                val warn = d < warnThresholdM
                textPaint.color = if (warn) Color.RED else Color.WHITE

                // 把文字畫在框上方；若會超出畫面就往下移
                val x = fb.left + 8f
                val yTop = fb.top - 12f
                val y = if (yTop < 30f) fb.bottom + 36f else yTop
                canvas.drawText("距離：%.1f m".format(d), x, y, textPaint)

                textPaint.color = old
            }
        }
    }
}
