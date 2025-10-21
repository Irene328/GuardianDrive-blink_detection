package com.example.myapplication

class DistanceSmoother(private val window: Int = 5) {
    private val buf = ArrayDeque<Double>()
    fun push(value: Double): Double {
        buf.addLast(value)
        if (buf.size > window) buf.removeFirst()
        return buf.average()
    }
}
