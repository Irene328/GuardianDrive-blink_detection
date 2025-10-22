// 檔案：app/src/main/java/com/example/traffic/ui/maps/MapsScreen.kt
package com.example.traffic.ui.maps

import android.util.Log
import android.widget.Toast
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import com.example.traffic.*
import com.example.traffic.geocoding.LocationSearchResult
import com.example.traffic.RouteWithTrafficAnalysis
import com.example.traffic.TrafficEventWithDistance
import com.google.maps.android.PolyUtil
import kotlin.math.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

// === 輔助函數 ===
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

// === 主要的 MapsScreen 組件 ===
@Composable
fun MapsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    val viewModel: MapsViewModel = viewModel(
        factory = MapsViewModelFactory(context, fusedLocationClient)
    )

    val uiState by viewModel.uiState.collectAsState()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.checkLocationPermission()
        }
    }

    LaunchedEffect(uiState.hasLocationPermission) {
        if (!uiState.hasLocationPermission) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        GoogleMapContent(
            uiState = uiState,
            onMapReady = { viewModel.fetchTrafficData() }
        )

        TopControlBar(
            modifier = Modifier.align(Alignment.TopEnd),
            isLoading = uiState.isLoading,
            onRefresh = { viewModel.fetchTrafficData() },
            onShowLocationInput = { viewModel.showLocationInputDialog() },
            onGetCurrentLocation = { viewModel.getCurrentLocation() },
            onShowNearbyEvents = { viewModel.showNearbyEventsDialog() },
            isPlanning = uiState.isPlanning,
            isNavigating = uiState.isNavigationMode,
            onStopNavigation = { viewModel.stopNavigationMode() },
            onStartDemoNavigation = { viewModel.startDemoNavigation() }
        )

        if (uiState.showLocationInputDialog) {
            LocationInputDialog(
                originText = uiState.originText,
                destinationText = uiState.destinationText,
                originSuggestions = uiState.originSuggestions,
                destinationSuggestions = uiState.destinationSuggestions,
                isSearching = uiState.isSearching,
                onOriginTextChange = { viewModel.updateOriginText(it) },
                onDestinationTextChange = { viewModel.updateDestinationText(it) },
                onSelectOrigin = { viewModel.selectOrigin(it) },
                onSelectDestination = { viewModel.selectDestination(it) },
                onPlanRoute = { viewModel.planCustomRoute() },
                onDismiss = { viewModel.dismissLocationInputDialog() },
                onUseCurrentLocation = { viewModel.useCurrentLocationAsOrigin() }
            )
        }

        if (uiState.showRouteOptions && uiState.plannedRoutes.isNotEmpty()) {
            RouteSelectionDialog(
                routes = uiState.plannedRoutes,
                originText = uiState.originText,
                destinationText = uiState.destinationText,
                onRouteSelected = { route -> viewModel.selectRoute(route) },
                onStartNavigation = { route -> viewModel.selectRouteAndStartNavigation(route) },
                onDismiss = { viewModel.dismissRouteOptions() }
            )
        }

        if (uiState.showNearbyEventsDialog) {
            NearbyTrafficEventsDialog(
                nearbyEvents = uiState.nearbyEvents,
                currentLocation = uiState.currentLocation,
                onDismiss = { viewModel.dismissNearbyEventsDialog() },
                onEventClick = { event -> viewModel.focusOnEvent(event) }
            )
        }

        if (uiState.isNavigationMode) {
            NavigationInfoCard(
                modifier = Modifier.align(Alignment.TopCenter),
                uiState = uiState,
                onStopNavigation = { viewModel.stopNavigationMode() }
            )
        }

        if (uiState.nearbyEvents.isNotEmpty() && !uiState.isNavigationMode) {
            NearbyEventsCard(
                modifier = Modifier.align(Alignment.BottomCenter),
                nearbyEvents = uiState.nearbyEvents
            )
        }

        if (uiState.isLoading || uiState.isPlanning) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )
        }

        uiState.errorMessage?.let { error ->
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = error,
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }

    if (uiState.showLocationAlert && uiState.alertEvent != null) {
        TrafficAlertDialog(
            event = uiState.alertEvent!!,
            onDismiss = { viewModel.dismissAlert() }
        )
    }
}

