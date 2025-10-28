package com.example.traffic.routing

import com.google.android.gms.maps.model.LatLng
import com.google.gson.annotations.SerializedName

// === 路線相關數據模型 ===

/**
 * 路線請求
 */
data class RouteRequest(
    val origin: LatLng,
    val destination: LatLng,
    val waypoints: List<LatLng> = emptyList(),
    val avoidTrafficEvents: Boolean = true,
    val trafficModel: String = "best_guess", // best_guess, pessimistic, optimistic
    val departureTime: Long? = null // Unix timestamp for traffic-aware routing
)

/**
 * 路線回應
 */
data class RouteResponse(
    val routes: List<Route> = emptyList(),
    val status: String = "",
    val errorMessage: String? = null
)

/**
 * 路線
 */
data class Route(
    val summary: String = "",
    val legs: List<RouteLeg> = emptyList(),
    val waypoint_order: List<Int> = emptyList(),
    val overview_polyline: OverviewPolyline? = null,
    val bounds: Bounds? = null,
    val copyrights: String = "",
    val warnings: List<String> = emptyList(),
    val fare: Fare? = null,
    // 自訂欄位
    val totalDistance: Int = 0, // 總距離（公尺）
    val totalDuration: Int = 0, // 總時間（秒）
    val hasTrafficEvents: Boolean = false,
    val affectedEvents: List<String> = emptyList() // 影響此路線的事件 ID
)

/**
 * 路線段
 */
data class RouteLeg(
    val distance: Distance? = null,
    val duration: Distance? = null,
    val duration_in_traffic: Distance? = null,
    val end_address: String = "",
    val end_location: Location? = null,
    val start_address: String = "",
    val start_location: Location? = null,
    val steps: List<RouteStep> = emptyList(),
    val traffic_speed_entry: List<Any> = emptyList(),
    val via_waypoint: List<Any> = emptyList()
)

/**
 * 路線步驟
 */
data class RouteStep(
    val distance: Distance? = null,
    val duration: Distance? = null,
    val end_location: Location? = null,
    val html_instructions: String = "",
    val polyline: OverviewPolyline? = null,
    val start_location: Location? = null,
    val travel_mode: String = "",
    val maneuver: String? = null
)

/**
 * 距離/時間
 */
data class Distance(
    val text: String = "",
    val value: Int = 0
)

/**
 * 位置
 */
data class Location(
    val lat: Double = 0.0,
    val lng: Double = 0.0
) {
    fun toLatLng(): LatLng = LatLng(lat, lng)
}

/**
 * 多邊形編碼
 */
data class OverviewPolyline(
    val points: String = ""
)

/**
 * 邊界
 */
data class Bounds(
    val northeast: Location? = null,
    val southwest: Location? = null
)

/**
 * 費用
 */
data class Fare(
    val currency: String = "",
    val text: String = "",
    val value: Double = 0.0
)

// === 導航相關模型 ===

/**
 * 導航狀態
 */
enum class NavigationState {
    IDLE,        // 閒置
    PLANNING,    // 規劃中
    NAVIGATING,  // 導航中
    REROUTING,   // 重新規劃中
    ARRIVED,     // 已到達
    ERROR        // 錯誤
}

/**
 * 導航資訊
 */
data class NavigationInfo(
    val state: NavigationState = NavigationState.IDLE,
    val currentRoute: Route? = null,
    val alternativeRoutes: List<Route> = emptyList(),
    val currentPosition: LatLng? = null,
    val nextStep: RouteStep? = null,
    val remainingDistance: Int = 0,     // 剩餘距離（公尺）
    val remainingTime: Int = 0,         // 剩餘時間（秒）
    val isOffRoute: Boolean = false,     // 是否偏離路線
    val rerouteReason: String? = null,   // 重新路由原因
    val trafficEventsOnRoute: List<TrafficEventOnRoute> = emptyList()
)

/**
 * 路線上的交通事件
 */
