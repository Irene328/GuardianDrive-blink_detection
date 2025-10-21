package com.example.myapplication

object DistanceEstimator {
    /**
     * 針孔模型簡化：distance(m) ≈ (realWidthM * fPx) / boxWidthPx
     * realWidthM：假設前車寬(約 1.8m，可自行調整/校正)
     * fPx：等效焦距像素（可用校正求出或先估 800~1200）
     */
    fun estimateDistance(boxWidthPx: Int, realWidthM: Float, fPx: Float): Double {
        if (boxWidthPx <= 0) return Double.POSITIVE_INFINITY
        return (realWidthM * fPx / boxWidthPx).toDouble()
    }
}