// === 地圖內容組件 - 完整修改版 ===
// 替換原本的 GoogleMapContent 函數 (大約在 MapsScreen.kt 的第 200 行左右)

@Composable
private fun GoogleMapContent(
    uiState: MapsUiState,
    onMapReady: () -> Unit
) {
    val taoyuanLocation = LatLng(24.9936, 121.3010)
    val context = LocalContext.current

    // 🎯 導航模式時優先使用 navigationCurrentLocation
    val displayLocation = uiState.navigationCurrentLocation
        ?: uiState.originLocation
        ?: uiState.currentLocation
        ?: taoyuanLocation

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(displayLocation, 17f) // 放大到 17 倍
    }

    // 🚗 導航模式時，地圖平滑跟隨當前位置
    LaunchedEffect(uiState.navigationCurrentLocation) {
        uiState.navigationCurrentLocation?.let { navLocation ->
            try {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(navLocation, 17f), // 保持在 17 倍
                    800 // 0.8 秒動畫，更流暢
                )
                Log.d("MapsScreen", "🚗 地圖跟隨導航位置: $navLocation")
            } catch (e: Exception) {
                Log.e("MapsScreen", "更新導航位置失敗: ${e.message}")
            }
        }
    }

    LaunchedEffect(uiState.originLocation) {
        if (!uiState.isNavigationMode) {
            uiState.originLocation?.let { newLocation ->
                try {
                    cameraPositionState.move(
                        CameraUpdateFactory.newLatLngZoom(newLocation, 14f)
                    )
                    Log.d("MapsScreen", "地圖已移動到新位置: $newLocation")
                } catch (e: Exception) {
                    Log.e("MapsScreen", "移動地圖失敗: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(uiState.selectedEventForFocus) {
        uiState.selectedEventForFocus?.location?.let { eventLocation ->
            try {
                cameraPositionState.move(
                    CameraUpdateFactory.newLatLngZoom(eventLocation, 16f)
                )
                Log.d("MapsScreen", "地圖已聚焦到事件位置: $eventLocation")
            } catch (e: Exception) {
                Log.e("MapsScreen", "聚焦事件位置失敗: ${e.message}")
            }
        }
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            isMyLocationEnabled = false, // 關閉預設藍點
            mapType = MapType.NORMAL
        ),
        uiSettings = MapUiSettings(
            myLocationButtonEnabled = false,
            zoomControlsEnabled = true,
            compassEnabled = true,
            rotationGesturesEnabled = true
        ),
        onMapLoaded = {
            onMapReady()
            Log.d("MapsScreen", "Google Maps 載入完成")
        }
    ) {
        // ✅✅✅ 導航模式：只顯示移動的定位點 ✅✅✅
        if (uiState.isNavigationMode) {
            // 🔵 當前位置的移動標記
            uiState.navigationCurrentLocation?.let { currentPos ->
                Marker(
                    state = MarkerState(position = currentPos),
                    title = "🚗 當前位置",
                    snippet = "正在前往: ${uiState.destinationText}",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_CYAN) // 青藍色
                )

                // 可選：加上一個小圓圈表示定位精確度
                Circle(
                    center = currentPos,
                    radius = 25.0, // 25 公尺
                    strokeColor = Color(0xFF00BCD4), // 青藍色
                    strokeWidth = 2f,
                    fillColor = Color(0x4000BCD4) // 半透明青藍色
                )
            }

            // 🔴 終點標記（半透明，不搶主角）
            uiState.destinationLocation?.let { destination ->
                Marker(
                    state = MarkerState(position = destination),
                    title = "🏥 目的地",
                    snippet = uiState.destinationText,
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED),
                    alpha = 0.7f // 半透明
                )
            }
        } else {
            // ❌ 非導航模式：可選擇是否顯示起點終點
            // 如果完全不想顯示起點終點標記，就把下面這段註解掉

            uiState.originLocation?.let { origin ->
                Marker(
                    state = MarkerState(position = origin),
                    title = "起點：${uiState.originText.ifEmpty { "選定位置" }}",
                    snippet = "您的出發地點",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE)
                )
            }

            uiState.destinationLocation?.let { destination ->
                Marker(
                    state = MarkerState(position = destination),
                    title = "終點：${uiState.destinationText.ifEmpty { "目的地" }}",
                    snippet = "您的目的地",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                )
            }
        }

        // 📍 顯示規劃的路線
        uiState.selectedRoute?.let { routeAnalysis ->
            val route = routeAnalysis.route

            if (!route.overview_polyline?.points.isNullOrEmpty()) {
                val routePoints = remember(route.overview_polyline?.points) {
                    try {
                        PolyUtil.decode(route.overview_polyline!!.points)
                    } catch (e: Exception) {
                        Log.e("MapsScreen", "解碼路線失敗: ${e.message}")
                        emptyList<LatLng>()
                    }
                }

                if (routePoints.isNotEmpty()) {
                    // 主要路線
                    Polyline(
                        points = routePoints,
                        color = if (routeAnalysis.affectedEvents.isEmpty())
                            Color(0xFF4CAF50) // 綠色：暢通
                        else
                            Color(0xFFFF9800), // 橘色：有交通事件
                        width = 10f,
                        geodesic = true
                    )

                    // 在有交通事件的路段畫紅色警示
                    if (routeAnalysis.affectedEvents.isNotEmpty()) {
                        routeAnalysis.affectedEvents.forEach { event ->
                            event.position?.let { eventPos ->
                                val nearestPointIndex = routePoints.indexOfFirst { point ->
                                    calculateDistance(point, eventPos) < 0.5
                                }

                                if (nearestPointIndex >= 0) {
                                    val startIndex = maxOf(0, nearestPointIndex - 2)
                                    val endIndex = minOf(routePoints.size - 1, nearestPointIndex + 2)
                                    if (startIndex < endIndex) {
                                        val warningSegment = routePoints.subList(startIndex, endIndex + 1)

                                        Polyline(
                                            points = warningSegment,
                                            color = Color(0xFFE53935), // 紅色警示
                                            width = 12f,
                                            geodesic = true
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Log.d("MapsScreen", "成功顯示實際路線，包含 ${routePoints.size} 個路線點")
                }
            }
        }

        // ⚠️ 顯示附近的交通事件（小圖標，半透明）
        if (!uiState.isNavigationMode || uiState.nearbyEvents.size <= 5) {
            // 導航模式時只顯示最近的 5 個事件，避免地圖太亂
            val eventsToShow = if (uiState.isNavigationMode) {
                uiState.nearbyEvents.take(5)
            } else {
                uiState.nearbyEvents
            }

            eventsToShow.forEach { eventWithDistance ->
                eventWithDistance.location?.let { location ->
                    val description = eventWithDistance.event.Description ?: ""
                    val snippet = buildString {
                        append("距離: ${String.format("%.1f", eventWithDistance.distance)}km")
                        if (description.isNotEmpty()) {
                            append("\n")
                            append(description)
                        }
                    }

                    Marker(
                        state = MarkerState(position = location),
                        title = eventWithDistance.event.EventTitle,
                        snippet = snippet,
                        icon = BitmapDescriptorFactory.defaultMarker(
                            when {
                                eventWithDistance.distance <= 1.0 -> BitmapDescriptorFactory.HUE_RED
                                eventWithDistance.distance <= 3.0 -> BitmapDescriptorFactory.HUE_ORANGE
                                else -> BitmapDescriptorFactory.HUE_YELLOW
                            }
                        ),
                        alpha = if (uiState.isNavigationMode) 0.6f else 0.8f // 導航時更透明
                    )
                }
            }
        }

        // 🎯 顯示被選中聚焦的事件
        uiState.selectedEventForFocus?.let { selectedEvent ->
            selectedEvent.location?.let { location ->
                Marker(
                    state = MarkerState(position = location),
                    title = "選中事件：${selectedEvent.event.EventTitle}",
                    snippet = "距離: ${String.format("%.1f", selectedEvent.distance)}km",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)
                )

                Circle(
                    center = location,
                    radius = 200.0,
                    strokeColor = Color.Magenta,
                    strokeWidth = 3f,
                    fillColor = Color.Magenta.copy(alpha = 0.2f)
                )
            }
        }
    }
}

// === 導航資訊卡片 ===
@Composable
fun NavigationInfoCard(
    modifier: Modifier = Modifier,
    uiState: MapsUiState,
    onStopNavigation: () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Navigation,
                        contentDescription = "導航中",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "導航中",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onStopNavigation,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFFD32F2F)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "停止導航",
                        tint = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = Color(0xFF4CAF50)
                    )
                    Text(
                        text = uiState.destinationText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Straighten,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = uiState.distanceRemaining?.let {
                            "${String.format("%.1f", it)} km"
                        } ?: "計算中",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = uiState.timeRemaining?.let {
                            "$it 分鐘"
                        } ?: "計算中",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (uiState.nearbyEvents.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "前方交通事件 (${uiState.nearbyEvents.size})",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF9800),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// === 頂部控制欄 ===
@Composable
private fun TopControlBar(
    modifier: Modifier = Modifier,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onShowLocationInput: () -> Unit,
    onGetCurrentLocation: () -> Unit,
    onShowNearbyEvents: () -> Unit,
    isPlanning: Boolean = false,
    isNavigating: Boolean = false,
    onStopNavigation: () -> Unit = {},
    onStartDemoNavigation: () -> Unit = {}
) {
    Card(
        modifier = modifier.padding(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isNavigating) {
                    IconButton(
                        onClick = onStopNavigation,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color(0xFFD32F2F)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "停止導航",
                            tint = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading && !isPlanning
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新整理",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onGetCurrentLocation,
                    enabled = !isLoading && !isPlanning
                ) {
                    Icon(
                        imageVector = Icons.Default.GpsFixed,
                        contentDescription = "取得目前位置",
                        tint = Color(0xFF4CAF50)
                    )
                }

                IconButton(
                    onClick = onShowNearbyEvents,
                    enabled = !isLoading && !isPlanning
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "查看附近交通事件",
                        tint = Color(0xFFFF9800)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onShowLocationInput,
                    enabled = !isLoading && !isPlanning && !isNavigating
                ) {
                    if (isPlanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.EditLocation,
                            contentDescription = "設定起點和目的地",
                            tint = Color(0xFF4CAF50)
                        )
                    }
                }

                IconButton(
                    onClick = onStartDemoNavigation,
                    enabled = !isLoading && !isPlanning && !isNavigating,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFF2196F3)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "開始演示導航（台北車站→桃園機場）",  // 修改說明文字
                        tint = Color.White
                    )
                }
            }
        }
    }
}