data class TrafficEventOnRoute(
    val eventId: String,
    val eventTitle: String,
    val description: String?,
    val severity: TrafficSeverity,
    val distanceFromCurrent: Double, // 距離當前位置（公里）
    val estimatedDelay: Int,         // 預估延遲時間（分鐘）
    val position: LatLng,
    val affectedRoadSegment: String? = null
)

/**
 * 交通事件嚴重程度
 */
enum class TrafficSeverity {
    LOW,     // 輕微
    MEDIUM,  // 中等
    HIGH,    // 嚴重
    CRITICAL // 非常嚴重
}

/**
 * 重新路由選項
 */
data class RerouteOptions(
    val avoidTrafficEvents: Boolean = true,
    val maxDetourPercent: Int = 50,    // 最大繞路百分比
    val considerTrafficTime: Boolean = true,
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false
)

// === Google Directions API 模型 ===

/**
 * Google Directions API 回應
 */
data class GoogleDirectionsResponse(
    @SerializedName("geocoded_waypoints")
    val geocoded_waypoints: List<GeocodedWaypoint> = emptyList(),
    @SerializedName("routes")
    val routes: List<GoogleRoute> = emptyList(),
    @SerializedName("status")
    val status: String = "",
    @SerializedName("error_message")
    val error_message: String? = null
)

data class GeocodedWaypoint(
    @SerializedName("geocoder_status")
    val geocoder_status: String = "",
    @SerializedName("place_id")
    val place_id: String = "",
    @SerializedName("types")
    val types: List<String> = emptyList()
)

data class GoogleRoute(
    @SerializedName("bounds")
    val bounds: GoogleBounds? = null,
    @SerializedName("copyrights")
    val copyrights: String = "",
    @SerializedName("legs")
    val legs: List<GoogleLeg> = emptyList(),
    @SerializedName("overview_polyline")
    val overview_polyline: GooglePolyline? = null,
    @SerializedName("summary")
    val summary: String = "",
    @SerializedName("warnings")
    val warnings: List<String> = emptyList(),
    @SerializedName("waypoint_order")
    val waypoint_order: List<Int> = emptyList()
)

data class GoogleBounds(
    @SerializedName("northeast")
    val northeast: GoogleLocation? = null,
    @SerializedName("southwest")
    val southwest: GoogleLocation? = null
)

data class GoogleLeg(
    @SerializedName("distance")
    val distance: GoogleDistance? = null,
    @SerializedName("duration")
    val duration: GoogleDistance? = null,
    @SerializedName("duration_in_traffic")
    val duration_in_traffic: GoogleDistance? = null,
    @SerializedName("end_address")
    val end_address: String = "",
    @SerializedName("end_location")
    val end_location: GoogleLocation? = null,
    @SerializedName("start_address")
    val start_address: String = "",
    @SerializedName("start_location")
    val start_location: GoogleLocation? = null,
    @SerializedName("steps")
    val steps: List<GoogleStep> = emptyList()
)

data class GoogleStep(
    @SerializedName("distance")
    val distance: GoogleDistance? = null,
    @SerializedName("duration")
    val duration: GoogleDistance? = null,
    @SerializedName("end_location")
    val end_location: GoogleLocation? = null,
    @SerializedName("html_instructions")
    val html_instructions: String = "",
    @SerializedName("polyline")
    val polyline: GooglePolyline? = null,
    @SerializedName("start_location")
    val start_location: GoogleLocation? = null,
    @SerializedName("travel_mode")
    val travel_mode: String = "",
    @SerializedName("maneuver")
    val maneuver: String? = null
)

data class GoogleDistance(
    @SerializedName("text")
    val text: String = "",
    @SerializedName("value")
    val value: Int = 0
)

data class GoogleLocation(
    @SerializedName("lat")
    val lat: Double = 0.0,
    @SerializedName("lng")
    val lng: Double = 0.0
) {
    fun toLatLng(): LatLng = LatLng(lat, lng)
}

data class GooglePolyline(
    @SerializedName("points")
    val points: String = ""
)