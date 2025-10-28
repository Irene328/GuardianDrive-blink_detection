package com.example.traffic.navigation

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import com.google.android.gms.maps.model.LatLng
import com.example.traffic.network.TrafficRepository.TrafficEvent
import com.example.traffic.routing.RouteService
import com.example.traffic.routing.RouteRequest
import com.google.maps.android.PolyUtil
import kotlinx.coroutines.*
import java.util.Locale
import kotlin.math.*

/**
 * 導航模擬器 - 使用 Google Directions API 的真實道路路徑
 * 會持續更新位置並檢測附近的交通事件
 */
class NavigationSimulator(
    private val context: Context,
    private val onLocationUpdate: (LatLng) -> Unit,
    private val onTrafficAlert: (String, Double) -> Unit,
    private val onNavigationComplete: () -> Unit,
    private val onDistanceUpdate: (Double, Int) -> Unit
) {

    /// 台北車站起點
    private val origin = LatLng(25.0478, 121.5170)

    // 桃園機場終點
    private val destination = LatLng(25.0797, 121.2342)

    // 🗺️ 真實道路路徑點（從 Google API 獲取）
    private var simulatedRoute: List<LatLng> = emptyList()

    private var simulationJob: Job? = null
    private var currentRouteIndex = 0
    private var isSimulating = false
    private val alertedEvents = mutableSetOf<String>()

    // 🎤 文字轉語音引擎
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    // 🎯 模擬參數 - 正常速率版本
    private val updateIntervalMs = 2000L          // 每 2 秒更新一次
    private val averageSpeedKmh = 60.0            // 平均時速 60 公里（正常高速公路速度）
    private val minSpeedKmh = 40.0                // 最低時速 40 公里
    private val maxSpeedKmh = 90.0                // 最高時速 90 公里

    init {
        // 初始化 TTS
        initializeTextToSpeech()
    }

    /**
     * 🎤 初始化文字轉語音引擎
     */
    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = textToSpeech?.setLanguage(Locale.TRADITIONAL_CHINESE)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w("NavigationSimulator", "中文語音不支援，使用預設語言")
                    textToSpeech?.language = Locale.getDefault()
                }
                isTtsReady = true
                Log.d("NavigationSimulator", "✅ 語音播報系統已就緒")
            } else {
                Log.e("NavigationSimulator", "❌ 語音播報初始化失敗")
                isTtsReady = false
            }
        }
    }

    /**
     * 🔊 語音播報交通事件
     */
    private fun speakTrafficAlert(event: TrafficEvent, distance: Double) {
        if (!isTtsReady) {
            Log.w("NavigationSimulator", "語音播報尚未就緒")
            return
        }

        val distanceText = if (distance < 1.0) {
            "前方 ${(distance * 1000).toInt()} 公尺"
        } else {
            "前方 ${"%.1f".format(distance)} 公里"
        }

        // 提取路口或地點資訊
        val locationInfo = extractLocationInfo(event)

        val speechText = "$distanceText，$locationInfo，${event.EventTitle}"

        Log.d("NavigationSimulator", "🔊 語音播報: $speechText")

        textToSpeech?.speak(
            speechText,
            TextToSpeech.QUEUE_ADD,
            null,
            "traffic_alert_${event.EventID}"
        )
    }

    /**
     * 📍 從交通事件中提取路口或地點資訊
     */
    private fun extractLocationInfo(event: TrafficEvent): String {
        // 嘗試從描述或標題中提取路口資訊
        val description = event.Description ?: ""
        val title = event.EventTitle
        val city = event.City

        // 常見路口關鍵字
        val roadPatterns = listOf(
            "路口", "交流道", "路段", "橋", "隧道",
            "國道", "省道", "交叉口", "出口", "入口"
        )

        // 先檢查標題
        roadPatterns.forEach { pattern ->
            if (title.contains(pattern)) {
                // 提取包含關鍵字的完整詞組
                val index = title.indexOf(pattern)
                val start = maxOf(0, index - 10)
                val end = minOf(title.length, index + pattern.length + 10)
                return title.substring(start, end).trim()
            }
        }

        // 再檢查描述
        roadPatterns.forEach { pattern ->
            if (description.contains(pattern)) {
                val index = description.indexOf(pattern)
                val start = maxOf(0, index - 10)
                val end = minOf(description.length, index + pattern.length + 10)
                return description.substring(start, end).trim()
            }
        }

        // 如果找不到具體路口，返回城市名稱
        return if (city.isNotEmpty()) city else "該路段"
    }

    /**
     * 🚗 開始導航模擬（使用真實 Google API 路徑）
     */
    fun startSimulation(trafficEvents: List<TrafficEvent>) {
        if (isSimulating) {
            Log.w("NavigationSimulator", "模擬已在進行中")
            return
        }

        // 啟動協程來獲取真實路線
        CoroutineScope(Dispatchers.Main).launch {
            try {
                Toast.makeText(context, "正在取得真實道路路線...", Toast.LENGTH_SHORT).show()

                // 🌐 呼叫 Google Directions API 取得真實路線
                val routeRequest = RouteRequest(
                    origin = origin,  // 台北車站
                    destination = destination,  // 桃園機場
                    avoidTrafficEvents = false,
                    departureTime = System.currentTimeMillis() / 1000
                )
                val routeResponse = RouteService.planRoute(routeRequest)

                if (routeResponse.status == "OK" && routeResponse.routes.isNotEmpty()) {
                    val route = routeResponse.routes.first()

                    // ✅ 解碼真實路徑
                    if (!route.overview_polyline?.points.isNullOrEmpty()) {
                        val realRoutePoints = PolyUtil.decode(route.overview_polyline!!.points)

                        // 🎯 讓路徑點更密集（每兩點之間插值）
                        simulatedRoute = densifyRoute(realRoutePoints, maxDistanceMeters = 50.0)

                        Log.d("NavigationSimulator", "✅ 成功取得真實路線，共 ${simulatedRoute.size} 個路徑點")
                        Log.d("NavigationSimulator", "📏 路線距離: ${route.totalDistance / 1000.0} km")
                        Log.d("NavigationSimulator", "⏱️ 預估時間: ${route.totalDuration / 60} 分鐘")

                        // 開始模擬
                        startSimulationWithRoute(trafficEvents)

                    } else {
                        Log.e("NavigationSimulator", "❌ 路線沒有 polyline 資料")
                        useFallbackRoute(trafficEvents)
                    }

                } else {
                    Log.e("NavigationSimulator", "❌ Google API 失敗: ${routeResponse.errorMessage}")
                    Toast.makeText(
                        context,
                        "無法取得真實路線，使用備用路徑\n錯誤：${routeResponse.errorMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                    useFallbackRoute(trafficEvents)
                }

            } catch (e: Exception) {
                Log.e("NavigationSimulator", "❌ 取得路線異常: ${e.message}", e)
                Toast.makeText(
                    context,
                    "無法取得真實路線，使用備用路徑\n${e.message}",
                    Toast.LENGTH_LONG
                ).show()
                useFallbackRoute(trafficEvents)
            }
        }
    }

    /**
     * 🚗 使用預先規劃好的路線開始模擬（優化版，避免重複呼叫 API）
     */
    fun startSimulationWithPreplannedRoute(
        route: com.example.traffic.routing.Route,
        trafficEvents: List<TrafficEvent>
    ) {
        if (isSimulating) {
            Log.w("NavigationSimulator", "模擬已在進行中")
            return
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                Log.d("NavigationSimulator", "使用預先規劃的路線開始導航")

                // ✅ 直接使用傳入的路線，不再重複呼叫 API
                if (!route.overview_polyline?.points.isNullOrEmpty()) {
                    val realRoutePoints = PolyUtil.decode(route.overview_polyline!!.points)

                    // 🎯 讓路徑點更密集
                    simulatedRoute = densifyRoute(realRoutePoints, maxDistanceMeters = 50.0)

                    Log.d("NavigationSimulator", "✅ 使用預先規劃的路線，共 ${simulatedRoute.size} 個路徑點")
                    Log.d("NavigationSimulator", "📏 路線距離: ${route.totalDistance / 1000.0} km")
                    Log.d("NavigationSimulator", "⏱️ 預估時間: ${route.totalDuration / 60} 分鐘")

                    // 開始模擬
                    startSimulationWithRoute(trafficEvents)

                } else {
                    Log.e("NavigationSimulator", "❌ 路線沒有 polyline 資料，使用備用路徑")
                    useFallbackRoute(trafficEvents)
                }

            } catch (e: Exception) {
                Log.e("NavigationSimulator", "❌ 使用預先路線異常: ${e.message}", e)
                Toast.makeText(
                    context,
                    "無法使用預先路線，改用備用路徑",
                    Toast.LENGTH_SHORT
                ).show()
                useFallbackRoute(trafficEvents)
            }
        }
    }

    /**
     * 🎯 讓路徑點更密集（在每兩點之間插值）
     */
    private fun densifyRoute(points: List<LatLng>, maxDistanceMeters: Double): List<LatLng> {
        val densified = mutableListOf<LatLng>()

        for (i in 0 until points.size - 1) {
            val start = points[i]
            val end = points[i + 1]

            densified.add(start)

            val distance = calculateDistance(start, end) * 1000

            if (distance > maxDistanceMeters) {
                val numPoints = (distance / maxDistanceMeters).toInt()

                for (j in 1..numPoints) {
                    val ratio = j.toDouble() / (numPoints + 1)
                    val lat = start.latitude + (end.latitude - start.latitude) * ratio
                    val lng = start.longitude + (end.longitude - start.longitude) * ratio
                    densified.add(LatLng(lat, lng))
                }
            }
        }

        densified.add(points.last())

        return densified
    }

    /**
     * 🔄 備用路線（直線路徑）
     */
    private fun useFallbackRoute(trafficEvents: List<TrafficEvent>) {
        Log.d("NavigationSimulator", "使用備用直線路徑")

        val numPoints = 100
        simulatedRoute = List(numPoints) { i ->
            val ratio = i.toDouble() / (numPoints - 1)
            LatLng(
                origin.latitude + (destination.latitude - origin.latitude) * ratio,
                origin.longitude + (destination.longitude - origin.longitude) * ratio
            )
        }

        startSimulationWithRoute(trafficEvents)
    }

    /**
     * 🚗 開始路線模擬（正常速率版本）
     */
    private fun startSimulationWithRoute(trafficEvents: List<TrafficEvent>) {
        isSimulating = true
        currentRouteIndex = 0
        alertedEvents.clear()

        val totalDistance = calculateTotalDistance()
        val estimatedMinutes = ((totalDistance / averageSpeedKmh) * 60).toInt()

        Log.d("NavigationSimulator", "🚗 開始正常速率導航模擬：從台北車站到桃園機場")
        Log.d("NavigationSimulator", "📏 總距離: ${"%.2f".format(totalDistance)}km")
        Log.d("NavigationSimulator", "⏱️ 預估時間: ${estimatedMinutes}分鐘（正常速率）")
        Log.d("NavigationSimulator", "📍 路徑點數: ${simulatedRoute.size}")
        Log.d("NavigationSimulator", "🚗 平均時速: ${averageSpeedKmh}km/h")

        Toast.makeText(
            context,
            "🚗 開始正常速率導航模擬\n從台北車站 → 桃園機場\n" +
                    "⏱️ 預估時間：${estimatedMinutes}分鐘\n" +
                    "🚗 平均時速：${averageSpeedKmh.toInt()}km/h\n" +
                    "使用真實道路路徑",
            Toast.LENGTH_LONG
        ).show()

        simulationJob = CoroutineScope(Dispatchers.Main).launch {
            try {
                while (isSimulating && currentRouteIndex < simulatedRoute.size) {
                    val currentPosition = simulatedRoute[currentRouteIndex]

                    // 📍 更新位置到地圖
                    onLocationUpdate(currentPosition)

                    // 📊 計算剩餘距離和時間
                    val remainingDistance = calculateRemainingDistance(currentRouteIndex)
                    val remainingTime = calculateRemainingTime(remainingDistance)
                    onDistanceUpdate(remainingDistance, remainingTime)

                    // ⚠️ 檢查附近的交通事件（含語音播報）
                    checkNearbyTrafficEvents(currentPosition, trafficEvents)

                    // 📝 記錄進度（每10個點記錄）
                    if (currentRouteIndex % 10 == 0 || currentRouteIndex == simulatedRoute.size - 1) {
                        val progress = ((currentRouteIndex.toFloat() / simulatedRoute.size) * 100).toInt()
                        Log.d("NavigationSimulator",
                            "🚗 導航進度 $progress% [$currentRouteIndex/${simulatedRoute.size}]: " +
                                    "剩餘: ${"%.2f".format(remainingDistance)}km, ${remainingTime}分鐘"
                        )
                    }

                    // 移動到下一個點
                    currentRouteIndex++

                    // 🏁 檢查是否到達目的地
                    if (currentRouteIndex >= simulatedRoute.size - 1) {
                        onLocationUpdate(simulatedRoute.last())
                        completeNavigation()
                        break
                    }

                    // ⏱️ 等待下一次更新（正常間隔）
                    delay(updateIntervalMs)
                }
            } catch (e: CancellationException) {
                Log.d("NavigationSimulator", "導航模擬已取消")
            } catch (e: Exception) {
                Log.e("NavigationSimulator", "導航模擬錯誤: ${e.message}", e)
                Toast.makeText(context, "導航模擬發生錯誤", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * 停止導航模擬
     */
    fun stopSimulation() {
        isSimulating = false
        simulationJob?.cancel()
        simulationJob = null

        // 停止所有語音播報
        textToSpeech?.stop()

        Log.d("NavigationSimulator", "🛑 導航模擬已停止")
        Toast.makeText(context, "🛑 導航模擬已停止", Toast.LENGTH_SHORT).show()
    }

    /**
     * 檢查附近的交通事件（含語音播報）
     */
    private fun checkNearbyTrafficEvents(
        currentPosition: LatLng,
        trafficEvents: List<TrafficEvent>
    ) {
        trafficEvents.forEach { event ->
            val eventLocation = extractEventLocation(event) ?: return@forEach
            val distance = calculateDistance(currentPosition, eventLocation)

            // 提高警報距離到 3.0 公里，讓用戶有更多反應時間
            if (distance <= 3.0 && !alertedEvents.contains(event.EventID)) {
                alertedEvents.add(event.EventID)

                // 🔊 語音播報
                speakTrafficAlert(event, distance)

                // 顯示文字訊息
                val alertMessage = buildAlertMessage(event, distance)
                onTrafficAlert(alertMessage, distance)

                val toastMessage = when {
                    distance < 0.5 -> "🚨 緊急警告！前方 ${(distance * 1000).toInt()}公尺有交通事件\n${event.EventTitle}"
                    distance < 1.0 -> "⚠️ 注意！前方 ${"%.1f".format(distance)}公里有交通事件\n${event.EventTitle}"
                    distance < 2.0 -> "⚠️ 提醒：前方 ${"%.1f".format(distance)}公里有交通事件\n${event.EventTitle}"
                    else -> "ℹ️ 前方 ${"%.1f".format(distance)}公里有交通事件\n${event.EventTitle}"
                }

                Toast.makeText(context, toastMessage, Toast.LENGTH_LONG).show()
                Log.d("NavigationSimulator", "⚠️ 交通事件提醒: ${event.EventTitle}, 距離: ${"%.2f".format(distance)}km")
            }
        }
    }

    private fun extractEventLocation(event: TrafficEvent): LatLng? {
        if (event.PositionLat != null && event.PositionLon != null &&
            event.PositionLat != 0.0 && event.PositionLon != 0.0) {
            if (event.PositionLat in 21.0..26.0 && event.PositionLon in 119.0..122.0) {
                return LatLng(event.PositionLat, event.PositionLon)
            }
        }

        val description = event.Description ?: ""
        val title = event.EventTitle
        val combinedText = "$title $description ${event.City}"

        // 改為檢查台北到桃園機場沿線相關地點
        if (combinedText.contains("台北") || combinedText.contains("桃園") ||
            combinedText.contains("機場") || combinedText.contains("國道") ||
            combinedText.contains("林口") || combinedText.contains("泰山") ||
            combinedText.contains("五股")) {
            // 在台北到桃園機場路線附近產生隨機位置
            val randomLat = 25.0600 + (Math.random() - 0.5) * 0.05
            val randomLon = 121.3500 + (Math.random() - 0.5) * 0.3
            return LatLng(randomLat, randomLon)
        }

        return null
    }

    private fun buildAlertMessage(event: TrafficEvent, distance: Double): String {
        val distanceText = when {
            distance < 0.5 -> "前方 ${(distance * 1000).toInt()} 公尺"
            distance < 1.0 -> "前方 ${"%.2f".format(distance)} 公里"
            else -> "前方約 ${"%.1f".format(distance)} 公里"
        }

        val locationInfo = extractLocationInfo(event)
        val description = event.Description?.let { "\n說明：$it" } ?: ""
        val city = if (event.City.isNotEmpty()) "\n地點：${event.City}" else ""

        return "🚨 交通事件提醒\n$distanceText\n$locationInfo\n${event.EventTitle}$city$description"
    }

    private fun calculateTotalDistance(): Double {
        var totalDistance = 0.0
        for (i in 0 until simulatedRoute.size - 1) {
            totalDistance += calculateDistance(simulatedRoute[i], simulatedRoute[i + 1])
        }
        return totalDistance
    }

    private fun calculateRemainingDistance(currentIndex: Int): Double {
        var totalDistance = 0.0
        for (i in currentIndex until simulatedRoute.size - 1) {
            totalDistance += calculateDistance(simulatedRoute[i], simulatedRoute[i + 1])
        }
        return totalDistance
    }

    private fun calculateRemainingTime(distanceKm: Double): Int {
        val minutes = ((distanceKm / averageSpeedKmh) * 60).toInt()
        return maxOf(1, minutes)
    }

    private fun completeNavigation() {
        isSimulating = false

        // 播放完成語音
        if (isTtsReady) {
            textToSpeech?.speak(
                "已到達目的地，桃園國際機場，祝您旅途愉快",
                TextToSpeech.QUEUE_FLUSH,
                null,
                "navigation_complete"
            )
        }

        Log.d("NavigationSimulator", "🏁 已到達目的地：桃園國際機場")
        Toast.makeText(
            context,
            "🎉 導航完成！\n已到達目的地：桃園國際機場\n祝您旅途愉快！",
            Toast.LENGTH_LONG
        ).show()
        onNavigationComplete()
    }

    private fun calculateDistance(from: LatLng, to: LatLng): Double {
        val earthRadius = 6371.0
        val latDistance = Math.toRadians(to.latitude - from.latitude)
        val lonDistance = Math.toRadians(to.longitude - from.longitude)
        val a = sin(latDistance / 2) * sin(latDistance / 2) +
                cos(Math.toRadians(from.latitude)) * cos(Math.toRadians(to.latitude)) *
                sin(lonDistance / 2) * sin(lonDistance / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }

    /**
     * 清理資源
     */
    fun cleanup() {
        stopSimulation()
        textToSpeech?.shutdown()
        textToSpeech = null
        isTtsReady = false
        Log.d("NavigationSimulator", "🧹 NavigationSimulator 已清理")
    }

    fun isRunning(): Boolean = isSimulating
    fun getProgress(): Int = if (simulatedRoute.isEmpty()) 0
    else ((currentRouteIndex.toFloat() / simulatedRoute.size) * 100).toInt()
}