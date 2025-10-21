package com.example.myapplication

import android.graphics.Rect
import kotlin.math.max
import kotlin.math.min

object FrontCarHeuristics {

    // 下半部中間 60% 寬；自 55% 高度到底部
    fun frontRoi(screenW: Int, screenH: Int): Rect {
        val roiW = (screenW * 0.60f).toInt()
        val left = (screenW - roiW) / 2
        val top = (screenH * 0.55f).toInt()
        return Rect(left, top, left + roiW, screenH)
    }

    fun rectIoU(a: Rect, b: Rect): Float {
        val x1 = max(a.left, b.left)
        val y1 = max(a.top, b.top)
        val x2 = min(a.right, b.right)
        val y2 = min(a.bottom, b.bottom)
        val interW = (x2 - x1).coerceAtLeast(0)
        val interH = (y2 - y1).coerceAtLeast(0)
        val inter = interW * interH
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0) 0f else inter.toFloat() / union.toFloat()
    }

    // 粗略判斷像車：夠大、寬高比合理
    fun looksLikeCar(box: Rect): Boolean {
        val w = box.width().toFloat()
        val h = box.height().toFloat()
        if (w < 120f || h < 80f) return false
        val ratio = w / h
        return ratio in 1.1f..3.5f
    }

    // 選出最像前車：越靠近下緣 + 面積越大
    fun pickFrontCar(candidates: List<Rect>, screenW: Int, screenH: Int): Rect? {
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { box ->
            val bottomNorm = box.bottom.toFloat() / screenH
            val areaNorm = (box.width() * box.height()).toFloat() / (screenW * screenH)
            bottomNorm * 0.7f + areaNorm * 0.3f
        }
    }
}