// === 附近交通事件對話框 ===
@Composable
fun NearbyTrafficEventsDialog(
    nearbyEvents: List<TrafficEventWithDistance>,
    currentLocation: LatLng?,
    onDismiss: () -> Unit,
    onEventClick: (TrafficEventWithDistance) -> Unit = {}
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Text(
                    text = "附近交通事件",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (nearbyEvents.isNotEmpty()) {
                        "發現 ${nearbyEvents.size} 個交通事件 (10公里內)"
                    } else {
                        "附近暫無交通事件"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (nearbyEvents.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(nearbyEvents) { eventWithDistance ->
                            TrafficEventDetailCard(
                                eventWithDistance = eventWithDistance,
                                onClick = { onEventClick(eventWithDistance) }
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = Color(0xFF4CAF50)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "目前附近無交通事件",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF4CAF50)
                            )
                            Text(
                                text = "路況良好,請安全駕駛",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("關閉")
                }
            }
        }
    }
}

@Composable
private fun TrafficEventDetailCard(
    eventWithDistance: TrafficEventWithDistance,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = when {
                eventWithDistance.distance <= 1.0 -> MaterialTheme.colorScheme.errorContainer
                eventWithDistance.distance <= 3.0 -> Color(0xFFFFF3E0)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = eventWithDistance.event.EventTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    eventWithDistance.event.Description?.takeIf { it.isNotEmpty() }?.let { description ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (eventWithDistance.event.City.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${eventWithDistance.event.City}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val (icon, color, urgencyText) = when {
                        eventWithDistance.distance <= 1.0 ->
                            Triple(Icons.Default.Error, Color(0xFFD32F2F), "緊急")
                        eventWithDistance.distance <= 3.0 ->
                            Triple(Icons.Default.Warning, Color(0xFFFF9800), "注意")
                        eventWithDistance.distance <= 5.0 ->
                            Triple(Icons.Default.Info, Color(0xFFFFC107), "留意")
                        else ->
                            Triple(Icons.Default.LocationOn, Color(0xFF4CAF50), "遠處")
                    }

                    Icon(
                        imageVector = icon,
                        contentDescription = urgencyText,
                        tint = color,
                        modifier = Modifier.size(24.dp)
                    )

                    Text(
                        text = "${String.format("%.1f", eventWithDistance.distance)}km",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = color
                    )

                    Text(
                        text = urgencyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = color
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "點擊在地圖上查看位置",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// === 地點輸入對話框 ===
@Composable
fun LocationInputDialog(
    originText: String,
    destinationText: String,
    originSuggestions: List<LocationSearchResult>,
    destinationSuggestions: List<LocationSearchResult>,
    isSearching: Boolean,
    onOriginTextChange: (String) -> Unit,
    onDestinationTextChange: (String) -> Unit,
    onSelectOrigin: (LocationSearchResult) -> Unit,
    onSelectDestination: (LocationSearchResult) -> Unit,
    onPlanRoute: () -> Unit,
    onDismiss: () -> Unit,
    onUseCurrentLocation: () -> Unit = {}
) {
    var activeField by remember { mutableStateOf<String?>(null)}
        Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Text(
                    text = "設定路線",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "輸入起點和目的地來規劃避開交通事件的路線",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = originText,
                        onValueChange = {
                            onOriginTextChange(it)
                            activeField = "origin"
                        },
                        label = { Text("起點") },
                        placeholder = { Text("例如：長庚大學、桃園車站") },
                        modifier = Modifier.weight(1f),
                        leadingIcon = {
                            Icon(Icons.Default.MyLocation, contentDescription = null)
                        }
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = onUseCurrentLocation,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = "使用目前位置",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = destinationText,
                    onValueChange = {
                        onDestinationTextChange(it)
                        activeField = "destination"
                    },
                    label = { Text("目的地") },
                    placeholder = { Text("例如：長庚醫院、新竹火車站") },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(Icons.Default.Place, contentDescription = null)
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                val currentSuggestions = when (activeField) {
                    "origin" -> originSuggestions
                    "destination" -> destinationSuggestions
                    else -> emptyList()
                }

                if (isSearching) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("搜尋中...")
                        }
                    }
                } else if (currentSuggestions.isNotEmpty()) {
                    Text(
                        text = "搜尋結果 - ${if (activeField == "origin") "起點" else "目的地"}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(currentSuggestions) { result ->
                            LocationResultCard(
                                result = result,
                                showOriginButton = activeField == "origin" || activeField == null,
                                showDestinationButton = activeField == "destination" || activeField == null,
                                onSelectAsOrigin = {
                                    onSelectOrigin(result)
                                    activeField = null
                                },
                                onSelectAsDestination = {
                                    onSelectDestination(result)
                                    activeField = null
                                }
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "輸入地點名稱開始搜尋",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("取消")
                    }

                    Button(
                        onClick = onPlanRoute,
                        modifier = Modifier.weight(1f),
                        enabled = originText.isNotBlank() && destinationText.isNotBlank()
                    ) {
                        Text("規劃路線")
                    }
                }
            }
        }
    }
    }

    @Composable
    private fun LocationResultCard(
        result: LocationSearchResult,
        showOriginButton: Boolean = true,
        showDestinationButton: Boolean = true,
        onSelectAsOrigin: () -> Unit,
        onSelectAsDestination: () -> Unit
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    text = result.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = result.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showOriginButton) {
                        TextButton(onClick = onSelectAsOrigin) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("設為起點")
                        }
                    }
                    if (showDestinationButton) {
                        TextButton(onClick = onSelectAsDestination) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("設為目的地")
                        }
                    }
                }
            }
        }
    }

    // === 路線選擇對話框 ===
    @Composable
    fun RouteSelectionDialog(
        routes: List<RouteWithTrafficAnalysis>,
        originText: String,
        destinationText: String,
        onRouteSelected: (RouteWithTrafficAnalysis) -> Unit,
        onStartNavigation: (RouteWithTrafficAnalysis) -> Unit,
        onDismiss: () -> Unit
    ) {
        Dialog(onDismissRequest = onDismiss) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.8f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "路線規劃結果",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "從 $originText 到 $destinationText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(routes) { routeAnalysis ->
                            RouteAnalysisCard(
                                routeAnalysis = routeAnalysis,
                                onRouteSelected = { onRouteSelected(routeAnalysis) },
                                onStartNavigation = { onStartNavigation(routeAnalysis) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("取消")
                    }
                }
            }
        }
    }

    @Composable
    private fun RouteAnalysisCard(
        routeAnalysis: RouteWithTrafficAnalysis,
        onRouteSelected: () -> Unit,
        onStartNavigation: () -> Unit
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = if (routeAnalysis.isRecommended) {
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            } else {
                CardDefaults.cardColors()
            },
            border = if (routeAnalysis.isRecommended) {
                androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else null
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (routeAnalysis.isRecommended) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "推薦",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }

                            Text(
                                text = routeAnalysis.route.summary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (routeAnalysis.isRecommended) {
                            Text(
                                text = "建議路線",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val (icon, color, text) = when {
                            routeAnalysis.affectedEvents.isEmpty() ->
                                Triple(Icons.Default.CheckCircle, Color(0xFF4CAF50), "暢通")
                            routeAnalysis.affectedEvents.size >= 3 ->
                                Triple(Icons.Default.Error, Color(0xFFD32F2F), "壅塞")
                            routeAnalysis.affectedEvents.size >= 2 ->
                                Triple(Icons.Default.Warning, Color(0xFFFF9800), "注意")
                            else ->
                                Triple(Icons.Default.Info, Color(0xFFFFC107), "輕微")
                        }

                        Icon(
                            imageVector = icon,
                            contentDescription = text,
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            color = color
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RouteInfoChip(
                        icon = Icons.Default.Straighten,
                        label = "${String.format("%.1f", routeAnalysis.route.totalDistance / 1000.0)} km"
                    )
                    RouteInfoChip(
                        icon = Icons.Default.Schedule,
                        label = "${routeAnalysis.route.totalDuration / 60} 分鐘"
                    )
                    if (routeAnalysis.affectedEvents.isNotEmpty()) {
                        RouteInfoChip(
                            icon = Icons.Default.Warning,
                            label = "${routeAnalysis.affectedEvents.size} 事件",
                            color = Color(0xFFFF9800)
                        )
                    }
                }

                if (routeAnalysis.avoidedEvents > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "避開了 ${routeAnalysis.avoidedEvents} 個交通事件",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF4CAF50)
                    )
                }

                if (routeAnalysis.affectedEvents.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "路線上的交通事件：",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    routeAnalysis.affectedEvents.take(2).forEach { event ->
                        Text(
                            text = "• ${event.eventTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    if (routeAnalysis.affectedEvents.size > 2) {
                        Text(
                            text = "• 還有 ${routeAnalysis.affectedEvents.size - 2} 個事件...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRouteSelected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("查看")
                    }

                    Button(
                        onClick = onStartNavigation,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (routeAnalysis.isRecommended)
                                MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("開始導航")
                    }
                }
            }
        }
    }

    @Composable
    private fun RouteInfoChip(
        icon: ImageVector,
        label: String,
        color: Color = MaterialTheme.colorScheme.onSurface
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = color
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = color
            )
        }
    }

    // === 附近事件卡片 ===
    @Composable
    private fun NearbyEventsCard(
        modifier: Modifier = Modifier,
        nearbyEvents: List<TrafficEventWithDistance>
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "附近交通事件 (${nearbyEvents.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                nearbyEvents.take(3).forEach { eventWithDistance ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (eventWithDistance.distance <= 2.0)
                                MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = eventWithDistance.event.EventTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                            Text(
                                text = "${String.format("%.1f", eventWithDistance.distance)}km",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (nearbyEvents.size > 3) {
                    Text(
                        text = "還有 ${nearbyEvents.size - 3} 個事件...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }

    // === 交通提醒對話框 ===
    // === 交通提醒對話框 - 超醒目加強版 ===
    @Composable
    private fun TrafficAlertDialog(
        event: TrafficEventWithDistance,
        onDismiss: () -> Unit
    ) {
        // 🎨 閃爍動畫效果（更快更明顯）
        val infiniteTransition = rememberInfiniteTransition(label = "alert_pulse")
        val alpha by infiniteTransition.animateFloat(
            initialValue = 0.7f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "alpha_animation"
        )

        // 🎨 縮放動畫效果
        val scale by infiniteTransition.animateFloat(
            initialValue = 0.98f,
            targetValue = 1.02f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scale_animation"
        )

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false  // 讓對話框可以更大
            )
        ) {
            // 🚨 超大紅色警告卡片 - 佔據螢幕大部分空間
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.98f)  // 佔據 98% 寬度
                    .fillMaxHeight(0.7f)  // 佔據 70% 高度
                    .padding(4.dp)
                    .graphicsLayer {
                        this.alpha = alpha
                        this.scaleX = scale
                        this.scaleY = scale
                    },
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFFF0000) // 純紅色，更醒目
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // 🔔 超大警告圖標
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "警告",
                        tint = Color.White,
                        modifier = Modifier.size(140.dp) // 更大的圖標
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // ⚠️ 標題文字
                    Text(
                        text = "⚠️ 前方交通事件 ⚠️",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        fontSize = 40.sp, // 超大字體
                        textAlign = TextAlign.Center,
                        letterSpacing = 3.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 📏 距離資訊 - 超大顯示
                    Text(
                        text = if (event.distance < 1.0) {
                            "${(event.distance * 1000).toInt()} 公尺"
                        } else {
                            "${String.format("%.1f", event.distance)} 公里"
                        },
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.Yellow,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 80.sp, // 極大的距離數字
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // 📍 路口/地點資訊（新增）
                    val locationInfo = extractLocationInfo(event.event)
                    if (locationInfo.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFFFFFFF)
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "📍 $locationInfo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color(0xFFFF0000),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 32.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 40.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // 🚨 事件標題
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0x44FFFFFF)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = event.event.EventTitle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 28.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 36.sp
                        )
                    }

                    // 緊急程度指示
                    Spacer(modifier = Modifier.height(16.dp))

                    val urgencyText = when {
                        event.distance < 0.5 -> "🚨 極度緊急！請立即注意！"
                        event.distance < 1.0 -> "⚠️ 非常接近！減速慢行！"
                        event.distance < 2.0 -> "⚠️ 前方注意！準備應對！"
                        else -> "ℹ️ 提前預警，注意路況"
                    }

                    Text(
                        text = urgencyText,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.Yellow,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    // ✅ 確認按鈕
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White
                        ),
                        shape = RoundedCornerShape(20.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 12.dp,
                            pressedElevation = 16.dp
                        )
                    ) {
                        Text(
                            text = "我知道了",
                            color = Color(0xFFFF0000),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

/**
 * 📍 從交通事件中提取路口或地點資訊
 */
private fun extractLocationInfo(event: com.example.traffic.network.TrafficRepository.TrafficEvent): String {
    val description = event.Description ?: ""
    val title = event.EventTitle
    val city = event.City

    // 常見路口關鍵字
    val roadPatterns = listOf(
        "路口", "交流道", "路段", "橋", "隧道",
        "國道", "省道", "交叉口", "出口", "入口",
        "匝道", "號誌", "平交道", "圓環"
    )

    // 先檢查標題
    roadPatterns.forEach { pattern ->
        if (title.contains(pattern)) {
            val index = title.indexOf(pattern)
            val start = maxOf(0, index - 15)
            val end = minOf(title.length, index + pattern.length + 15)
            return title.substring(start, end).trim()
        }
    }

    // 再檢查描述
    roadPatterns.forEach { pattern ->
        if (description.contains(pattern)) {
            val index = description.indexOf(pattern)
            val start = maxOf(0, index - 15)
            val end = minOf(description.length, index + pattern.length + 15)
            return description.substring(start, end).trim()
        }
    }

    // 如果找不到具體路口，返回城市名稱
    return if (city.isNotEmpty()) city else ""
}
