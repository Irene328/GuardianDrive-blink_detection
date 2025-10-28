// 檔案：app/src/main/java/com/example/traffic/MapsViewModel.kt
package com.example.traffic

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.*
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.tasks.await
import com.example.traffic.network.TrafficRepository
import com.example.traffic.network.TrafficRepository.TrafficEvent
import com.example.traffic.routing.*
import com.example.traffic.geocoding.GeocodingService
import com.example.traffic.geocoding.LocationSearchResult
import com.example.traffic.navigation.NavigationSimulator
import com.google.maps.android.PolyUtil
import kotlin.math.*
import android.media.RingtoneManager

data class MapsUiState(
    val isLoading: Boolean = false,
    val currentLocation: LatLng? = null,
    val trafficEvents: List<TrafficEvent> = emptyList(),
    val nearbyEvents: List<TrafficEventWithDistance> = emptyList(),
    val errorMessage: String? = null,
    val hasLocationPermission: Boolean = false,
    val showLocationAlert: Boolean = false,
    val alertEvent: TrafficEventWithDistance? = null,
    val isLocationLoading: Boolean = false,

    // 路線規劃相關
    val isPlanning: Boolean = false,
    val plannedRoutes: List<RouteWithTrafficAnalysis> = emptyList(),
    val selectedRoute: RouteWithTrafficAnalysis? = null,
    val showRouteOptions: Boolean = false,
    val destination: LatLng? = null,

    // 增強的地址輸入功能
    val originText: String = "",
    val destinationText: String = "",
    val originLocation: LatLng? = null,
    val destinationLocation: LatLng? = null,
    val showLocationInputDialog: Boolean = false,
    val searchResults: List<LocationSearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,

    // 自動完成建議
    val originSuggestions: List<LocationSearchResult> = emptyList(),
    val destinationSuggestions: List<LocationSearchResult> = emptyList(),
    val showOriginSuggestions: Boolean = false,
    val showDestinationSuggestions: Boolean = false,

    // 附近事件對話框狀態
    val showNearbyEventsDialog: Boolean = false,
    val selectedEventForFocus: TrafficEventWithDistance? = null,

    // 起點定位和交通監控功能
    val focusOnOrigin: Boolean = false,
    val isMonitoringTraffic: Boolean = false,
    val routeOriginLocation: LatLng? = null,

    // 導航模式相關狀態
    val isNavigationMode: Boolean = false,
    val navigationCurrentLocation: LatLng? = null,
    val lastAlertedEvents: Set<String> = emptySet(),
    val navigationStartTime: Long? = null,
    val estimatedArrivalTime: Long? = null,
    val distanceRemaining: Double? = null,
    val timeRemaining: Int? = null
)

data class TrafficEventWithDistance(
    val event: TrafficEvent,
    val distance: Double,
    val location: LatLng? = null
)

data class RouteWithTrafficAnalysis(
    val route: Route,
    val affectedEvents: List<TrafficEventOnRoute>,
    val isRecommended: Boolean = false,
    val avoidedEvents: Int = 0
)

class MapsViewModel(
    private val context: Context,
    private val fusedLocationClient: FusedLocationProviderClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapsUiState())
    val uiState: StateFlow<MapsUiState> = _uiState.asStateFlow()

    private var locationCallback: LocationCallback? = null
    private val alertThresholdKm = 2.0

    private val taiwanCenter = LatLng(23.9739, 120.9822)

    private var originSearchJob: Job? = null
    private var destinationSearchJob: Job? = null
    private var cancellationTokenSource: CancellationTokenSource? = null
    private var routeMonitoringJob: Job? = null

    // 導航模式專用
    private var navigationLocationCallback: LocationCallback? = null
    private var navigationMonitoringJob: Job? = null

    // 導航模擬器
    private var navigationSimulator: NavigationSimulator? = null

    init {
        Log.d("MapsViewModel", "MapsViewModel 初始化開始")
        Toast.makeText(context, "應用程式啟動", Toast.LENGTH_SHORT).show()
        checkLocationPermissionAndGetLocation()
        fetchTrafficData()

        // 初始化導航模擬器
        initializeNavigationSimulator()

        Log.d("MapsViewModel", "MapsViewModel 初始化完成")
    }

    // === 導航模擬器初始化和控制 ===

    /**
     * 初始化導航模擬器
     */
    /**
     * 初始化導航模擬器
     */
    /**
     * 初始化導航模擬器
     */
    private fun initializeNavigationSimulator() {
        navigationSimulator = NavigationSimulator(
            context = context,
            onLocationUpdate = { newLocation ->
                // 更新導航當前位置
                _uiState.value = _uiState.value.copy(
                    navigationCurrentLocation = newLocation,
                    currentLocation = newLocation
                )
                Log.d("MapsViewModel", "模擬位置更新: $newLocation")
            },
            onTrafficAlert = { alertMessage, distance ->
                // 🔊 播放警告音效
                playAlertSound(distance)

                Log.d("MapsViewModel", "🚨 收到交通警告: $alertMessage, 距離: ${distance}km")
                Log.d("MapsViewModel", "當前 nearbyEvents 數量: ${_uiState.value.nearbyEvents.size}")

                // 🆕 改進版：直接從當前位置和交通事件列表找到對應的事件
                val currentLocation = _uiState.value.navigationCurrentLocation
                    ?: _uiState.value.currentLocation

                if (currentLocation != null) {
                    // 在所有交通事件中找到距離最近且在範圍內的事件
                    val allEvents = _uiState.value.trafficEvents
                    val matchingEvent = allEvents
                        .mapNotNull { event ->
                            val eventLocation = extractLocationFromEvent(event)
                            eventLocation?.let { location ->
                                val dist = calculateDistance(currentLocation, location)
                                if (dist <= 5.0) {// 放寬匹配範圍
                                    TrafficEventWithDistance(event, dist, location)
                                } else null
                            }
                        }
                        .minByOrNull { it.distance } // 取距離最近的

                    if (matchingEvent != null) {
                        Log.d("MapsViewModel", "✅ 找到匹配事件: ${matchingEvent.event.EventTitle}, 距離: ${matchingEvent.distance}km")

                        // 設置 UI 狀態顯示警告對話框
                        _uiState.value = _uiState.value.copy(
                            showLocationAlert = true,
                            alertEvent = matchingEvent
                        )
                    } else {
                        Log.w("MapsViewModel", "⚠️ 找不到匹配的交通事件！")

                        // 🆕 作為備用方案：嘗試從 nearbyEvents 中找
                        val nearbyEvent = _uiState.value.nearbyEvents
                            .filter { it.distance <= 5.0 }
                            .minByOrNull { it.distance }
                        if (nearbyEvent != null) {
                            Log.d("MapsViewModel", "✅ 從 nearbyEvents 找到: ${nearbyEvent.event.EventTitle}")
                            _uiState.value = _uiState.value.copy(
                                showLocationAlert = true,
                                alertEvent = nearbyEvent
                            )
                        } else {
                            Log.e("MapsViewModel", "❌ 完全找不到匹配事件，但仍顯示 Toast")
                            // 創建臨時事件
                            val eventTitle = when {
                                alertMessage.contains("施工") -> "道路施工"
                                alertMessage.contains("事故") -> "交通事故"
                                else -> "交通事件"
                            }

                            val tempEvent = com.example.traffic.network.TrafficRepository.TrafficEvent(
                                EventID = "temp_${System.currentTimeMillis()}",
                                EventTitle = eventTitle,
                                Description = alertMessage,
                                City = "前方路段",
                                PositionLat = currentLocation.latitude,
                                PositionLon = currentLocation.longitude
                            )

                            _uiState.value = _uiState.value.copy(
                                showLocationAlert = true,
                                alertEvent = TrafficEventWithDistance(tempEvent, distance, currentLocation)
                            )
                        }
                    }
                } else {
                    Log.e("MapsViewModel", "❌ 當前位置為 null！")
                }

                // 顯示 Toast（這個一定會顯示）
                Toast.makeText(context, alertMessage, Toast.LENGTH_LONG).show()
                Log.d("MapsViewModel", "交通提醒 Toast 已顯示")
            },
            onNavigationComplete = {
                // 導航完成
                _uiState.value = _uiState.value.copy(
                    isNavigationMode = false,
                    navigationCurrentLocation = null,
                    distanceRemaining = 0.0,
                    timeRemaining = 0
                )
                Toast.makeText(context, "🎉 已到達目的地：桃園國際機場", Toast.LENGTH_LONG).show()
            },
            onDistanceUpdate = { distance, time ->
                // 更新剩餘距離和時間
                _uiState.value = _uiState.value.copy(
                    distanceRemaining = distance,
                    timeRemaining = time
                )
            }
        )
    }
    /**
     * 🔊 播放交通警告音效
     * 根據距離播放不同強度的音效
     */
    private fun playAlertSound(distance: Double) {
        try {
            // 根據距離選擇不同的音效類型
            val ringtoneType = when {
                distance < 0.5 -> RingtoneManager.TYPE_ALARM        // 極近：警報聲
                distance < 1.5 -> RingtoneManager.TYPE_NOTIFICATION // 較近：通知聲
                else -> RingtoneManager.TYPE_NOTIFICATION           // 較遠：通知聲
            }

            val notificationUri = RingtoneManager.getDefaultUri(ringtoneType)
            val ringtone = RingtoneManager.getRingtone(context, notificationUri)

            // 🎵 播放音效
            if (ringtone != null) {
                ringtone.play()

                // 📝 記錄日誌
                val soundType = when (ringtoneType) {
                    RingtoneManager.TYPE_ALARM -> "警報音"
                    else -> "通知音"
                }
                Log.d("MapsViewModel", "🔊 播放音效: $soundType (距離: ${String.format("%.2f", distance)}km)")
            }
        } catch (e: Exception) {
            Log.e("MapsViewModel", "播放音效失敗: ${e.message}", e)
        }
    }

    /**
     * 開始模擬導航（從長庚大學到長庚醫院）
     */
    /**
     * 開始模擬導航（從長庚大學到長庚醫院）
     * 修正版：先規劃真實路線，再開始模擬
     */
    fun startDemoNavigation() {
        if (navigationSimulator?.isRunning() == true) {
            Toast.makeText(context, "模擬導航已在進行中", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch {
            try {
                // 改為台北車站到桃園機場
                val taipeiStation = LatLng(25.0478, 121.5170)  // 台北車站
                val taoyuanAirport = LatLng(25.0797, 121.2342)  // 桃園機場

                _uiState.value = _uiState.value.copy(
                    isPlanning = true,
                    originLocation = taipeiStation,
                    destinationLocation = taoyuanAirport,
                    originText = "台北車站",
                    destinationText = "桃園國際機場"
                )

                Toast.makeText(
                    context,
                    "正在規劃從台北車站到桃園機場的路線...\n預期會遇到較多交通事件",
                    Toast.LENGTH_LONG
                ).show()
                Log.d("MapsViewModel", "開始規劃高事件密度演示路線")

                val trafficEvents = TrafficRepository.getTrafficEvents()
                Log.d("MapsViewModel", "取得 ${trafficEvents.size} 個交通事件")

                // 篩選相關事件
                val relevantEvents = trafficEvents.filter { event ->
                    val text = "${event.EventTitle} ${event.Description} ${event.City}"
                    text.contains("國道") ||
                            text.contains("台北") ||
                            text.contains("桃園") ||
                            text.contains("機場") ||
                            text.contains("高速公路")
                }
                Log.d("MapsViewModel", "篩選出 ${relevantEvents.size} 個相關事件")

                val routeRequest = RouteRequest(
                    origin = taipeiStation,
                    destination = taoyuanAirport,
                    avoidTrafficEvents = false,
                    departureTime = System.currentTimeMillis() / 1000
                )

                val routeResponse = RouteService.planRoute(routeRequest)

                if (routeResponse.status == "OK" && routeResponse.routes.isNotEmpty()) {
                    val route = routeResponse.routes.first()
                    val routeAnalysis = analyzeRouteTrafficEvents(route, trafficEvents)

                    Log.d("MapsViewModel", "✅ 路線規劃成功")
                    Log.d("MapsViewModel", "📏 距離: ${route.totalDistance / 1000.0} km")
                    Log.d("MapsViewModel", "⏱️ 時間: ${route.totalDuration / 60} 分鐘")
                    Log.d("MapsViewModel", "⚠️ 事件: ${routeAnalysis.affectedEvents.size} 個")

                    _uiState.value = _uiState.value.copy(
                        isPlanning = false,
                        isNavigationMode = true,
                        selectedRoute = routeAnalysis,
                        trafficEvents = trafficEvents,
                        navigationCurrentLocation = taipeiStation,
                        showLocationInputDialog = false,
                        showRouteOptions = false,
                        selectedEventForFocus = null,
                        distanceRemaining = route.totalDistance / 1000.0,
                        timeRemaining = route.totalDuration / 60
                    )

                    updateNearbyEvents(taipeiStation)

                    // 使用預先規劃的路線
                    navigationSimulator?.startSimulationWithPreplannedRoute(route, trafficEvents)

                    val eventInfo = if (routeAnalysis.affectedEvents.isNotEmpty()) {
                        "\n⚠️ 路線上有 ${routeAnalysis.affectedEvents.size} 個交通事件"
                    } else {
                        "\n✅ 路線暢通"
                    }

                    Toast.makeText(
                        context,
                        "🚗 開始模擬導航" +
                                "\n距離：${String.format("%.1f", route.totalDistance / 1000.0)} km" +
                                "\n預計：${route.totalDuration / 60} 分鐘" +
                                eventInfo,
                        Toast.LENGTH_LONG
                    ).show()

                } else {
                    Log.e("MapsViewModel", "路線規劃失敗: ${routeResponse?.errorMessage}")

                    _uiState.value = _uiState.value.copy(
                        isPlanning = false,
                        isNavigationMode = true,
                        trafficEvents = trafficEvents,
                        navigationCurrentLocation = taipeiStation
                    )

                    updateNearbyEvents(taipeiStation)
                    navigationSimulator?.startSimulation(trafficEvents)
                }

            } catch (e: Exception) {
                Log.e("MapsViewModel", "啟動模擬導航失敗: ${e.message}", e)
                _uiState.value = _uiState.value.copy(
                    isPlanning = false,
                    errorMessage = "啟動導航失敗: ${e.message}"
                )
                Toast.makeText(context, "啟動導航失敗: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * 停止模擬導航
     */
    fun stopDemoNavigation() {
        navigationSimulator?.stopSimulation()

        _uiState.value = _uiState.value.copy(
            isNavigationMode = false,
            navigationCurrentLocation = null,
            distanceRemaining = null,
            timeRemaining = null,
            lastAlertedEvents = emptySet()
        )

        Log.d("MapsViewModel", "模擬導航已停止")
    }

    // === 位置權限和GPS功能 ===

    fun checkLocationPermissionAndGetLocation() {
        val hasPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        _uiState.value = _uiState.value.copy(hasLocationPermission = hasPermission)
        Log.d("MapsViewModel", "權限檢查結果: hasPermission = $hasPermission")

        if (hasPermission) {
            getCurrentLocation()
        } else {
            _uiState.value = _uiState.value.copy(currentLocation = taiwanCenter)
            updateNearbyEvents(taiwanCenter)
            Toast.makeText(context, "請授予位置權限以使用GPS定位，目前使用預設位置：台灣中心", Toast.LENGTH_SHORT).show()
            Log.d("MapsViewModel", "使用預設位置：台灣中心")
        }
    }

    fun checkLocationPermission() {
        checkLocationPermissionAndGetLocation()
    }

    fun getCurrentLocation() {
        if (!_uiState.value.hasLocationPermission) {
            Toast.makeText(context, "請先授予位置權限", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLocationLoading = true)
                Log.d("MapsViewModel", "開始取得GPS位置")
                Toast.makeText(context, "取得目前位置中...", Toast.LENGTH_SHORT).show()

                cancellationTokenSource = CancellationTokenSource()

                val location = fusedLocationClient.getCurrentLocation(
                    LocationRequest.PRIORITY_HIGH_ACCURACY,
                    cancellationTokenSource!!.token
                ).await()

                if (location != null) {
                    val currentLocation = LatLng(location.latitude, location.longitude)

                    _uiState.value = _uiState.value.copy(
                        currentLocation = currentLocation,
                        isLocationLoading = false
                    )

                    updateNearbyEvents(currentLocation)
                    Log.d("MapsViewModel", "GPS位置取得成功: $currentLocation")
                    Toast.makeText(
                        context,
                        "位置更新成功：${String.format("%.4f", location.latitude)}, ${String.format("%.4f", location.longitude)}",
                        Toast.LENGTH_SHORT
                    ).show()

                    try {
                        val address = GeocodingService.reverseGeocode(currentLocation)
                        if (address != null) {
                            Log.d("MapsViewModel", "反向地理編碼成功: $address")
                            Toast.makeText(context, "您的位置：$address", Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Exception) {
                        Log.e("MapsViewModel", "反向地理編碼失敗", e)
                    }
                } else {
                    Log.w("MapsViewModel", "GPS位置為空，使用台灣中心位置")
                    _uiState.value = _uiState.value.copy(
                        currentLocation = taiwanCenter,
                        isLocationLoading = false
                    )
                    updateNearbyEvents(taiwanCenter)
                    Toast.makeText(context, "無法取得GPS位置，使用預設位置", Toast.LENGTH_SHORT).show()
                }
            } catch (e: SecurityException) {
                Log.e("MapsViewModel", "位置權限被拒絕", e)
                _uiState.value = _uiState.value.copy(
                    currentLocation = taiwanCenter,
                    isLocationLoading = false
                )
                Toast.makeText(context, "位置權限被拒絕", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("MapsViewModel", "取得位置失敗", e)
                _uiState.value = _uiState.value.copy(
                    currentLocation = taiwanCenter,
                    isLocationLoading = false
                )
                Toast.makeText(context, "取得位置失敗，使用預設位置", Toast.LENGTH_SHORT).show()
            }
        }
    }
    // === 導航模式功能（真實GPS導航）===

    fun startNavigationMode(
        origin: LatLng,
        destination: LatLng,
        selectedRoute: RouteWithTrafficAnalysis
    ) {
        if (!_uiState.value.hasLocationPermission) {
            Toast.makeText(context, "需要位置權限才能開始導航", Toast.LENGTH_SHORT).show()
            return
        }

        stopNavigationMode()

        val startTime = System.currentTimeMillis()
        val estimatedDuration = selectedRoute.route.totalDuration * 1000L

        _uiState.value = _uiState.value.copy(
            isNavigationMode = true,
            navigationCurrentLocation = origin,
            navigationStartTime = startTime,
            estimatedArrivalTime = startTime + estimatedDuration,
            lastAlertedEvents = emptySet(),
            distanceRemaining = selectedRoute.route.totalDistance / 1000.0,
            timeRemaining = selectedRoute.route.totalDuration / 60
        )

        Log.d("Navigation", "開始導航模式：從 $origin 到 $destination")
        Toast.makeText(
            context,
            "導航開始！預計 ${selectedRoute.route.totalDuration / 60} 分鐘後到達",
            Toast.LENGTH_LONG
        ).show()

        startContinuousLocationTracking()
        startNavigationTrafficMonitoring()
    }

    private fun startContinuousLocationTracking() {
        try {
            val locationRequest = LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                10000
            ).apply {
                setMinUpdateIntervalMillis(5000)
                setMaxUpdateDelayMillis(15000)
            }.build()

            navigationLocationCallback = object : LocationCallback() {
                override fun onLocationResult(locationResult: LocationResult) {
                    locationResult.lastLocation?.let { location ->
                        val currentPosition = LatLng(location.latitude, location.longitude)

                        _uiState.value = _uiState.value.copy(
                            navigationCurrentLocation = currentPosition,
                            currentLocation = currentPosition
                        )

                        Log.d("Navigation", "位置更新: $currentPosition, 速度: ${location.speed} m/s")

                        _uiState.value.destinationLocation?.let { destination ->
                            val distanceToDestination = calculateDistance(currentPosition, destination)
                            val timeRemaining = if (location.speed > 0) {
                                ((distanceToDestination * 1000) / location.speed / 60).toInt()
                            } else {
                                _uiState.value.timeRemaining
                            }

                            _uiState.value = _uiState.value.copy(
                                distanceRemaining = distanceToDestination,
                                timeRemaining = timeRemaining
                            )

                            if (distanceToDestination < 0.1) {
                                Toast.makeText(context, "即將到達目的地！", Toast.LENGTH_LONG).show()
                            } else if (distanceToDestination < 0.5) {
                                Toast.makeText(
                                    context,
                                    "距離目的地 ${String.format("%.0f", distanceToDestination * 1000)} 公尺",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }

            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                navigationLocationCallback!!,
                null
            )

            Log.d("Navigation", "位置追蹤已啟動")

        } catch (e: SecurityException) {
            Log.e("Navigation", "位置權限錯誤", e)
            Toast.makeText(context, "無法啟動位置追蹤", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startNavigationTrafficMonitoring() {
        navigationMonitoringJob = viewModelScope.launch {
            while (_uiState.value.isNavigationMode) {
                try {
                    val events = TrafficRepository.getTrafficEvents()
                    _uiState.value = _uiState.value.copy(trafficEvents = events)

                    val currentLocation = _uiState.value.navigationCurrentLocation
                        ?: _uiState.value.currentLocation

                    if (currentLocation != null) {
                        checkNavigationTrafficEvents(currentLocation, events)
                    }

                    Log.d("Navigation", "交通監控更新：發現 ${events.size} 個事件")
                    delay(20000)

                } catch (e: Exception) {
                    Log.e("Navigation", "交通監控失敗: ${e.message}", e)
                    delay(60000)
                }
            }
        }
    }

    private fun checkNavigationTrafficEvents(
        currentLocation: LatLng,
        allEvents: List<TrafficEvent>
    ) {
        val selectedRoute = _uiState.value.selectedRoute ?: return

        val routePoints = try {
            if (!selectedRoute.route.overview_polyline?.points.isNullOrEmpty()) {
                PolyUtil.decode(selectedRoute.route.overview_polyline!!.points)
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            Log.e("Navigation", "解碼路線失敗", e)
            emptyList()
        }

        if (routePoints.isEmpty()) return

        val nearestPointIndex = routePoints.indexOfFirst { point ->
            calculateDistance(currentLocation, point) < 0.05
        }

        if (nearestPointIndex < 0) return

        val aheadDistance = 3.0
        val aheadPoints = mutableListOf<LatLng>()
        var cumulativeDistance = 0.0

        for (i in nearestPointIndex until routePoints.size - 1) {
            aheadPoints.add(routePoints[i])
            cumulativeDistance += calculateDistance(routePoints[i], routePoints[i + 1])
            if (cumulativeDistance >= aheadDistance) break
        }

        val alreadyAlerted = _uiState.value.lastAlertedEvents
        val newAlertsNeeded = mutableListOf<TrafficEvent>()

        allEvents.forEach { event ->
            if (alreadyAlerted.contains(event.EventID)) return@forEach

            val eventLocation = extractLocationFromEvent(event)
            eventLocation?.let { eventPos ->
                val isOnAheadRoute = aheadPoints.any { point ->
                    calculateDistance(point, eventPos) < 0.5
                }

                if (isOnAheadRoute) {
                    val distanceToEvent = calculateDistance(currentLocation, eventPos)
                    if (distanceToEvent <= 3.0) {
                        newAlertsNeeded.add(event)
                    }
                }
            }
        }

        if (newAlertsNeeded.isNotEmpty()) {
            newAlertsNeeded.forEach { event ->
                val eventLocation = extractLocationFromEvent(event)!!
                val distance = calculateDistance(currentLocation, eventLocation)

                val eventWithDistance = TrafficEventWithDistance(
                    event = event,
                    distance = distance,
                    location = eventLocation
                )

                _uiState.value = _uiState.value.copy(
                    showLocationAlert = true,
                    alertEvent = eventWithDistance,
                    lastAlertedEvents = _uiState.value.lastAlertedEvents + event.EventID
                )

                val distanceText = when {
                    distance < 0.5 -> "就在前方 ${String.format("%.0f", distance * 1000)} 公尺"
                    distance < 1.0 -> "前方約 ${String.format("%.1f", distance)} 公里"
                    else -> "前方約 ${String.format("%.1f", distance)} 公里"
                }

                Toast.makeText(
                    context,
                    "前方路線有交通事件\n${event.EventTitle}\n$distanceText",
                    Toast.LENGTH_LONG
                ).show()

                Log.d("Navigation", "發出交通提醒: ${event.EventTitle}, 距離: ${distance}km")
            }
        }

        updateNearbyEvents(currentLocation)
    }

    fun stopNavigationMode() {
        // 停止模擬導航
        if (navigationSimulator?.isRunning() == true) {
            stopDemoNavigation()
            return
        }

        // 停止真實導航
        navigationLocationCallback?.let {
            try {
                fusedLocationClient.removeLocationUpdates(it)
                Log.d("Navigation", "位置追蹤已停止")
            } catch (e: SecurityException) {
                Log.w("Navigation", "停止位置追蹤時權限錯誤", e)
            }
        }
        navigationLocationCallback = null

        navigationMonitoringJob?.cancel()
        navigationMonitoringJob = null

        _uiState.value = _uiState.value.copy(
            isNavigationMode = false,
            navigationCurrentLocation = null,
            lastAlertedEvents = emptySet(),
            navigationStartTime = null,
            estimatedArrivalTime = null,
            distanceRemaining = null,
            timeRemaining = null
        )

        Log.d("Navigation", "導航模式已停止")
        Toast.makeText(context, "導航已結束", Toast.LENGTH_SHORT).show()
    }

    fun selectRoute(route: RouteWithTrafficAnalysis) {
        // 確保所有必要的資料都有設定
        _uiState.value = _uiState.value.copy(
            selectedRoute = route,
            showRouteOptions = false,
            selectedEventForFocus = null,
            // 重要：確保起點和終點都有保留
            originLocation = _uiState.value.originLocation,
            destinationLocation = _uiState.value.destinationLocation,
            destination = _uiState.value.destinationLocation,
            plannedRoutes = _uiState.value.plannedRoutes  // 保留所有路線資料
        )

        // 記錄 polyline 確認有資料
        Log.d("MapsViewModel", "選擇的路線 polyline 長度: ${route.route.overview_polyline?.points?.length}")
        Log.d("MapsViewModel", "路線總距離: ${route.route.totalDistance}")
        Log.d("MapsViewModel", "路線總時間: ${route.route.totalDuration}")

        val message = if (route.affectedEvents.isNotEmpty()) {
            "已選擇路線：${route.route.summary}，注意 ${route.affectedEvents.size} 個交通事件"
        } else {
            "已選擇路線：${route.route.summary}，路線暢通"
        }

        Toast.makeText(context, message, Toast.LENGTH_LONG).show()

        val originLocation = _uiState.value.routeOriginLocation ?: _uiState.value.currentLocation
        if (originLocation != null) {
            updateNearbyEvents(originLocation)
        }
    }
    /**
     * 選擇路線並開始導航（可選擇真實GPS或模擬導航）
     */
    fun selectRouteAndStartNavigation(route: RouteWithTrafficAnalysis) {
        // 先選擇路線
        selectRoute(route)

        val origin = _uiState.value.originLocation ?: _uiState.value.currentLocation
        val destination = _uiState.value.destinationLocation

        if (origin == null || destination == null) {
            Toast.makeText(context, "起點或終點資料遺失", Toast.LENGTH_SHORT).show()
            return
        }

        // 判斷是否使用模擬導航（如果是台北車站到桃園機場的演示路線）
        val isDemo = (origin.latitude in 25.04..25.06 && origin.longitude in 121.51..121.52) &&
                (destination.latitude in 25.07..25.09 && destination.longitude in 121.23..121.24)

        if (isDemo) {
            // 使用模擬導航
            _uiState.value = _uiState.value.copy(
                isNavigationMode = true,
                navigationCurrentLocation = origin,
                showRouteOptions = false,
                distanceRemaining = route.route.totalDistance / 1000.0,
                timeRemaining = route.route.totalDuration / 60
            )

            updateNearbyEvents(origin)

            // 使用預先規劃的路線開始模擬
            navigationSimulator?.startSimulationWithPreplannedRoute(
                route.route,
                _uiState.value.trafficEvents
            )

            Toast.makeText(
                context,
                "🚗 開始模擬導航\n距離：${String.format("%.1f", route.route.totalDistance / 1000.0)} km",
                Toast.LENGTH_LONG
            ).show()
        } else {
            // 使用真實GPS導航
            startNavigationMode(origin, destination, route)
        }
    }
    // === 附近事件對話框功能 ===

    fun showNearbyEventsDialog() {
        _uiState.value = _uiState.value.copy(showNearbyEventsDialog = true)

        if (_uiState.value.nearbyEvents.isEmpty()) {
            Toast.makeText(context, "正在搜尋附近交通事件...", Toast.LENGTH_SHORT).show()
            fetchTrafficData()
        } else {
            Toast.makeText(
                context,
                "顯示 ${_uiState.value.nearbyEvents.size} 個附近交通事件",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun dismissNearbyEventsDialog() {
        _uiState.value = _uiState.value.copy(
            showNearbyEventsDialog = false,
            selectedEventForFocus = null
        )
    }

    fun focusOnEvent(eventWithDistance: TrafficEventWithDistance) {
        _uiState.value = _uiState.value.copy(
            selectedEventForFocus = eventWithDistance,
            showNearbyEventsDialog = false
        )

        Toast.makeText(context, "定位到事件：${eventWithDistance.event.EventTitle}", Toast.LENGTH_LONG).show()

        eventWithDistance.location?.let { location ->
            Log.d("MapsViewModel", "聚焦事件位置: $location")
        }
    }

    // === 地點輸入功能 ===

    fun showLocationInputDialog() {
        val defaultOriginText = when {
            _uiState.value.currentLocation != null && _uiState.value.currentLocation != taiwanCenter -> "目前位置"
            else -> "請輸入起點"
        }

        _uiState.value = _uiState.value.copy(
            showLocationInputDialog = true,
            originText = _uiState.value.originText.ifBlank { defaultOriginText },
            destinationText = "",
            searchResults = emptyList(),
            searchError = null
        )
    }

    fun dismissLocationInputDialog() {
        originSearchJob?.cancel()
        destinationSearchJob?.cancel()

        _uiState.value = _uiState.value.copy(
            showLocationInputDialog = false,
            searchResults = emptyList(),
            originSuggestions = emptyList(),
            destinationSuggestions = emptyList(),
            showOriginSuggestions = false,
            showDestinationSuggestions = false,
            searchError = null
        )
    }

    fun updateOriginText(text: String) {
        _uiState.value = _uiState.value.copy(
            originText = text,
            showOriginSuggestions = text.isNotBlank()
        )

        originSearchJob?.cancel()

        if (text.isNotBlank() && text.length >= 2) {
            originSearchJob = viewModelScope.launch {
                delay(300)
                searchOriginLocations(text)
            }
        } else {
            _uiState.value = _uiState.value.copy(
                originSuggestions = emptyList(),
                showOriginSuggestions = false
            )
        }
    }

    fun updateDestinationText(text: String) {
        _uiState.value = _uiState.value.copy(
            destinationText = text,
            showDestinationSuggestions = text.isNotBlank()
        )

        destinationSearchJob?.cancel()

        if (text.isNotBlank() && text.length >= 2) {
            destinationSearchJob = viewModelScope.launch {
                delay(300)
                searchDestinationLocations(text)
            }
        } else {
            _uiState.value = _uiState.value.copy(
                destinationSuggestions = emptyList(),
                showDestinationSuggestions = false
            )
        }
    }

    private suspend fun searchOriginLocations(query: String) {
        try {
            _uiState.value = _uiState.value.copy(isSearching = true, searchError = null)

            val currentLocation = _uiState.value.currentLocation
            val results = GeocodingService.smartAddressSearch(query, currentLocation)
            val localResults = searchTaiwanLocations(query)

            val combinedResults = (results + localResults)
                .distinctBy { "${it.location.latitude},${it.location.longitude}" }
                .take(8)

            _uiState.value = _uiState.value.copy(
                originSuggestions = combinedResults,
                isSearching = false
            )

            Log.d("MapsViewModel", "起點搜尋完成：${combinedResults.size} 筆結果")

        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                isSearching = false,
                searchError = "搜尋起點失敗：${e.message}"
            )
            Log.e("MapsViewModel", "起點搜尋失敗", e)
        }
    }

    private suspend fun searchDestinationLocations(query: String) {
        try {
            _uiState.value = _uiState.value.copy(isSearching = true, searchError = null)

            val currentLocation = _uiState.value.currentLocation
            val results = GeocodingService.smartAddressSearch(query, currentLocation)
            val localResults = searchTaiwanLocations(query)

            val combinedResults = (results + localResults)
                .distinctBy { "${it.location.latitude},${it.location.longitude}" }
                .take(8)

            _uiState.value = _uiState.value.copy(
                destinationSuggestions = combinedResults,
                isSearching = false
            )

            Log.d("MapsViewModel", "目的地搜尋完成：${combinedResults.size} 筆結果")

        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                isSearching = false,
                searchError = "搜尋目的地失敗：${e.message}"
            )
            Log.e("MapsViewModel", "目的地搜尋失敗", e)
        }
    }

    private fun searchTaiwanLocations(query: String): List<LocationSearchResult> {
        val locations = mapOf(
            "台北" to listOf(
                LocationSearchResult("台北車站", "台北市中正區北平西路3號", LatLng(25.0478, 121.5170)),
                LocationSearchResult("台北101", "台北市信義區信義路五段7號", LatLng(25.0340, 121.5645)),
                LocationSearchResult("松山機場", "台北市松山區敦化北路340-9號", LatLng(25.0697, 121.5514))
            ),
            "桃園" to listOf(
                LocationSearchResult("桃園市政府", "桃園市桃園區縣府路1號", LatLng(24.9936, 121.3010)),
                LocationSearchResult("桃園火車站", "桃園市桃園區復興路1號", LatLng(25.0017, 121.3131)),
                LocationSearchResult("桃園機場", "桃園市大園區航站南路9號", LatLng(25.0797, 121.2342))
            ),
            "長庚" to listOf(
                LocationSearchResult("長庚大學", "桃園市龜山區文化一路259號", LatLng(25.0597, 121.3895)),
                LocationSearchResult("長庚醫院", "桃園市龜山區復興街5號", LatLng(25.0595, 121.3896))
            ),
            "台中" to listOf(
                LocationSearchResult("台中車站", "台中市中區台灣大道一段1號", LatLng(24.1369, 120.6851)),
                LocationSearchResult("逢甲大學", "台中市西屯區文華路100號", LatLng(24.1796, 120.6470))
            ),
            "高雄" to listOf(
                LocationSearchResult("高雄車站", "高雄市三民區建國二路318號", LatLng(22.6273, 120.3014)),
                LocationSearchResult("高雄機場", "高雄市小港區中山四路2號", LatLng(22.5771, 120.3498))
            )
        )

        return locations.entries.filter {
            it.key.contains(query, ignoreCase = true)
        }.flatMap { it.value }.filter {
            it.name.contains(query, ignoreCase = true) ||
                    it.address.contains(query, ignoreCase = true)
        }.take(10)
    }

    fun selectOrigin(result: LocationSearchResult) {
        _uiState.value = _uiState.value.copy(
            originLocation = result.location,
            originText = result.name,
            showOriginSuggestions = false,
            originSuggestions = emptyList()
        )
        Toast.makeText(context, "已設定起點：${result.name}", Toast.LENGTH_SHORT).show()
    }

    fun selectDestination(result: LocationSearchResult) {
        _uiState.value = _uiState.value.copy(
            destinationLocation = result.location,
            destinationText = result.name,
            destination = result.location,
            showDestinationSuggestions = false,
            destinationSuggestions = emptyList()
        )
        Toast.makeText(context, "已設定目的地：${result.name}", Toast.LENGTH_SHORT).show()
    }

    fun useCurrentLocationAsOrigin() {
        viewModelScope.launch {
            try {
                val currentLocation = _uiState.value.currentLocation

                if (currentLocation == null) {
                    Toast.makeText(context, "正在取得您的位置...", Toast.LENGTH_SHORT).show()
                    getCurrentLocation()
                    return@launch
                }

                val address = GeocodingService.reverseGeocode(currentLocation)

                _uiState.value = _uiState.value.copy(
                    originLocation = currentLocation,
                    originText = address ?: "目前位置",
                    showOriginSuggestions = false,
                    originSuggestions = emptyList()
                )

                Toast.makeText(context, "已設定起點為目前位置", Toast.LENGTH_SHORT).show()

            } catch (e: Exception) {
                Log.e("MapsViewModel", "設定目前位置失敗", e)
                Toast.makeText(context, "無法取得目前位置地址", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun clearOriginSuggestions() {
        _uiState.value = _uiState.value.copy(
            showOriginSuggestions = false,
            originSuggestions = emptyList()
        )
    }

    fun clearDestinationSuggestions() {
        _uiState.value = _uiState.value.copy(
            showDestinationSuggestions = false,
            destinationSuggestions = emptyList()
        )
    }
    // === 路線規劃功能 ===

    fun resetMapFocus() {
        _uiState.value = _uiState.value.copy(
            focusOnOrigin = false,
            selectedEventForFocus = null
        )
    }

    // 在 MapsViewModel.kt 中，修改 planCustomRoute() 函數

    fun planCustomRoute() {
        val origin = _uiState.value.originLocation ?: _uiState.value.currentLocation
        val destination = _uiState.value.destinationLocation

        if (origin == null || destination == null) {
            Toast.makeText(context, "請先設定起點和目的地", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(
                    isPlanning = true,
                    showLocationInputDialog = false,
                    errorMessage = null
                )

                Toast.makeText(
                    context,
                    "規劃從 ${_uiState.value.originText} 到 ${_uiState.value.destinationText} 的路線...",
                    Toast.LENGTH_SHORT
                ).show()

                // 取得交通事件
                val trafficEvents = TrafficRepository.getTrafficEvents()
                Log.d("MapsViewModel", "取得 ${trafficEvents.size} 個交通事件")

                // 使用 Google Directions API 規劃真實路線
                val routeRequest = RouteRequest(
                    origin = origin,
                    destination = destination,
                    avoidTrafficEvents = false, // 先取得基本路線
                    departureTime = System.currentTimeMillis() / 1000,
                    trafficModel = "best_guess"
                )

                // 請求多條替代路線
                val routeResponse = RouteService.planRoute(routeRequest)

                if (routeResponse.status != "OK" || routeResponse.routes.isEmpty()) {
                    throw Exception(routeResponse.errorMessage ?: "無法規劃路線")
                }

                Log.d("MapsViewModel", "成功取得 ${routeResponse.routes.size} 條路線")

                // 分析每條路線的交通事件
                val routesWithAnalysis = routeResponse.routes.map { route ->
                    analyzeRouteTrafficEvents(route, trafficEvents)
                }

                // 如果需要避開交通事件，嘗試取得替代路線
                if (_uiState.value.destinationText.isNotEmpty()) {
                    val avoidTrafficResponse = RouteService.planRouteAvoidingTraffic(
                        routeRequest.copy(avoidTrafficEvents = true),
                        trafficEvents
                    )

                    if (avoidTrafficResponse.status == "OK") {
                        val additionalRoutes = avoidTrafficResponse.routes
                            .filterNot { newRoute ->
                                routesWithAnalysis.any { existing ->
                                    existing.route.overview_polyline?.points == newRoute.overview_polyline?.points
                                }
                            }
                            .map { route ->
                                analyzeRouteTrafficEvents(route, trafficEvents)
                            }

                        routesWithAnalysis.plus(additionalRoutes)
                    }
                }

                // 找出最佳路線
                val bestRoute = findBestRouteAvoidingTraffic(routesWithAnalysis)

                _uiState.value = _uiState.value.copy(
                    isPlanning = false,
                    plannedRoutes = routesWithAnalysis,
                    selectedRoute = bestRoute,
                    showRouteOptions = true,
                    focusOnOrigin = true,
                    routeOriginLocation = origin,
                    destination = destination
                )

                // 更新附近事件
                updateNearbyEvents(origin)

                val message = if (bestRoute.affectedEvents.isNotEmpty()) {
                    "路線規劃完成！建議路線有 ${bestRoute.affectedEvents.size} 個交通事件"
                } else {
                    "路線規劃完成！建議路線暢通"
                }

                Toast.makeText(context, message, Toast.LENGTH_LONG).show()

            } catch (e: Exception) {
                Log.e("MapsViewModel", "路線規劃失敗", e)
                _uiState.value = _uiState.value.copy(
                    isPlanning = false,
                    errorMessage = "路線規劃失敗: ${e.message}"
                )

                // 顯示詳細錯誤訊息
                val errorMsg = when {
                    e.message?.contains("API") == true -> "API 連接失敗，請檢查網路連接"
                    e.message?.contains("ZERO_RESULTS") == true -> "找不到可行路線"
                    e.message?.contains("REQUEST_DENIED") == true -> "API 金鑰無效或權限不足"
                    else -> e.message ?: "未知錯誤"
                }

                Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
            }
        }
    }



    private fun analyzeRouteTrafficEvents(
        route: Route,
        trafficEvents: List<TrafficEvent>
    ): RouteWithTrafficAnalysis {
        val affectedEvents = mutableListOf<TrafficEventOnRoute>()

        try {
            val routePoints = if (!route.overview_polyline?.points.isNullOrEmpty()) {
                try {
                    com.google.maps.android.PolyUtil.decode(route.overview_polyline!!.points)
                } catch (e: Exception) {
                    Log.e("MapsViewModel", "解碼polyline失敗: ${e.message}")
                    emptyList()
                }
            } else {
                emptyList()
            }

            trafficEvents.forEach { event ->
                val eventLocation = extractLocationFromEvent(event)
                if (eventLocation != null) {
                    val isOnRoute = routePoints.any { routePoint ->
                        calculateDistance(routePoint, eventLocation) <= 1.0
                    }

                    if (isOnRoute) {
                        val trafficEventOnRoute = TrafficEventOnRoute(
                            eventId = event.EventID,
                            eventTitle = event.EventTitle,
                            description = event.Description,
                            severity = determineSeverity(event),
                            distanceFromCurrent = calculateDistance(
                                _uiState.value.originLocation ?: _uiState.value.currentLocation ?: taiwanCenter,
                                eventLocation
                            ),
                            estimatedDelay = estimateDelay(event),
                            position = eventLocation
                        )
                        affectedEvents.add(trafficEventOnRoute)
                    }
                }
            }

        } catch (e: Exception) {
            Log.e("MapsViewModel", "分析路線交通事件失敗", e)
        }

        return RouteWithTrafficAnalysis(
            route = route.copy(
                hasTrafficEvents = affectedEvents.isNotEmpty(),
                affectedEvents = affectedEvents.map { it.eventId }
            ),
            affectedEvents = affectedEvents
        )
    }

    private fun findBestRouteAvoidingTraffic(routes: List<RouteWithTrafficAnalysis>): RouteWithTrafficAnalysis {
        val routesWithoutEvents = routes.filter { it.affectedEvents.isEmpty() }
        if (routesWithoutEvents.isNotEmpty()) {
            val bestRoute = routesWithoutEvents.minByOrNull { it.route.totalDuration }!!
            return bestRoute.copy(isRecommended = true)
        }

        val bestRoute = routes.minWithOrNull(
            compareBy<RouteWithTrafficAnalysis> { it.affectedEvents.size }
                .thenBy { route ->
                    route.affectedEvents.map { event ->
                        when(event.severity) {
                            TrafficSeverity.CRITICAL -> 10
                            TrafficSeverity.HIGH -> 5
                            TrafficSeverity.MEDIUM -> 3
                            TrafficSeverity.LOW -> 1
                        }
                    }.sum()
                }
        ) ?: routes.first()

        return bestRoute.copy(isRecommended = true)
    }

    private fun determineSeverity(event: TrafficEvent): TrafficSeverity {
        val title = event.EventTitle.lowercase()
        return when {
            title.contains("封閉") || title.contains("中斷") -> TrafficSeverity.CRITICAL
            title.contains("事故") || title.contains("車禍") -> TrafficSeverity.HIGH
            title.contains("壅塞") || title.contains("緩慢") -> TrafficSeverity.MEDIUM
            else -> TrafficSeverity.LOW
        }
    }

    private fun estimateDelay(event: TrafficEvent): Int {
        val title = event.EventTitle.lowercase()
        return when {
            title.contains("封閉") || title.contains("中斷") -> 30
            title.contains("事故") || title.contains("車禍") -> 15
            title.contains("壅塞") -> 10
            title.contains("緩慢") -> 5
            else -> 2
        }
    }



    fun dismissRouteOptions() {
        _uiState.value = _uiState.value.copy(showRouteOptions = false)
    }

    // === 主要的資料取得方法 ===

    fun fetchTrafficData() {
        Log.d("TrafficData", "開始取得全台灣交通事件資料")
        Toast.makeText(context, "取得全台灣交通資料", Toast.LENGTH_SHORT).show()

        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

                val events = TrafficRepository.getTrafficEvents()

                Log.d("TrafficData", "成功取得 ${events.size} 筆全台灣交通事件")

                if (events.isNotEmpty()) {
                    Toast.makeText(context, "成功取得 ${events.size} 筆全台灣交通事件", Toast.LENGTH_LONG).show()
                } else {
                    Log.w("TrafficData", "TDX API 回傳空資料")
                    Toast.makeText(context, "目前無交通事件資料", Toast.LENGTH_LONG).show()
                }

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    trafficEvents = events,
                    errorMessage = null
                )

                val locationForNearbyCheck = _uiState.value.routeOriginLocation
                    ?: _uiState.value.currentLocation
                    ?: taiwanCenter
                updateNearbyEvents(locationForNearbyCheck)

            } catch (e: Exception) {
                Log.e("TrafficData", "TDX API 錯誤: ${e.message}", e)

                val errorMessage = when {
                    e.message?.contains("認證失敗") == true -> "API 認證失敗，請檢查 API 金鑰"
                    e.message?.contains("網路") == true -> "網路連接失敗，請檢查網路設定"
                    else -> "無法取得交通資料: ${e.message}"
                }

                Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    trafficEvents = emptyList(),
                    errorMessage = errorMessage
                )
            }
        }
    }

    private fun updateNearbyEvents(userLocation: LatLng) {
        viewModelScope.launch {
            try {
                val currentEvents = _uiState.value.trafficEvents.toList()

                val nearbyEvents = currentEvents.mapNotNull { event ->
                    val eventLocation = extractLocationFromEvent(event)
                    eventLocation?.let { location ->
                        val distance = calculateDistance(userLocation, location)
                        TrafficEventWithDistance(event, distance, location)
                    }
                }.filter { it.distance <= 10.0 }
                    .sortedBy { it.distance }

                if (nearbyEvents.isNotEmpty()) {
                    Log.d("MapsViewModel", "發現 ${nearbyEvents.size} 個附近事件")
                }

                val alertEvents = nearbyEvents.filter { it.distance <= alertThresholdKm }
                val currentNearbyEvents = _uiState.value.nearbyEvents.toList()

                val newAlertEvent = alertEvents.firstOrNull { newEvent ->
                    currentNearbyEvents.none { existing ->
                        existing.event.EventID == newEvent.event.EventID
                    }
                }

                _uiState.value = _uiState.value.copy(
                    nearbyEvents = nearbyEvents,
                    showLocationAlert = newAlertEvent != null,
                    alertEvent = newAlertEvent
                )

                if (newAlertEvent != null) {
                    val locationName = if (userLocation == _uiState.value.routeOriginLocation) {
                        "起點附近"
                    } else {
                        "您附近"
                    }

                    Log.d("MapsViewModel", "發現${locationName}交通事件: ${newAlertEvent.event.EventTitle}")
                    Toast.makeText(
                        context,
                        "緊急！${locationName} ${String.format("%.1f", newAlertEvent.distance)}km 內有交通事件",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("MapsViewModel", "更新附近事件時發生錯誤", e)
            }
        }
    }

    private fun extractLocationFromEvent(event: TrafficEvent): LatLng? {
        return try {
            if (event.PositionLat != null && event.PositionLon != null &&
                event.PositionLat != 0.0 && event.PositionLon != 0.0) {
                if (event.PositionLat in -90.0..90.0 && event.PositionLon in -180.0..180.0) {
                    return LatLng(event.PositionLat, event.PositionLon)
                }
            }

            val description = event.Description ?: ""
            val title = event.EventTitle
            val combinedText = "$title $description ${event.City}"

            when {
                combinedText.contains("桃園") -> {
                    val randomLat = 24.9936 + (Math.random() - 0.5) * 0.1
                    val randomLon = 121.3010 + (Math.random() - 0.5) * 0.1
                    LatLng(randomLat, randomLon)
                }
                combinedText.contains("台北") || combinedText.contains("臺北") -> {
                    val randomLat = 25.0330 + (Math.random() - 0.5) * 0.1
                    val randomLon = 121.5654 + (Math.random() - 0.5) * 0.1
                    LatLng(randomLat, randomLon)
                }
                else -> {
                    val randomLat = taiwanCenter.latitude + (Math.random() - 0.5) * 1.0
                    val randomLon = taiwanCenter.longitude + (Math.random() - 0.5) * 1.0
                    LatLng(randomLat, randomLon)
                }
            }

        } catch (e: Exception) {
            Log.e("LocationExtract", "提取座標錯誤: ${e.message}", e)
            null
        }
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

    fun dismissAlert() {
        _uiState.value = _uiState.value.copy(
            showLocationAlert = false,
            alertEvent = null
        )
    }

    override fun onCleared() {
        super.onCleared()

        // 停止模擬導航
        navigationSimulator?.cleanup()
        navigationSimulator = null

        originSearchJob?.cancel()
        destinationSearchJob?.cancel()

        navigationLocationCallback?.let {
            try {
                fusedLocationClient.removeLocationUpdates(it)
                Log.d("MapsViewModel", "已停止導航位置更新")
            } catch (e: SecurityException) {
                Log.w("MapsViewModel", "移除導航位置更新時權限被拒絕", e)
            }
        }

        navigationMonitoringJob?.cancel()

        locationCallback?.let {
            try {
                fusedLocationClient.removeLocationUpdates(it)
                Log.d("MapsViewModel", "已停止位置更新")
            } catch (e: SecurityException) {
                Log.w("MapsViewModel", "移除位置更新時權限被拒絕", e)
            }
        }

        cancellationTokenSource?.cancel()

        Log.d("MapsViewModel", "MapsViewModel 已清理")
    }
}